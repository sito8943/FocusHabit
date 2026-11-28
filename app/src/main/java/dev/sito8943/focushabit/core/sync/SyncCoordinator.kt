package dev.sito8943.focushabit.core.sync

import dev.sito8943.focushabit.core.auth.SessionState
import dev.sito8943.focushabit.core.data.PendingStats
import dev.sito8943.focushabit.core.network.NetworkException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Visible sync state. */
sealed interface SyncStatus {
    /** No account (everything stays on the phone), or nothing run yet. */
    data object Idle : SyncStatus

    data object Syncing : SyncStatus

    data class UpToDate(val at: Long) : SyncStatus

    /** [offline] separates "no network" (fixes itself) from a server rejection. */
    data class Failed(val message: String, val offline: Boolean) : SyncStatus

    /**
     * Another account signed in and [pending] changes of the previous one are
     * not uploaded: no sync until she decides (`resolveAccountSwitch`).
     */
    data class AccountSwitch(val pending: Int) : SyncStatus
}

/**
 * Decides **when** to sync; `SyncEngine` decides **how** (from SitoNotas).
 *
 * Triggers:
 * - local changes (Room re-emits the pending stats), debounced 1.5 s so a
 *   burst of taps goes up together;
 * - signing in;
 * - the app coming to the foreground ([requestSync] from `MainActivity.onStart`);
 * - "Sync now" ([syncNow]).
 *
 * A failure is not retried in a loop: the next trigger retries. A mutex
 * serializes passes: two at once would create the same rows twice.
 *
 * No WorkManager and no WebSocket: habits change with the app open, and what
 * is left pending goes up the next time it opens.
 */
class SyncCoordinator(
    private val engine: SyncEngine,
    private val pendingStats: Flow<PendingStats>,
    private val sessionState: StateFlow<SessionState>,
    private val scope: CoroutineScope,
    private val accountGuard: AccountGuard? = null,
    private val debounceMillis: Long = DEBOUNCE_MILLIS,
    private val now: () -> Long = System::currentTimeMillis,
) {

    private val _status = MutableStateFlow<SyncStatus>(SyncStatus.Idle)
    val status: StateFlow<SyncStatus> = _status.asStateFlow()

    private val requests = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    private val running = Mutex()

    @OptIn(FlowPreview::class)
    fun start() {
        scope.launch {
            val localChanges = pendingStats
                .distinctUntilChanged()
                // Zero pending is exactly what a finished upload emits: syncing
                // on it again would loop on empty downloads.
                .filter { it.count > 0 }
                .debounce(debounceMillis)
                .map { }

            val signedIn = sessionState
                .map { (it as? SessionState.Authenticated)?.session?.userId }
                .distinctUntilChanged()
                .filterNotNull()
                .map { }

            merge(localChanges, signedIn, requests)
                .conflate()
                .collect { runSync() }
        }

        // Without an account the status is Idle even with pending changes.
        scope.launch {
            sessionState.collect { session ->
                if (session !is SessionState.Authenticated) _status.value = SyncStatus.Idle
            }
        }
    }

    /** Foreground and other triggers that do not wait for the result. */
    fun requestSync() {
        requests.tryEmit(Unit)
    }

    /** The manual button: syncs now and returns the result. */
    suspend fun syncNow(): Result<SyncResult> = runSync()

    /** Answer of the account switch dialog: [upload] the pending changes to the new account, or discard them. */
    fun resolveAccountSwitch(upload: Boolean) {
        val userId = currentUserId() ?: return
        scope.launch {
            running.withLock {
                accountGuard?.resolve(userId, upload)
                _status.value = SyncStatus.Idle
            }
            runSync()
        }
    }

    private fun currentUserId(): Long? = (sessionState.value as? SessionState.Authenticated)?.session?.userId

    private suspend fun runSync(): Result<SyncResult> {
        val userId = currentUserId() ?: return Result.failure(IllegalStateException("No session"))

        return running.withLock {
            val waiting = accountGuard?.check(userId) ?: 0
            if (waiting > 0) {
                _status.value = SyncStatus.AccountSwitch(waiting)
                return@withLock Result.failure(AccountSwitchPendingException(waiting))
            }
            _status.value = SyncStatus.Syncing
            try {
                val result = engine.sync(userId)
                _status.value = SyncStatus.UpToDate(now())
                Result.success(result)
            } catch (error: CancellationException) {
                throw error
            } catch (error: NetworkException) {
                _status.value = SyncStatus.Failed(error.message.orEmpty(), offline = true)
                Result.failure(error)
            } catch (error: Exception) {
                _status.value = SyncStatus.Failed(error.message ?: error.javaClass.simpleName, offline = false)
                Result.failure(error)
            }
        }
    }

    private companion object {
        const val DEBOUNCE_MILLIS = 1_500L
    }
}

/** No sync: the previous account's pending changes wait for a decision. */
class AccountSwitchPendingException(val pending: Int) :
    Exception("$pending changes of another account wait for a decision")
