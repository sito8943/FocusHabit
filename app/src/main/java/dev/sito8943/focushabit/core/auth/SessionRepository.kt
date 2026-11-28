package dev.sito8943.focushabit.core.auth

import dev.sito8943.focushabit.core.network.ApiException
import dev.sito8943.focushabit.core.network.AuthTokenSupplier
import dev.sito8943.focushabit.core.network.RefreshOutcome
import dev.sito8943.focushabit.feature.auth.data.AuthApi
import dev.sito8943.focushabit.feature.auth.data.AuthResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Who is using the app right now. */
sealed interface SessionState {
    /** Disk not read yet. */
    data object Loading : SessionState

    /** No session. The app works the same: it is local-first. */
    data object Guest : SessionState

    data class Authenticated(val session: AuthSession) : SessionState
}

/**
 * Owner of the session (ported from SitoNotas): reads it at start, saves it
 * encrypted, refreshes it and drops it when the server rejects it.
 *
 * Implements `AuthTokenSupplier` so `RestClient` can ask for the token and the
 * refresh without the network layer knowing anything else about auth.
 */
class SessionRepository(
    private val store: SessionStore,
    private val api: () -> AuthApi,
    private val scope: CoroutineScope,
) : AuthTokenSupplier {

    private val _state = MutableStateFlow<SessionState>(SessionState.Loading)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private val refreshMutex = Mutex()

    /**
     * Single-flight. A burst of authenticated requests (the sync pull) can get
     * 401 at once; refresh ONCE and make them all wait for it. The refresh
     * token rotates and is consumed on use, so two refreshes in parallel would
     * invalidate each other and cause a false sign-out.
     */
    private var refreshInFlight: Deferred<RefreshOutcome>? = null

    /** Called once at process start. */
    fun restore() {
        _state.value = when (val result = store.load()) {
            is SessionLoadResult.Loaded -> SessionState.Authenticated(result.session)
            SessionLoadResult.Missing, SessionLoadResult.Unreadable -> SessionState.Guest
        }
    }

    /** Whether the sign-in screen was answered. Read synchronously to pick the first screen. */
    fun loginAnswered(): Boolean = store.loginAnswered()

    /** She chose to continue without an account. Remembered, so the sign-in screen does not come back. */
    fun continueAsGuest() {
        store.markLoginAnswered()
        _state.value = SessionState.Guest
    }

    /** Persists a session just obtained (sign-in or sign-up). */
    fun onAuthenticated(response: AuthResponse) {
        val session = AuthSession(
            userId = requireNotNull(response.id) { "The auth response has no id" },
            username = response.username.orEmpty(),
            email = response.email.orEmpty(),
            accessToken = response.token,
            refreshToken = response.refreshToken,
            accessTokenExpiresAt = response.accessTokenExpiresAt,
            emailConfirmed = response.emailConfirmed ?: false,
        )
        store.save(session)
        store.markLoginAnswered()
        _state.value = SessionState.Authenticated(session)
    }

    /** Local sign-out does not depend on the server answering. Local data stays. */
    suspend fun signOut() {
        val current = currentSession()
        runCatching { api().signOut(current?.refreshToken) }
        clearSession()
    }

    override suspend fun accessToken(): String? = currentSession()?.accessToken

    override suspend fun refresh(): RefreshOutcome {
        val deferred = refreshMutex.withLock {
            refreshInFlight ?: scope.async { performRefresh() }.also { refreshInFlight = it }
        }
        return try {
            deferred.await()
        } finally {
            refreshMutex.withLock {
                if (refreshInFlight === deferred) refreshInFlight = null
            }
        }
    }

    override suspend fun onSessionExpired() = clearSession()

    /** Only an explicit NO from the server ends the session. */
    private suspend fun performRefresh(): RefreshOutcome {
        // No refresh token: nothing to swap, and waiting for network will not bring one.
        val refreshToken = currentSession()?.refreshToken ?: return RefreshOutcome.REJECTED
        val response = try {
            api().refresh(refreshToken)
        } catch (error: ApiException) {
            // 4xx is the backend saying the token is no good. 5xx is the
            // backend broken, which says nothing about the token.
            return if (error.status in CLIENT_ERRORS) RefreshOutcome.REJECTED else RefreshOutcome.UNREACHABLE
        } catch (error: Exception) {
            // No network, timeout or an unreadable answer: none of it proves the session expired.
            return RefreshOutcome.UNREACHABLE
        }

        val previous = currentSession() ?: return RefreshOutcome.REJECTED
        val updated = previous.copy(
            accessToken = response.token,
            // The backend rotates the refresh token; keep the old one if it sent none.
            refreshToken = response.refreshToken ?: previous.refreshToken,
            accessTokenExpiresAt = response.accessTokenExpiresAt ?: previous.accessTokenExpiresAt,
        )
        store.save(updated)
        _state.value = SessionState.Authenticated(updated)
        return RefreshOutcome.REFRESHED
    }

    private fun clearSession() {
        store.clear()
        _state.value = SessionState.Guest
    }

    private fun currentSession(): AuthSession? = (_state.value as? SessionState.Authenticated)?.session

    private companion object {
        val CLIENT_ERRORS = 400..499
    }
}
