package dev.sito8943.focushabit.core.network

/**
 * The server answered with an error. Carries the [status] so callers can
 * branch on it: 401 wrong password, 409 email taken, 404 unknown id...
 */
class ApiException(
    val status: Int,
    /** Response body. The backends sometimes answer plain text, not JSON. */
    val body: String? = null,
    message: String = "Request failed with status $status",
) : Exception(message)

/** The request never got an answer: no network, unreachable host or timeout. Retried later on its own. */
class NetworkException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)
