package dev.sito8943.focushabit.core.sync

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.sito8943.focushabit.core.data.FocusHabitDatabase
import dev.sito8943.kit.network.ApiException
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow

fun inMemoryDatabase(): FocusHabitDatabase = Room.inMemoryDatabaseBuilder(
    ApplicationProvider.getApplicationContext(),
    FocusHabitDatabase::class.java,
).allowMainThreadQueries().build()

class InMemorySyncStateStore : SyncStateStore {
    val cursors = mutableMapOf<Pair<Long, SyncResource>, String>()
    private var owner: Long? = null
    override val lastSyncAt = MutableStateFlow<Long?>(null)

    override fun cursor(userId: Long, resource: SyncResource) = cursors[userId to resource]
    override fun setCursor(userId: Long, resource: SyncResource, value: String?) {
        if (value == null) cursors.remove(userId to resource) else cursors[userId to resource] = value
    }
    override fun dataOwner() = owner
    override fun setDataOwner(userId: Long) {
        owner = userId
    }
    override fun setLastSyncAt(epochMillis: Long) {
        lastSyncAt.value = epochMillis
    }
}

/**
 * `servers/habits` in memory, with the contract's rules (docs/sync-api.md):
 * idempotent creates by clientId (even for a deleted row: no restore), one
 * row per (habit, day) restored by a create with a new clientId, soft deletes
 * returned by the pull, habit delete takes its logs, `updatedAt` from the
 * server clock, `updatedSince` inclusive, 404 on unknown ids.
 */
class FakeHabitsServer : HabitEndpoints {

    val calls = mutableListOf<String>()
    val sinceSeen = mutableListOf<Pair<SyncResource, String?>>()
    var failOn: Map<String, Exception> = emptyMap()

    val categories = linkedMapOf<Long, RemoteCategory>()
    val habits = linkedMapOf<Long, RemoteHabit>()
    val logs = linkedMapOf<Long, RemoteLog>()

    /** Every PATCH item received, to check `baseUpdatedAt`. */
    val patchedCategories = mutableListOf<CategoryBody>()
    val patchedHabits = mutableListOf<HabitBody>()

    private var nextId = 1000L
    private var clock = Instant.parse("2026-11-28T10:00:00Z")

    /** Server clock with microseconds, like the real one. */
    fun tick(): String {
        clock = clock.plusSeconds(1)
        return clock.toString().replace("Z", ".000000Z")
    }

    fun id() = nextId++

    private fun call(name: String) {
        calls += name
        failOn[name]?.let { throw it }
    }

    override suspend fun categories(updatedSince: String?, page: Int, size: Int) =
        page(SyncResource.CATEGORIES, categories.values.toList(), updatedSince, page, size) { it.updatedAt }

    override suspend fun habits(updatedSince: String?, page: Int, size: Int) =
        page(SyncResource.HABITS, habits.values.toList(), updatedSince, page, size) { it.updatedAt }

    override suspend fun logs(updatedSince: String?, page: Int, size: Int) =
        page(SyncResource.LOGS, logs.values.toList(), updatedSince, page, size) { it.updatedAt }

    private fun <T> page(
        resource: SyncResource,
        rows: List<T>,
        since: String?,
        page: Int,
        size: Int,
        updatedAt: (T) -> String?,
    ): PageResponse<T> {
        call("get${resource.name.lowercase()}")
        if (page == 0) sinceSeen += resource to since
        require(size in 1..500)
        val from = since?.let { Instant.parse(it) }
        val all = rows.filter { from == null || !Instant.parse(updatedAt(it)).isBefore(from) }
            .sortedBy { Instant.parse(updatedAt(it)) }
        val chunk = all.drop(page * size).take(size)
        return PageResponse(chunk, page, size, all.size.toLong(), (all.size + size - 1) / size)
    }

    override suspend fun createCategories(bodies: List<CategoryBody>): List<Long> {
        call("createCategories")
        return bodies.map { body ->
            categories.values.firstOrNull { it.clientId == body.clientId }?.id ?: id().also {
                val at = tick()
                categories[it] = RemoteCategory(it, body.clientId, body.name, body.color, body.icon, body.prefabKey, at, at)
            }
        }
    }

    override suspend fun createHabits(bodies: List<HabitBody>): List<Long> {
        call("createHabits")
        return bodies.map { body ->
            habits.values.firstOrNull { it.clientId == body.clientId }?.id ?: id().also {
                val at = tick()
                habits[it] = body.toRemote(it, at, at)
            }
        }
    }

    override suspend fun createLogs(bodies: List<LogBody>): List<Long> {
        call("createLogs")
        return bodies.map { body ->
            logs.values.firstOrNull { it.clientId == body.clientId }?.let { return@map it.id }
            if (habits[body.habitId] == null) throw ApiException(404)
            val sameDay = logs.values.firstOrNull { it.habitId == body.habitId && it.logDate == body.logDate }
            if (sameDay != null) {
                logs[sameDay.id] = sameDay.copy(deletedAt = null, updatedAt = tick())
                sameDay.id
            } else {
                id().also {
                    val at = tick()
                    logs[it] = RemoteLog(it, body.clientId, body.habitId, body.logDate, at, at)
                }
            }
        }
    }

