package dev.sito8943.focushabit.core.sync

import androidx.room.withTransaction
import dev.sito8943.focushabit.core.data.CategoryEntity
import dev.sito8943.focushabit.core.data.FocusHabitDatabase
import dev.sito8943.focushabit.core.data.HabitEntity
import dev.sito8943.focushabit.core.data.HabitLogEntity
import dev.sito8943.focushabit.core.data.newClientId

/** How much one pull changed here. */
data class PullResult(val upserted: Int = 0, val skippedPending: Int = 0)

/**
 * Downloads what changed on the server since each resource's cursor and
 * merges it into Room, matching by `remote_id`.
 *
 * Conflict rule (SitoNotas'): a local row with something to push is never
 * overwritten (local wins, it goes up next); otherwise the server wins.
 *
 * A pulled row that matches a local one without `remote_id` (same
 * `client_id`: our create landed but its answer was lost; or, for a log, the
 * same habit and day) is linked to it instead of inserted twice. A deleted
 * row unknown here is ignored: there is nothing to delete.
 *
 * Categories, then habits (they point to categories), then logs (to habits).
 */
class SyncPull(
    private val database: FocusHabitDatabase,
    private val api: HabitEndpoints,
    private val state: SyncStateStore,
    private val pageSize: Int = PAGE_SIZE,
) {

    private val categories get() = database.categories()
    private val habits get() = database.habits()
    private val logs get() = database.logs()

    suspend fun pull(userId: Long): PullResult {
        val c = pullCategories(userId)
        val h = pullHabits(userId)
        val l = pullLogs(userId)
        return PullResult(c.upserted + h.upserted + l.upserted, c.skippedPending + h.skippedPending + l.skippedPending)
    }

    suspend fun pullCategories(userId: Long): PullResult = pullResource(
        userId,
        SyncResource.CATEGORIES,
        load = { since, page -> api.categories(since, page, pageSize) },
        updatedAt = { it.updatedAt },
    ) { items ->
        var result = PullResult()
        for (item in items) {
            val local = categories.getByRemoteId(item.id)
                ?: item.clientId?.let { categories.getByClientId(it) }?.takeIf { it.remoteId == null }
            result = when {
                local == null -> {
                    if (item.deletedAt == null) categories.insert(item.toEntity(freeClientId(item.clientId)))
                    result.upserted()
                }
                local.remoteId == null -> {
                    categories.link(local.id, item.id, item.deletedAt != null)
                    result.upserted()
                }
                local.isPending() -> result.skipped()
                else -> {
                    categories.update(item.toEntity(local.clientId).copy(id = local.id, localVersion = local.localVersion))
                    result.upserted()
                }
            }
        }
        result
    }

    suspend fun pullHabits(userId: Long): PullResult = pullResource(
        userId,
        SyncResource.HABITS,
        load = { since, page -> api.habits(since, page, pageSize) },
        updatedAt = { it.updatedAt },
    ) { items ->
        val categoryByRemote = categories.getAll().filter { it.remoteId != null }.associate { it.remoteId!! to it.id }
        var result = PullResult()
        for (item in items) {
            val local = habits.getByRemoteId(item.id)
                ?: item.clientId?.let { habits.getByClientId(it) }?.takeIf { it.remoteId == null }
            val categoryId = item.categoryId?.let(categoryByRemote::get)
            result = when {
                local == null -> {
                    if (item.deletedAt == null) habits.insert(item.toEntity(freeClientId(item.clientId), categoryId))
                    result.upserted()
                }
                local.remoteId == null -> {
                    habits.link(local.id, item.id, item.deletedAt != null)
                    result.upserted()
                }
                local.isPending() -> result.skipped()
                else -> {
                    habits.update(
                        item.toEntity(local.clientId, categoryId).copy(id = local.id, localVersion = local.localVersion),
                    )
                    result.upserted()
                }
            }
        }
        result
    }

    suspend fun pullLogs(userId: Long): PullResult = pullResource(
        userId,
        SyncResource.LOGS,
        load = { since, page -> api.logs(since, page, pageSize) },
        updatedAt = { it.updatedAt },
    ) { items ->
        val habitByRemote = habits.getAll().filter { it.remoteId != null }.associate { it.remoteId!! to it.id }
        var result = PullResult()
        for (item in items) {
            // A log of a habit that is not here (deleted on the server before we ever saw it) has nowhere to go.
            val habitId = habitByRemote[item.habitId] ?: continue
            val local = logs.getByRemoteId(item.id)
                ?: item.clientId?.let { logs.getByClientId(it) }?.takeIf { it.remoteId == null }
                ?: logs.unlinkedOn(habitId, item.logDate)
            result = when {
                local == null -> {
                    if (item.deletedAt == null) logs.insert(item.toEntity(freeClientId(item.clientId), habitId))
                    result.upserted()
                }
                local.remoteId == null -> {
                    // The day marked (or unmarked) here wins; the difference is pushed next.
                    logs.link(local.id, item.id, item.deletedAt != null)
                    result.upserted()
                }
                local.isPending() -> result.skipped()
                else -> {
                    logs.update(item.toEntity(local.clientId, habitId).copy(id = local.id, localVersion = local.localVersion))
                    result.upserted()
                }
            }
        }
        result
    }

    /**
     * Pages from the cursor, merges in one transaction and only then moves the
     * cursor: a failure leaves it where it was and the next pass repeats
     * (re-applying a row is harmless, the server's `updatedSince` is inclusive).
     */
    private suspend fun <T> pullResource(
        userId: Long,
        resource: SyncResource,
        load: suspend (since: String?, page: Int) -> PageResponse<T>,
        updatedAt: (T) -> String?,
        merge: suspend (List<T>) -> PullResult,
    ): PullResult {
        val cursor = state.cursor(userId, resource)
        val items = mutableListOf<T>()
        var page = 0
        while (page < MAX_PAGES) {
            val response = load(cursor, page)
            items += response.items
            if (response.items.isEmpty() || page + 1 >= response.totalPages) break
            page++
        }
        if (items.isEmpty()) return PullResult()
        val result = database.withTransaction { merge(items) }
        val newest = items.fold(cursor) { acc, item -> ServerTime.max(acc, updatedAt(item)) }
        if (newest != cursor) state.setCursor(userId, resource, newest)
        return result
    }

    /** The server's `clientId` unless a local row already uses it (unique index). */
    private suspend fun freeClientId(clientId: String?): String {
        if (clientId.isNullOrBlank()) return newClientId()
        val taken = categories.getByClientId(clientId) != null || habits.getByClientId(clientId) != null ||
            logs.getByClientId(clientId) != null
        return if (taken) newClientId() else clientId
    }

    private fun PullResult.upserted() = copy(upserted = upserted + 1)
    private fun PullResult.skipped() = copy(skippedPending = skippedPending + 1)

    private fun RemoteCategory.toEntity(clientId: String) = CategoryEntity(
        remoteId = id,
        clientId = clientId,
        name = name,
        color = color,
        icon = icon,
        prefabKey = prefabKey,
        createdAt = createdAt ?: updatedAt.orEmpty(),
        updatedAt = updatedAt.orEmpty(),
        deletedAt = deletedAt,
        remoteDeleted = deletedAt != null,
        dirty = false,
    )

    private fun RemoteHabit.toEntity(clientId: String, localCategoryId: Long?) = HabitEntity(
        remoteId = id,
        clientId = clientId,
        name = name,
        color = color,
        createdAt = createdAt ?: updatedAt.orEmpty(),
        updatedAt = updatedAt.orEmpty(),
        deletedAt = deletedAt,
        remoteDeleted = deletedAt != null,
        dirty = false,
        icon = icon,
        kind = kind,
        frequency = frequency,
        frequencyValue = frequencyValue,
        goal = goal,
        startDate = startDate,
        endDate = endDate,
        time = time,
        categoryId = localCategoryId,
    )

    private fun RemoteLog.toEntity(clientId: String, localHabitId: Long) = HabitLogEntity(
        remoteId = id,
        clientId = clientId,
        habitId = localHabitId,
        logDate = logDate,
        updatedAt = updatedAt.orEmpty(),
        deletedAt = deletedAt,
        remoteDeleted = deletedAt != null,
        dirty = false,
    )

    companion object {
        /** The contract's maximum page size. */
        const val PAGE_SIZE = 500

        /** Safety cap on paging. */
        const val MAX_PAGES = 1_000
    }
}

/** Something here the server does not know yet: the pull must not overwrite it. */
internal fun CategoryEntity.isPending() = rowPending(remoteId, deletedAt, remoteDeleted, dirty)
internal fun HabitEntity.isPending() = rowPending(remoteId, deletedAt, remoteDeleted, dirty)
internal fun HabitLogEntity.isPending() = rowPending(remoteId, deletedAt, remoteDeleted, dirty = false)

/** Same rule as `SyncDao`'s pending count. */
private fun rowPending(remoteId: Long?, deletedAt: String?, remoteDeleted: Boolean, dirty: Boolean): Boolean =
    if (remoteId == null) deletedAt == null else (deletedAt == null && dirty) || (deletedAt != null) != remoteDeleted
