package dev.sito8943.focushabit.core.sync

/** Result of a full sync. */
data class SyncResult(val pulled: PullResult, val pushed: PushResult)

/**
 * One full sync, in the contract's order (docs/sync-api.md):
 *
 * 1. Pull categories, habits, logs (each from its own cursor). Pending local
 *    rows are not overwritten; pulled rows that are the server copy of a
 *    local one are linked to it before anything is created twice.
 * 2. Push categories, habits, logs (creates, updates, deletes, restores).
 *
 * No concurrency here: `SyncCoordinator` serializes passes.
 */
class SyncEngine(
    private val push: SyncPush,
    private val pull: SyncPull,
    private val state: SyncStateStore,
    private val now: () -> Long = System::currentTimeMillis,
) {
    suspend fun sync(userId: Long): SyncResult {
        val pulled = pull.pull(userId)
        val pushed = push.push()
        state.setLastSyncAt(now())
        return SyncResult(pulled, pushed)
    }
}
