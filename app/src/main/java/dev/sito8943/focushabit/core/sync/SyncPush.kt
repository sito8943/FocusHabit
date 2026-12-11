package dev.sito8943.focushabit.core.sync

import dev.sito8943.focushabit.core.data.CategoryEntity
import dev.sito8943.focushabit.core.data.FocusHabitDatabase
import dev.sito8943.focushabit.core.data.HabitEntity
import dev.sito8943.focushabit.core.data.newClientId
import androidx.room.withTransaction
import dev.sito8943.kit.network.ApiException
import java.time.Instant

/** How much one push sent. */
data class PushResult(
    val created: Int = 0,
    val updated: Int = 0,
    val deleted: Int = 0,
    val restored: Int = 0,
    /** Children left for the next pass: their parent has no server id yet. */
    val waiting: Int = 0,
)

/**
 * Uploads what is pending, in the contract's order: categories, habits, logs;
 * each one creates, updates, deletes, restores. Local ids are translated to
 * server ids (`categoryId`, `habitId`); a child whose parent has no server id
 * yet waits for the next pass.
 *
 * Every step saves what the server confirmed before the next one: after a
 * failure halfway, what already went up has its `remote_id` and is not sent
 * again. A create still repeated (lost answer) carries the same `clientId`
 * and the server returns the existing id.
 */
