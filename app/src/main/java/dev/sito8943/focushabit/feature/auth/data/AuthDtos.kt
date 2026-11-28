package dev.sito8943.focushabit.feature.auth.data

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable

/**
 * sito-auth contract (`LoginRequest`, `RefreshRequest`, `SignOutRequest`,
 * `ForgotPasswordRequest`, `AuthDto`), same as SitoNotas. Do not invent fields.
 */

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class SignInRequest(
    val email: String,
    val password: String,
    // Without `rememberMe: true` sito-auth issues no refresh token and the
    // session dies in 15 minutes. Json skips defaults, so force it.
    @EncodeDefault val rememberMe: Boolean = true,
)

/** `RegisterRequest`: the server derives the username from the email. */
@Serializable
data class SignUpRequest(
    val email: String,
    val password: String,
)

@Serializable
data class ChangePasswordRequest(
    val currentPassword: String,
    val newPassword: String,
)

@Serializable
data class RefreshRequest(val refreshToken: String)

@Serializable
data class SignOutRequest(val refreshToken: String? = null)

@Serializable
data class ForgotPasswordRequest(
    val email: String,
    val redirectTo: String,
)

/** `AuthDto`. Account fields may be missing in the refresh answer. */
@Serializable
data class AuthResponse(
    val id: Long? = null,
    val username: String? = null,
    val email: String? = null,
    val token: String,
    val refreshToken: String? = null,
    val accessTokenExpiresAt: String? = null,
    val admin: Boolean? = null,
    val emailConfirmed: Boolean? = null,
)

/** 202 answer of forgot-password. */
@Serializable
data class AcceptedResponse(
    val accepted: Boolean = false,
    val message: String? = null,
)
