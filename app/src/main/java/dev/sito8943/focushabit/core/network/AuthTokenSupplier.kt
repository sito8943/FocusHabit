package dev.sito8943.focushabit.core.network

/**
 * All `RestClient` needs to know about the session. Keeps the network layer
 * independent from auth: `SessionRepository` implements it and `AppContainer`
 * wires them (same as SitoNotas and SitoWallet).
 */
interface AuthTokenSupplier {

    suspend fun accessToken(): String?

    /**
     * Swaps the refresh token for a new access token.
     *
     * Not a yes/no: "the server rejected the token" and "could not talk to the
     * server" decide whether the session survives. See [RefreshOutcome].
     *
     * Implementations must be single-flight (see `SessionRepository`).
     */
    suspend fun refresh(): RefreshOutcome

    /** The refresh could not recover the session: back to guest. */
    suspend fun onSessionExpired()
}

/**
 * Why this is not a `Boolean`: a refresh can fail for two reasons that ask for
 * opposite reactions.
 *
 * If the backend **rejects** the refresh token, the session is dead and the
 * only way out is signing in again. If the phone lost coverage, the token is
 * still valid: signing out there kicks her out of her account for stepping
 * into a lift, and asks for the password exactly when there is no network to
 * check it.
 *
 * When in doubt the session stays: at worst the next request fails with a
 * network error, which is recoverable; a sign-out is not.
 */
enum class RefreshOutcome {
    /** New token saved; the request can be retried. */
    REFRESHED,

    /** The server said no. The session ends. */
    REJECTED,

    /** No answer (no network, timeout, 5xx). The session stays. */
    UNREACHABLE,
}