    override suspend fun updateCategories(bodies: List<CategoryBody>): List<RemoteCategory> {
        call("updateCategories")
        if (bodies.any { it.id !in categories }) throw ApiException(404)
        patchedCategories += bodies
        val stale = bodies.filter { b -> b.baseUpdatedAt != null && categories.getValue(b.id!!).let { it.deletedAt != null || it.updatedAt != b.baseUpdatedAt } }
        if (stale.isNotEmpty()) throw SyncConflictException(stale.map { categories.getValue(it.id!!) })
        return bodies.map { body ->
            categories.getValue(body.id!!).copy(name = body.name, color = body.color, icon = body.icon, prefabKey = body.prefabKey, updatedAt = tick())
                .also { categories[it.id] = it }
        }
    }

    override suspend fun updateHabits(bodies: List<HabitBody>): List<RemoteHabit> {
        call("updateHabits")
        if (bodies.any { it.id !in habits }) throw ApiException(404)
        patchedHabits += bodies
        val stale = bodies.filter { b -> b.baseUpdatedAt != null && habits.getValue(b.id!!).let { it.deletedAt != null || it.updatedAt != b.baseUpdatedAt } }
        if (stale.isNotEmpty()) throw SyncConflictException(stale.map { habits.getValue(it.id!!) })
        return bodies.map { body ->
            val current = habits.getValue(body.id!!)
            body.toRemote(current.id, current.createdAt!!, tick()).copy(clientId = current.clientId, deletedAt = current.deletedAt)
                .also { habits[it.id] = it }
        }
    }

    override suspend fun delete(resource: SyncResource, ids: List<Long>) {
        call("delete${resource.name.lowercase()}")
        ids.forEach { id ->
            val at = tick()
            when (resource) {
                SyncResource.CATEGORIES -> categories[id]?.let { categories[id] = it.copy(deletedAt = it.deletedAt ?: at, updatedAt = at) }
                    ?: throw ApiException(404)
                SyncResource.HABITS -> {
                    val habit = habits[id] ?: throw ApiException(404)
                    habits[id] = habit.copy(deletedAt = habit.deletedAt ?: at, updatedAt = at)
                    logs.values.filter { it.habitId == id && it.deletedAt == null }
                        .forEach { logs[it.id] = it.copy(deletedAt = at, updatedAt = at) }
                }
                SyncResource.LOGS -> logs[id]?.let { logs[id] = it.copy(deletedAt = it.deletedAt ?: at, updatedAt = at) }
                    ?: throw ApiException(404)
            }
        }
    }

    override suspend fun restore(resource: SyncResource, ids: List<Long>) {
        call("restore${resource.name.lowercase()}")
        ids.forEach { id ->
            val at = tick()
            when (resource) {
                SyncResource.CATEGORIES -> categories[id]?.let { categories[id] = it.copy(deletedAt = null, updatedAt = at) }
                SyncResource.HABITS -> habits[id]?.let { habits[id] = it.copy(deletedAt = null, updatedAt = at) }
                SyncResource.LOGS -> logs[id]?.let { logs[id] = it.copy(deletedAt = null, updatedAt = at) }
            } ?: throw ApiException(404)
        }
    }

    /** A row created elsewhere (the web, another phone). */
    fun seedHabit(name: String, categoryId: Long? = null): RemoteHabit {
        val at = tick()
        return RemoteHabit(
            id = id(), clientId = "web-$name", name = name, color = "#22C55E", kind = "build", frequency = "daily",
            frequencyValue = 1, startDate = "2026-11-01", categoryId = categoryId, createdAt = at, updatedAt = at,
        ).also { habits[it.id] = it }
    }

    /** Edited elsewhere: the row changes and its `updatedAt` moves. */
    fun editHabit(id: Long, name: String): RemoteHabit =
        habits.getValue(id).copy(name = name, updatedAt = tick()).also { habits[id] = it }

    fun deleteHabitElsewhere(id: Long): RemoteHabit =
        tick().let { at -> habits.getValue(id).copy(deletedAt = at, updatedAt = at) }.also { habits[id] = it }

    fun seedLog(habitId: Long, day: String): RemoteLog {
        val at = tick()
        return RemoteLog(id(), "web-log-$habitId-$day", habitId, day, at, at).also { logs[it.id] = it }
    }

    private fun HabitBody.toRemote(id: Long, createdAt: String, updatedAt: String) = RemoteHabit(
        id, clientId, name, color, icon, kind, frequency, frequencyValue, goal, startDate, endDate, time,
        categoryId?.takeIf { categories[it]?.deletedAt == null }, createdAt, updatedAt,
    )
}
