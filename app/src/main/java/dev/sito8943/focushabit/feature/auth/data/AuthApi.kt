package dev.sito8943.focushabit.feature.auth.data

import dev.sito8943.focushabit.core.network.HttpMethod
import dev.sito8943.focushabit.core.network.RestClient

/**
 * sito-auth endpoints (`servers/auth`). The same sign-in service as SitoNotas
 * and SitoWallet: one account for all of them.
 *
 * HTTP only: the session store belongs to `SessionRepository`. The `client`
 * points to `AUTH_BASE_URL`, not to the habits API.
 */
class AuthApi(private val client: RestClient) {

    suspend fun signIn(email: String, password: String): AuthResponse =
        client.post(SIGN_IN, SignInRequest(email = email, password = password))

    /** The refresh token rotates: the backend returns a new one and voids the old one. */
    suspend fun refresh(refreshToken: String): AuthResponse =
        client.post(REFRESH, RefreshRequest(refreshToken))

    suspend fun session(): AuthResponse = client.get(SESSION, auth = true)

    suspend fun signOut(refreshToken: String?) {
        client.postForUnit(SIGN_OUT, SignOutRequest(refreshToken), auth = true)
    }

    /**
     * Returns an `AuthDto` without refresh token, so the caller signs in right
     * after with `rememberMe`. 409 = email taken; 400 with
     * `auth.register.featureDisabled` = sign-up off on the server.
     */
    suspend fun signUp(email: String, password: String): AuthResponse =
        client.post(SIGN_UP, SignUpRequest(email = email, password = password))

    /**
     * 204 without body. Revokes every session, this phone's included.
     *
     * No refresh on 401: here 401 means "wrong current password", not an
     * expired token (the caller renews the session first with [session]).
     */
    suspend fun changePassword(currentPassword: String, newPassword: String) {
        client.execute(
            path = PASSWORD_CHANGE,
            method = HttpMethod.POST,
            body = client.encode(ChangePasswordRequest(currentPassword, newPassword)),
            auth = true,
            allowRefresh = false,
        )
    }

    /** The email link is completed by the notes web app: same account. */
    suspend fun forgotPassword(email: String): AcceptedResponse =
        client.post(PASSWORD_FORGOT, ForgotPasswordRequest(email, WEB_UPDATE_PASSWORD_URL))

    private companion object {
        const val SIGN_IN = "/auth/sign-in"
        const val SIGN_OUT = "/auth/sign-out"
        const val REFRESH = "/auth/refresh"
        const val SESSION = "/auth/session"
        const val PASSWORD_FORGOT = "/auth/password/forgot"
        const val SIGN_UP = "/auth/sign-up"
        const val PASSWORD_CHANGE = "/auth/password/change"

        /** Same target as SitoNotas: the account is shared and the web flow exists there. */
        const val WEB_UPDATE_PASSWORD_URL = "https://notas.sito8943.com/auth/update-password"
    }
}
