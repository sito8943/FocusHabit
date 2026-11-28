package dev.sito8943.focushabit.core.auth

import kotlinx.serialization.Serializable

/**
 * Signed-in session as persisted (ported from SitoNotas). Tokens and the
 * account's public details travel together and all encrypted: one write
 * cannot be left half done.
 */
@Serializable
data class AuthSession(
    val userId: Long,
    val username: String,
    val email: String,
    val accessToken: String,
    val refreshToken: String? = null,
    /** ISO-8601, as sito-auth sends it. Null if it did not. */
    val accessTokenExpiresAt: String? = null,
    val emailConfirmed: Boolean = false,
)

/** Result of reading the session from disk. */
sealed interface SessionLoadResult {
    /** No saved session: guest. */
    data object Missing : SessionLoadResult

    /**
     * Something was there but could not be decrypted (Keystore key invalidated,
     * corrupt data). Treated as a dropped session, not as an error to show.
     */
    data object Unreadable : SessionLoadResult

    data class Loaded(val session: AuthSession) : SessionLoadResult
}

interface SessionStore {
    fun load(): SessionLoadResult
    fun save(session: AuthSession)
    fun clear()

    /**
     * Whether the sign-in screen was answered, by signing in or by choosing to
     * continue without an account.
     *
     * Not a session, but auth state, and it is read **synchronously** at start
     * to pick the first screen. Without it, choosing "continue without account"
     * would show the sign-in screen on every launch (and on every language
     * change, which recreates the activity).
     */
    fun loginAnswered(): Boolean
    fun markLoginAnswered()
}
