package dev.sito8943.focushabit.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.sito8943.focushabit.core.auth.SessionRepository
import dev.sito8943.focushabit.core.network.ApiException
import dev.sito8943.focushabit.core.network.NetworkException
import dev.sito8943.focushabit.feature.auth.data.AuthApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Sign-in and sign-up against sito-auth, same flow as SitoNotas. */
class AuthViewModel(
    private val api: AuthApi,
    private val session: SessionRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    fun onEmailChange(value: String) = _state.update {
        it.copy(email = value.trim(), error = null, resetSent = false, fieldErrors = it.fieldErrors.copy(email = false))
    }

    fun onPasswordChange(value: String) = _state.update {
        it.copy(
            password = value,
            error = null,
            fieldErrors = it.fieldErrors.copy(password = false, passwordTooShort = false),
        )
    }

    fun onConfirmPasswordChange(value: String) = _state.update {
        it.copy(confirmPassword = value, error = null, fieldErrors = it.fieldErrors.copy(confirmPassword = false))
    }

    /** Sign in <-> create account, keeping the email. */
    fun toggleMode() = _state.update {
        AuthUiState(email = it.email, mode = if (it.mode == AuthMode.SIGN_IN) AuthMode.SIGN_UP else AuthMode.SIGN_IN)
    }

    /** She chose to keep using the app without an account. */
    fun continueAsGuest() = session.continueAsGuest()

    fun submit() = when (_state.value.mode) {
        AuthMode.SIGN_IN -> signIn()
        AuthMode.SIGN_UP -> signUp()
    }

    private fun signIn() {
        val current = _state.value
        val errors = AuthFieldErrors(email = !current.email.isValidEmail(), password = current.password.isEmpty())
        if (errors.any) {
            _state.update { it.copy(fieldErrors = errors) }
            return
        }
        run({ it.toAuthError() }) {
            session.onAuthenticated(api.signIn(current.email, current.password))
        }
    }

    /**
     * The sign-up `AuthDto` has no refresh token, so it signs in right after
     * with `rememberMe` for the session to last.
     */
    private fun signUp() {
        val current = _state.value
        val errors = AuthFieldErrors(
            email = !current.email.isValidEmail(),
            password = current.password.isEmpty(),
            passwordTooShort = current.password.isNotEmpty() && current.password.length < MIN_PASSWORD_LENGTH,
            confirmPassword = current.confirmPassword != current.password,
        )
        if (errors.any) {
            _state.update { it.copy(fieldErrors = errors) }
            return
        }
        run({ it.toSignUpError() }) {
            api.signUp(current.email, current.password)
            session.onAuthenticated(api.signIn(current.email, current.password))
        }
    }

    /** Asks sito-auth for the reset email of the typed address. */
    fun forgotPassword() {
        val current = _state.value
        if (!current.email.isValidEmail()) {
            _state.update { it.copy(fieldErrors = it.fieldErrors.copy(email = true)) }
            return
        }
        run({ it.toAuthError() }) {
            api.forgotPassword(current.email)
            _state.update { it.copy(loading = false, resetSent = true) }
        }
    }

    /** `loading` stays on after a sign-in: the screen closes when the session changes. */
    private fun run(mapError: (Throwable) -> AuthError, block: suspend () -> Unit) {
        _state.update { it.copy(loading = true, error = null, resetSent = false) }
        viewModelScope.launch {
            try {
                block()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _state.update { it.copy(loading = false, error = mapError(error)) }
            }
        }
    }
}

internal fun Throwable.toAuthError(): AuthError = when (this) {
    is NetworkException -> AuthError.NETWORK
    is ApiException -> when (status) {
        400 -> AuthError.INVALID_INPUT
        401 -> AuthError.INVALID_CREDENTIALS
        404 -> AuthError.ACCOUNT_NOT_FOUND
        429 -> AuthError.TOO_MANY_ATTEMPTS
        else -> AuthError.UNKNOWN
    }
    else -> AuthError.UNKNOWN
}

/** `POST /auth/sign-up` errors (plain-text bodies). */
internal fun Throwable.toSignUpError(): AuthError = when {
    this is ApiException && status == 409 -> AuthError.EMAIL_TAKEN
    this is ApiException && status == 400 && body?.contains(SIGN_UP_DISABLED) == true -> AuthError.SIGN_UP_DISABLED
    else -> toAuthError()
}

private const val SIGN_UP_DISABLED = "auth.register.featureDisabled"

/** Lax on purpose: the backend is the one that decides. */
private fun String.isValidEmail(): Boolean = isNotBlank() && contains('@') && substringAfter('@').contains('.')