class SyncPush(
    private val database: FocusHabitDatabase,
    private val api: HabitEndpoints,
    private val now: () -> Instant = Instant::now,
) {

    private val categories get() = database.categories()
    private val habits get() = database.habits()
    private val logs get() = database.logs()

    suspend fun push(): PushResult {
        var result = pushCategories()
        result = pushHabits(result)
        return pushLogs(result)
    }

    suspend fun pushCategories(base: PushResult = PushResult()): PushResult {
        val creates = categories.pendingCreates()
        if (creates.isNotEmpty()) {
            val ids = api.createCategories(creates.map { it.toBody(remoteId = null) })
            checkIdCount(SyncResource.CATEGORIES, creates.size, ids.size)
            creates.zip(ids).forEach { (row, remoteId) -> categories.markCreated(row.id, remoteId, row.localVersion) }
        }

        val updated = updateWithFallback(
            load = { categories.pendingUpdates() },
            batch = { rows ->
                api.updateCategories(rows.map { it.toBody(it.remoteId, base = it.serverUpdatedAt) }).associate { it.id to it.updatedAt }
            },
            remoteIdOf = { it.remoteId!! },
            onUpdated = { row, updatedAt ->
                categories.markUpdated(row.id, row.localVersion, updatedAt ?: row.updatedAt, updatedAt)
            },
            onGone = { row -> categories.unlinkRemote(row.id, newClientId()) },
            onConflict = { items: List<RemoteCategory> ->
                database.withTransaction {
                    items.forEach { item -> categories.getByRemoteId(item.id)?.let { database.applyServerCategory(item, it) } }
                }
            },
        )

        val deletes = categories.pendingDeletes()
        deleteWithFallback(SyncResource.CATEGORIES, deletes.map { it.id to it.remoteId!! }) { ids ->
            categories.markRemoteDeleted(ids, deleted = true)
        }

        val restores = categories.pendingRestores()
        restoreWithFallback(
            SyncResource.CATEGORIES,
            restores.map { it.id to it.remoteId!! },
            onRestored = { ids -> categories.markRemoteDeleted(ids, deleted = false) },
            onGone = { id -> categories.unlinkRemote(id, newClientId()) },
        )

        return base.plus(creates.size, updated, deletes.size, restores.size)
    }

    suspend fun pushHabits(base: PushResult = PushResult()): PushResult {
        val categoryById = categories.getAll().associateBy { it.id }
        var waiting = 0

        val creates = habits.pendingCreates().mapNotNull { row ->
            row.categoryRef(categoryById)?.let { row to it } ?: run { waiting++; null }
        }
        if (creates.isNotEmpty()) {
            val ids = api.createHabits(creates.map { (row, ref) -> row.toBody(remoteId = null, ref.remoteId) })
            checkIdCount(SyncResource.HABITS, creates.size, ids.size)
            creates.zip(ids).forEach { (pair, remoteId) -> habits.markCreated(pair.first.id, remoteId, pair.first.localVersion) }
        }

        var firstLoad = true
        val updated = updateWithFallback(
            load = {
                val ready = habits.pendingUpdates().mapNotNull { row ->
                    row.categoryRef(categoryById)?.let { row to it } ?: run { if (firstLoad) waiting++; null }
                }
                firstLoad = false
                ready
            },
            batch = { rows ->
                api.updateHabits(rows.map { (row, ref) -> row.toBody(row.remoteId, ref.remoteId, base = row.serverUpdatedAt) })
                    .associate { it.id to it.updatedAt }
            },
            remoteIdOf = { it.first.remoteId!! },
            onUpdated = { (row, _), updatedAt ->
                habits.markUpdated(row.id, row.localVersion, updatedAt ?: row.updatedAt, updatedAt)
            },
            onGone = { (row, _) -> habits.unlinkRemote(row.id, newClientId()) },
            onConflict = { items: List<RemoteHabit> ->
                database.withTransaction {
                    items.forEach { item ->
                        val local = habits.getByRemoteId(item.id) ?: return@forEach
                        val categoryId = item.categoryId?.let { categories.getByRemoteId(it)?.id }
                        database.applyServerHabit(item, local, categoryId)
                    }
                }
            },
        )

        // The server soft-deletes the habit's logs with it.
        val deletes = habits.pendingDeletes()
        deleteWithFallback(SyncResource.HABITS, deletes.map { it.id to it.remoteId!! }) { ids ->
            habits.markRemoteDeleted(ids, deleted = true)
            val at = now().toString()
            ids.forEach { logs.markRemoteDeletedOf(it, at) }
        }

        val restores = habits.pendingRestores()
        restoreWithFallback(
            SyncResource.HABITS,
            restores.map { it.id to it.remoteId!! },
            onRestored = { ids -> habits.markRemoteDeleted(ids, deleted = false) },
            onGone = { id -> habits.unlinkRemote(id, newClientId()) },
        )

        return base.plus(creates.size, updated, deletes.size, restores.size, waiting)
    }

    suspend fun pushLogs(base: PushResult = PushResult()): PushResult {
        val pending = logs.pendingCreates()
        val creates = pending.filter { it.habitRemoteId != null }
        if (creates.isNotEmpty()) {
            val ids = api.createLogs(creates.map { LogBody(it.clientId, it.habitRemoteId!!, it.logDate) })
            checkIdCount(SyncResource.LOGS, creates.size, ids.size)
            creates.zip(ids).forEach { (row, remoteId) ->
                // The server restored the day's existing row (a pair already
                // there), and that row is already here: this one duplicates it.
                val existing = logs.getByRemoteId(remoteId)
                if (existing != null && existing.id != row.id) {
                    logs.deleteByIds(listOf(row.id))
                    if (existing.deletedAt != null) logs.update(existing.copy(deletedAt = null, remoteDeleted = false))
                } else {
                    logs.markCreated(row.id, remoteId, row.localVersion)
                }
            }
        }

        val deletes = logs.pendingDeletes()
        deleteWithFallback(SyncResource.LOGS, deletes.map { it.id to it.remoteId!! }) { ids ->
            logs.markRemoteDeleted(ids, deleted = true)
        }

        // Marked again after an unmark that reached the server.
        val restores = logs.pendingRestores()
        restoreWithFallback(
            SyncResource.LOGS,
            restores.map { it.id to it.remoteId!! },
            onRestored = { ids -> logs.markRemoteDeleted(ids, deleted = false) },
            onGone = { id -> logs.unlinkRemote(id, newClientId()) },
        )

        return base.plus(creates.size, 0, deletes.size, restores.size, pending.size - creates.size)
    }

    /**
     * Batch first. A batch is all-or-nothing, so one row the server does not
     * have (404) fails it whole: then row by row, to isolate it. A row the
     * server no longer has goes to [onGone] (created again).
     *
     * A stale row (409 with `conflicts`: edited or deleted elsewhere since
     * `baseUpdatedAt`) also fails the batch whole. The server wins: [onConflict]
     * overwrites those rows with the server copy (no longer dirty), the rest is
     * [load]ed again and sent again, at most [MAX_CONFLICT_RETRIES] times.
     *
     * @return rows the server updated.
     */
    private suspend fun <T, R> updateWithFallback(
        load: suspend () -> List<T>,
        batch: suspend (List<T>) -> Map<Long, String?>,
        remoteIdOf: (T) -> Long,
        onUpdated: suspend (T, String?) -> Unit,
        onGone: suspend (T) -> Unit,
        onConflict: suspend (List<R>) -> Unit,
    ): Int {
        var rows = load()
        var retries = 0
        while (rows.isNotEmpty()) {
            try {
                return updateOnce(rows, batch, remoteIdOf, onUpdated, onGone, onConflict)
            } catch (conflict: SyncConflictException) {
                if (retries++ >= MAX_CONFLICT_RETRIES) throw conflict
                @Suppress("UNCHECKED_CAST")
                onConflict(conflict.rows as List<R>)
                rows = load()
            }
        }
        return 0
    }

    /** One attempt; a [SyncConflictException] of the whole batch goes up to [updateWithFallback]. */
    private suspend fun <T, R> updateOnce(
        rows: List<T>,
        batch: suspend (List<T>) -> Map<Long, String?>,
        remoteIdOf: (T) -> Long,
        onUpdated: suspend (T, String?) -> Unit,
        onGone: suspend (T) -> Unit,
        onConflict: suspend (List<R>) -> Unit,
    ): Int {
        try {
            val updated = batch(rows)
            rows.forEach { row -> onUpdated(row, updated[remoteIdOf(row)]) }
            return rows.size
        } catch (error: ApiException) {
            if (error.status != HTTP_NOT_FOUND || rows.size == 1) {
                if (error.status == HTTP_NOT_FOUND) onGone(rows.single()) else throw error
                return 0
            }
        }
        var done = 0
        for (row in rows) {
            try {
                val updated = batch(listOf(row))
                onUpdated(row, updated[remoteIdOf(row)])
                done++
            } catch (error: ApiException) {
                if (error.status != HTTP_NOT_FOUND) throw error
                onGone(row)
            } catch (conflict: SyncConflictException) {
                // Isolated: this row is stale. The server copy replaces it, the others went on.
                @Suppress("UNCHECKED_CAST")
                onConflict(conflict.rows as List<R>)
            }
        }
        return done
    }

    /** A delete the server cannot find (404) is done anyway: the row is not there. */
    private suspend fun deleteWithFallback(
        resource: SyncResource,
        rows: List<Pair<Long, Long>>,
        onDeleted: suspend (List<Long>) -> Unit,
    ) {
        if (rows.isEmpty()) return
        try {
            api.delete(resource, rows.map { it.second })
        } catch (error: ApiException) {
            if (error.status != HTTP_NOT_FOUND) throw error
            for ((_, remoteId) in rows) {
                try {
                    api.delete(resource, listOf(remoteId))
                } catch (single: ApiException) {
                    if (single.status != HTTP_NOT_FOUND) throw single
                }
            }
        }
        onDeleted(rows.map { it.first })
    }

    private suspend fun restoreWithFallback(
        resource: SyncResource,
        rows: List<Pair<Long, Long>>,
        onRestored: suspend (List<Long>) -> Unit,
        onGone: suspend (Long) -> Unit,
    ) {
        if (rows.isEmpty()) return
        try {
            api.restore(resource, rows.map { it.second })
            onRestored(rows.map { it.first })
            return
        } catch (error: ApiException) {
            if (error.status != HTTP_NOT_FOUND) throw error
        }
        for ((id, remoteId) in rows) {
            try {
                api.restore(resource, listOf(remoteId))
                onRestored(listOf(id))
            } catch (error: ApiException) {
                if (error.status != HTTP_NOT_FOUND) throw error
                onGone(id)
            }
        }
    }

    /** The server id of a habit's category; null = the category is not there yet (wait). */
    private class CategoryRef(val remoteId: Long?)

    private fun HabitEntity.categoryRef(categoryById: Map<Long, CategoryEntity>): CategoryRef? {
        val local = categoryId?.let(categoryById::get) ?: return CategoryRef(null)
        return when {
            // Deleted here: the habit goes without it (the server would null it anyway).
            local.deletedAt != null -> CategoryRef(null)
            local.remoteId == null -> null
            else -> CategoryRef(local.remoteId)
        }
    }

    private fun CategoryEntity.toBody(remoteId: Long?, base: String? = null) = CategoryBody(
        id = remoteId,
        clientId = clientId,
        name = name.trim().take(MAX_CATEGORY_NAME),
        color = color,
        icon = icon,
        prefabKey = prefabKey,
        baseUpdatedAt = base,
    )

    private fun HabitEntity.toBody(remoteId: Long?, categoryRemoteId: Long?, base: String? = null) = HabitBody(
        id = remoteId,
        clientId = clientId,
        name = name.trim().take(MAX_HABIT_NAME),
        color = color,
        icon = icon,
        kind = kind,
        frequency = frequency,
        frequencyValue = frequencyValue,
        goal = goal?.takeIf { it > 0 },
        // Rows from before start dates (migration 1 -> 2 filled them) fall back to the creation day.
        startDate = startDate.ifBlank { createdAt.take(10) },
        endDate = endDate,
        time = time,
        categoryId = categoryRemoteId,
        baseUpdatedAt = base,
    )

    private fun PushResult.plus(created: Int, updated: Int, deleted: Int, restored: Int, waiting: Int = 0) = copy(
        created = this.created + created,
        updated = this.updated + updated,
        deleted = this.deleted + deleted,
        restored = this.restored + restored,
        waiting = this.waiting + waiting,
    )

    private fun checkIdCount(resource: SyncResource, sent: Int, received: Int) {
        check(sent == received) { "The server returned $received ids for $sent ${resource.name.lowercase()} creates" }
    }

    private companion object {
        const val HTTP_NOT_FOUND = 404

        /** Passes that resolve conflicts before giving up (each one needs a new conflict from the server). */
        const val MAX_CONFLICT_RETRIES = 3
        const val MAX_CATEGORY_NAME = 60
        const val MAX_HABIT_NAME = 100
    }
}
