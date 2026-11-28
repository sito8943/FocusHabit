package dev.sito8943.focushabit.feature.auth

import dev.sito8943.focushabit.core.network.ApiException
import dev.sito8943.focushabit.core.network.NetworkException
import org.junit.Assert.assertEquals
import org.junit.Test

class AuthErrorMappingTest {

    @Test
    fun `sign-in errors map to what she can act on`() {
        assertEquals(AuthError.NETWORK, NetworkException("sin red").toAuthError())
        assertEquals(AuthError.INVALID_INPUT, ApiException(400).toAuthError())
        assertEquals(AuthError.INVALID_CREDENTIALS, ApiException(401).toAuthError())
        assertEquals(AuthError.ACCOUNT_NOT_FOUND, ApiException(404).toAuthError())
        assertEquals(AuthError.TOO_MANY_ATTEMPTS, ApiException(429).toAuthError())
        assertEquals(AuthError.UNKNOWN, ApiException(500).toAuthError())
        assertEquals(AuthError.UNKNOWN, IllegalStateException().toAuthError())
    }

    @Test
    fun `sign-up errors map like the web`() {
        assertEquals(AuthError.EMAIL_TAKEN, ApiException(409, "Email already registered").toSignUpError())
        assertEquals(AuthError.SIGN_UP_DISABLED, ApiException(400, "auth.register.featureDisabled").toSignUpError())
        assertEquals(AuthError.INVALID_INPUT, ApiException(400, "email is required").toSignUpError())
        assertEquals(AuthError.TOO_MANY_ATTEMPTS, ApiException(429).toSignUpError())
        assertEquals(AuthError.NETWORK, NetworkException("sin red").toSignUpError())
    }
}
