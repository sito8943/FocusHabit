package dev.sito8943.focushabit.feature.auth

/** Why an auth attempt failed, already interpreted. */
enum class AuthError {
    /** 401 on sign-in. */
    INVALID_CREDENTIALS,

    /** 404 on sign-in. */
    ACCOUNT_NOT_FOUND,

    /** 400: the backend rejected the payload. */
    INVALID_INPUT,

    /** No network, unreachable host or timeout. */
    NETWORK,

    /** 409 on sign-up. */
    EMAIL_TAKEN,

    /** 400 `auth.register.featureDisabled`. */
    SIGN_UP_DISABLED,

    /** 429: sito-auth's attempt limit. */
    TOO_MANY_ATTEMPTS,

    UNKNOWN,
}

/** Local validation, before touching the network. */
data class AuthFieldErrors(
    val email: Boolean = false,
    val password: Boolean = false,
    /** Sign-up: under [MIN_PASSWORD_LENGTH] characters. */
    val passwordTooShort: Boolean = false,
    /** Sign-up: the repetition does not match. */
    val confirmPassword: Boolean = false,
) {
    val any: Boolean get() = email || password || passwordTooShort || confirmPassword
}

/** sito-auth's `MIN_PASSWORD_LENGTH`. */
const val MIN_PASSWORD_LENGTH = 6

enum class AuthMode { SIGN_IN, SIGN_UP }

data class AuthUiState(
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val mode: AuthMode = AuthMode.SIGN_IN,
    val loading: Boolean = false,
    val error: AuthError? = null,
    val fieldErrors: AuthFieldErrors = AuthFieldErrors(),
    /** The password reset email was requested. */
    val resetSent: Boolean = false,
) {
    val canSubmit: Boolean
        get() = !loading && email.isNotBlank() && password.isNotBlank() &&
            (mode == AuthMode.SIGN_IN || confirmPassword.isNotBlank())
}
