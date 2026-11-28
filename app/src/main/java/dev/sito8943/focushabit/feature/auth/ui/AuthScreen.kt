package dev.sito8943.focushabit.feature.auth.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sito8943.focushabit.R
import dev.sito8943.focushabit.feature.auth.AuthMode
import dev.sito8943.focushabit.feature.auth.AuthUiState
import dev.sito8943.focushabit.ui.patterns.AccountField
import dev.sito8943.focushabit.ui.patterns.FocusCard
import dev.sito8943.focushabit.ui.patterns.FormHeight
import dev.sito8943.focushabit.ui.patterns.TitleText

/**
 * Sign-in and sign-up with the Sito account (sito-auth, shared with
 * SitoNotas and SitoWallet). Stateless: state in, callbacks out.
 *
 * Local-first: "continue without account" keeps everything on the phone; the
 * account only adds sync.
 */
@Composable
fun AuthScreen(
    state: AuthUiState,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onConfirmPasswordChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onForgotPassword: () -> Unit,
    onToggleMode: () -> Unit,
    onContinueWithoutAccount: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val signUp = state.mode == AuthMode.SIGN_UP
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painter = painterResource(R.drawable.logo_glyph),
                contentDescription = null,
                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.tertiary),
                modifier = Modifier.size(64.dp),
            )
            Spacer(Modifier.height(12.dp))
            TitleText(stringResource(R.string.app_name), fontSize = 40.sp, color = MaterialTheme.colorScheme.tertiary)
        }

        FocusCard(Modifier.fillMaxWidth()) {
            Text(
                stringResource(if (signUp) R.string.auth_sign_up_title else R.string.auth_sign_in_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                stringResource(if (signUp) R.string.auth_sign_up_subtitle else R.string.auth_sign_in_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            AccountField(
                value = state.email,
                onValueChange = onEmailChange,
                label = stringResource(R.string.auth_email),
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.loading,
                error = stringResource(R.string.auth_error_email_invalid).takeIf { state.fieldErrors.email },
                keyboardType = KeyboardType.Email,
                contentType = ContentType.EmailAddress,
            )
            AccountField(
                value = state.password,
                onValueChange = onPasswordChange,
                label = stringResource(R.string.auth_password),
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.loading,
                error = when {
                    state.fieldErrors.password -> stringResource(R.string.auth_error_password_required)
                    state.fieldErrors.passwordTooShort -> stringResource(R.string.auth_error_password_too_short)
                    else -> null
                },
                password = true,
                imeAction = if (signUp) ImeAction.Next else ImeAction.Done,
                contentType = if (signUp) ContentType.NewPassword else ContentType.Password,
                onDone = { if (state.canSubmit) onSubmit() },
            )
            if (signUp) {
                AccountField(
                    value = state.confirmPassword,
                    onValueChange = onConfirmPasswordChange,
                    label = stringResource(R.string.auth_confirm_password),
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.loading,
                    error = stringResource(R.string.auth_error_passwords_differ).takeIf { state.fieldErrors.confirmPassword },
                    password = true,
                    imeAction = ImeAction.Done,
                    contentType = ContentType.NewPassword,
                    onDone = { if (state.canSubmit) onSubmit() },
                )
            }

            state.error?.let {
                Text(
                    stringResource(it.messageRes()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (state.resetSent) {
                Text(
                    stringResource(R.string.auth_reset_sent),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onSubmit,
                enabled = state.canSubmit,
                modifier = Modifier.fillMaxWidth().height(FormHeight),
                shape = RoundedCornerShape(12.dp),
            ) {
                if (state.loading) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                } else {
                    Text(stringResource(if (signUp) R.string.auth_sign_up else R.string.auth_sign_in))
                }
            }
            if (!signUp) {
                TextButton(onClick = onForgotPassword, enabled = !state.loading, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.auth_forgot_password))
                }
            }
            TextButton(onClick = onToggleMode, enabled = !state.loading, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (signUp) R.string.auth_to_sign_in else R.string.auth_to_sign_up))
            }
        }

        OutlinedButton(
            onClick = onContinueWithoutAccount,
            enabled = !state.loading,
            modifier = Modifier.fillMaxWidth().height(FormHeight),
            shape = RoundedCornerShape(12.dp),
        ) {
            Text(stringResource(R.string.auth_continue_without_account))
        }
        Text(
            stringResource(R.string.auth_local_first_hint),
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
