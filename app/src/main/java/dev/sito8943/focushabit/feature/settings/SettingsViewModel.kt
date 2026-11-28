package dev.sito8943.focushabit.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.sito8943.focushabit.core.auth.SessionRepository
import dev.sito8943.focushabit.core.auth.SessionState
import dev.sito8943.focushabit.core.data.PendingStats
import dev.sito8943.focushabit.core.network.ApiException
import dev.sito8943.focushabit.core.network.NetworkException
import dev.sito8943.focushabit.core.sync.SyncCoordinator
import dev.sito8943.focushabit.core.sync.SyncStatus
import dev.sito8943.focushabit.feature.auth.MIN_PASSWORD_LENGTH
import dev.sito8943.focushabit.feature.auth.data.AuthApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Account and sync part of Settings (the device options live in `AppSettings`). */
data class AccountUiState(
    /** The account's email, or null without a session. */
    val email: String? = null,
    val syncStatus: SyncStatus = SyncStatus.Idle,
    val lastSyncAt: Long? = null,
    val pending: Int = 0,
)

enum class PasswordError { CURRENT_REQUIRED, TOO_SHORT, MISMATCH, WRONG_CURRENT, NETWORK, OTHER }

/** Change password: current, new and repeat (same form as SitoNotas and the web). */
data class PasswordFormState(
    val current: String = "",
    val new: String = "",
    val repeat: String = "",
    val loading: Boolean = false,
    val error: PasswordError? = null,
    /** Server detail for [PasswordError.OTHER]. */
    val errorDetail: String? = null,
    /** Changed: the session closes in [SettingsViewModel.SIGN_OUT_DELAY_MILLIS]. */
    val done: Boolean = false,
)

class SettingsViewModel(
    private val session: SessionRepository,
    private val syncCoordinator: SyncCoordinator,
    pendingStats: Flow<PendingStats>,
    lastSyncAt: Flow<Long?>,
    private val authApi: AuthApi,
) : ViewModel() {

    val account: StateFlow<AccountUiState> = combine(
        session.state,
        syncCoordinator.status,
        lastSyncAt,
        pendingStats,
    ) { sessionState, status, lastSync, pending ->
        AccountUiState(
            email = (sessionState as? SessionState.Authenticated)?.session?.let { it.email.ifBlank { it.username } },
            syncStatus = status,
            lastSyncAt = lastSync,
            pending = pending.count,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountUiState())

    private val _password = MutableStateFlow(PasswordFormState())
    val password: StateFlow<PasswordFormState> = _password.asStateFlow()

    fun syncNow() {
        viewModelScope.launch { syncCoordinator.syncNow() }
    }

    /** Signs out; the habits stay on the phone (and pending changes go up on the next sign-in). */
    fun signOut() {
        viewModelScope.launch { session.signOut() }
    }

    fun onCurrentPasswordChange(value: String) = _password.update { it.copy(current = value, error = null) }

    fun onNewPasswordChange(value: String) = _password.update { it.copy(new = value, error = null) }

    fun onRepeatPasswordChange(value: String) = _password.update { it.copy(repeat = value, error = null) }

    /**
     * `POST /auth/password/change`. The server revokes every session, so after
     * the message this phone's is closed too, like the web.
     */
    fun changePassword() {
        val form = _password.value
        val invalid = when {
            form.current.isEmpty() -> PasswordError.CURRENT_REQUIRED
            form.new.length < MIN_PASSWORD_LENGTH -> PasswordError.TOO_SHORT
            form.new != form.repeat -> PasswordError.MISMATCH
            else -> null
        }
        if (invalid != null) {
            _password.update { it.copy(error = invalid) }
            return
        }
        _password.update { it.copy(loading = true, error = null, errorDetail = null) }
        viewModelScope.launch {
            try {
                // Renews the token if needed: the change itself does not retry on
                // 401, because there 401 means "wrong current password".
                authApi.session()
                authApi.changePassword(form.current, form.new)
                _password.value = PasswordFormState(done = true)
                delay(SIGN_OUT_DELAY_MILLIS)
                session.signOut()
                _password.value = PasswordFormState()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                val (kind, detail) = when {
                    error is ApiException && error.status == 401 -> PasswordError.WRONG_CURRENT to null
                    error is NetworkException -> PasswordError.NETWORK to null
                    error is ApiException -> PasswordError.OTHER to (error.body ?: error.message)
                    else -> PasswordError.OTHER to error.message
                }
                _password.update { it.copy(loading = false, error = kind, errorDetail = detail) }
            }
        }
    }

    companion object {
        /** The web's `SIGN_OUT_DELAY_MS`. */
        const val SIGN_OUT_DELAY_MILLIS = 2_000L
    }
}
