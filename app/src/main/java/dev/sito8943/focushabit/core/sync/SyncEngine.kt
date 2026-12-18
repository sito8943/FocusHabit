package dev.sito8943.focushabit.core.sync

import dev.sito8943.kit.sync.PartialSyncException
import dev.sito8943.kit.sync.SyncPhase
import dev.sito8943.kit.sync.SyncReporter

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
    /**
     * Reports the phase (receiving, sending) to [reporter]. Throws
     * [PartialSyncException] when the pass finished but some changes had to
     * wait (their parent is not on the server yet): the rest did go up.
     */
    suspend fun sync(userId: Long, reporter: SyncReporter = SyncReporter.None): SyncResult {
        reporter.report(SyncPhase.RECEIVING, 0, 0)
        val pulled = pull.pull(userId)
        reporter.report(SyncPhase.SENDING, 0, 0)
        val pushed = push.push()
        state.setLastSyncAt(now())
        if (pushed.waiting > 0) {
            val total = pushed.created + pushed.updated + pushed.deleted + pushed.restored + pushed.waiting
            throw PartialSyncException(failed = pushed.waiting, total = total)
        }
        return SyncResult(pulled, pushed)
    }
}
