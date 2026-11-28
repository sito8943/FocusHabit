package dev.sito8943.focushabit.core.sync

import androidx.room.withTransaction
import dev.sito8943.focushabit.core.data.FocusHabitDatabase
import dev.sito8943.focushabit.core.data.newClientId
import dev.sito8943.kit.sync.AccountData
import dev.sito8943.kit.sync.AccountGuard
import dev.sito8943.kit.sync.DataOwnerStore
import dev.sito8943.kit.sync.PendingChanges
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * SitoKit's [AccountGuard] for this database: keeps one account's habits out
 * of another's when accounts change on the same phone. The rules (first
 * account adopts guest rows, another account with pending changes waits for
 * a decision) live in the kit; this is what they mean in Room.
 */
fun habitsAccountGuard(database: FocusHabitDatabase, state: SyncStateStore): AccountGuard =
    AccountGuard(owner = state.asDataOwnerStore(), data = HabitsAccountData(database, state))

/** What the sync coordinator watches: pending rows and their newest `local_version`. */
fun FocusHabitDatabase.pendingChanges(): Flow<PendingChanges> =
    sync().observePendingStats().map { PendingChanges(it.count, it.version) }

/** `data_owner` stays where it always was (SyncPreferences, key `data_owner`). */
private fun SyncStateStore.asDataOwnerStore() = object : DataOwnerStore {
    override suspend fun dataOwner(): Long? = this@asDataOwnerStore.dataOwner()

    override suspend fun setDataOwner(userId: Long) = this@asDataOwnerStore.setDataOwner(userId)
}

class HabitsAccountData(
    private val database: FocusHabitDatabase,
    private val state: SyncStateStore,
) : AccountData {

    override suspend fun pendingCount(): Int = database.sync().pendingCount()

    override suspend fun inTransaction(block: suspend () -> Unit) {
        database.withTransaction { block() }
    }

    override suspend fun dropPreviousAccount() = wipe(keepHabits = emptySet(), keepCategories = emptySet())

    override suspend fun discardAll() {
        database.logs().deleteAll()
        database.habits().deleteAll()
        database.categories().deleteAll()
    }

    override suspend fun clearCursors(userId: Long) = state.clearCursors(userId)

    /**
     * The pending changes become creates in the new account, with the habits
     * and categories they need (a pending log needs its habit, a habit its
     * category); the rest of the old account goes.
     */
    override suspend fun adoptPending() {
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
}
