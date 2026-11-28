package dev.sito8943.focushabit.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.sito8943.kit.auth.SessionRepository
import dev.sito8943.kit.auth.SessionState
import dev.sito8943.focushabit.core.sync.SyncResult
import dev.sito8943.kit.sync.PendingChanges
import dev.sito8943.kit.sync.SyncCoordinator
import dev.sito8943.kit.sync.SyncStatus
import dev.sito8943.kit.auth.AuthApi
import dev.sito8943.kit.auth.PasswordChange
import dev.sito8943.kit.auth.PasswordFormState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Account and sync part of Settings (the device options live in `AppSettings`). */
data class AccountUiState(
    /** The account's email, or null without a session. */
    val email: String? = null,
    val syncStatus: SyncStatus = SyncStatus.Idle,
    val lastSyncAt: Long? = null,
    val pending: Int = 0,
)

class SettingsViewModel(
    private val session: SessionRepository,
    private val syncCoordinator: SyncCoordinator<SyncResult>,
    pendingChanges: Flow<PendingChanges>,
    lastSyncAt: Flow<Long?>,
    private val authApi: AuthApi,
) : ViewModel() {

    val account: StateFlow<AccountUiState> = combine(
        session.state,
        syncCoordinator.status,
        lastSyncAt,
        pendingChanges,
    ) { sessionState, status, lastSync, pending ->
        AccountUiState(
            email = (sessionState as? SessionState.Authenticated)?.session?.let { it.email.ifBlank { it.username } },
            syncStatus = status,
            lastSyncAt = lastSync,
            pending = pending.count,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountUiState())

    /** Security section: `POST /auth/password/change`, then sign-out like the web. */
    private val passwordChange = PasswordChange(authApi, session, viewModelScope)
    val password: StateFlow<PasswordFormState> = passwordChange.state

    fun syncNow() {
        viewModelScope.launch { syncCoordinator.syncNow() }
    }

    /** Signs out; the habits stay on the phone (and pending changes go up on the next sign-in). */
    fun signOut() {
        viewModelScope.launch { session.signOut() }
    }

    fun onCurrentPasswordChange(value: String) = passwordChange.onCurrentChange(value)

    fun onNewPasswordChange(value: String) = passwordChange.onNewChange(value)

    fun onRepeatPasswordChange(value: String) = passwordChange.onRepeatChange(value)

    fun changePassword() = passwordChange.submit()
}
