package dev.sito8943.focushabit.core.sync

import androidx.room.withTransaction
import dev.sito8943.focushabit.core.data.FocusHabitDatabase
import dev.sito8943.focushabit.core.data.newClientId

/**
 * Keeps one account's habits out of another's when accounts change on the
 * same phone (from SitoNotas).
 *
 * The owner of the synced rows is stored. Rows created without an account go
 * to the first account that signs in. If **another** account signs in:
 * - with nothing pending, the previous account's rows are removed here (they
 *   stay on the server) and the new one downloads its own from scratch;
 * - with unsynced changes, nothing is touched until she decides in a dialog:
 *   upload them to the new account or discard them ([resolve]).
 *
 * `SyncCoordinator` calls it inside its mutex, never during a pass.
 */
class AccountGuard(
    private val database: FocusHabitDatabase,
    private val state: SyncStateStore,
) {

    /** @return pending changes of the previous account waiting for a decision; 0 = go on. */
    suspend fun check(userId: Long): Int {
        val owner = state.dataOwner()
        if (owner == null) {
            state.setDataOwner(userId)
            return 0
        }
        if (owner == userId) return 0
        val pending = database.sync().pendingCount()
        if (pending > 0) return pending
        switchTo(userId, owner) { wipe(keepHabits = emptySet(), keepCategories = emptySet()) }
        return 0
    }

    /**
     * The dialog's answer. [upload]: the pending changes become creates in the
     * new account, with the habits and categories they need (a pending log
     * needs its habit, a habit its category); the rest of the old account goes.
     * Otherwise everything here goes.
     */
    suspend fun resolve(userId: Long, upload: Boolean) {
        val owner = state.dataOwner() ?: return state.setDataOwner(userId)
        if (owner == userId) return
        switchTo(userId, owner) {
            if (upload) adoptPending() else {
                database.logs().deleteAll()
                database.habits().deleteAll()
                database.categories().deleteAll()
            }
        }
    }

    private suspend fun adoptPending() {
        val habits = database.habits().getAll().filter { it.deletedAt == null }
        val logs = database.logs().getAll().filter { it.deletedAt == null }
        val categories = database.categories().getAll().filter { it.deletedAt == null }

        val keptHabits = habits.filter { it.isPending() }.map { it.id }.toMutableSet()
        logs.filter { it.isPending() }.forEach { keptHabits += it.habitId }
        val keptCategories = categories.filter { it.isPending() }.map { it.id }.toMutableSet()
        habits.filter { it.id in keptHabits }.forEach { habit -> habit.categoryId?.let { keptCategories += it } }

        wipe(keptHabits, keptCategories)
        // What stays is new to this account: created again, with new client ids.
        database.categories().getAll().filter { it.remoteId != null }.forEach {
            database.categories().unlinkRemote(it.id, newClientId())
        }
        database.habits().getAll().filter { it.remoteId != null }.forEach {
            database.habits().unlinkRemote(it.id, newClientId())
        }
        database.logs().getAll().filter { it.remoteId != null }.forEach {
            database.logs().unlinkRemote(it.id, newClientId())
        }
    }

    /**
     * Removes the previous account's rows except the live [keepHabits] (with
     * their live logs) and [keepCategories]. Deleted rows go in any case:
     * their deletes belong to the other account.
     */
    private suspend fun wipe(keepHabits: Set<Long>, keepCategories: Set<Long>) {
        val logs = database.logs()
        val habits = database.habits()
        val categories = database.categories()
        logs.deleteByIds(logs.getAll().filter { it.habitId !in keepHabits || it.deletedAt != null }.map { it.id })
        habits.deleteByIds(habits.getAll().filter { it.id !in keepHabits || it.deletedAt != null }.map { it.id })
        categories.deleteByIds(categories.getAll().filter { it.id !in keepCategories || it.deletedAt != null }.map { it.id })
    }

    private suspend fun switchTo(userId: Long, previous: Long, change: suspend () -> Unit) {
        database.withTransaction { change() }
        state.clearCursors(previous)
        state.clearCursors(userId)
        state.setDataOwner(userId)
    }
}
