package dev.sito8943.focushabit.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.input.ImeAction
import dev.sito8943.focushabit.core.sync.SyncStatus
import dev.sito8943.kit.auth.PasswordError
import dev.sito8943.kit.auth.PasswordFormState
import dev.sito8943.focushabit.ui.patterns.AccountField
import dev.sito8943.focushabit.ui.patterns.FormHeight
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sito8943.focushabit.BuildConfig
import dev.sito8943.focushabit.R
import dev.sito8943.focushabit.core.icons.Fa
import dev.sito8943.focushabit.core.icons.FaIcon
import dev.sito8943.focushabit.core.settings.AppLanguage
import dev.sito8943.focushabit.core.settings.ThemeMode
import dev.sito8943.focushabit.core.settings.WeekStart
import dev.sito8943.focushabit.ui.patterns.FocusCard
import dev.sito8943.focushabit.ui.patterns.SectionLabel
import dev.sito8943.focushabit.ui.patterns.TitleText

@Composable
fun SettingsScreen(
    account: AccountUiState,
    password: PasswordFormState,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onSyncNow: () -> Unit,
    onCurrentPasswordChange: (String) -> Unit,
    onNewPasswordChange: (String) -> Unit,
    onRepeatPasswordChange: (String) -> Unit,
    onChangePassword: () -> Unit,
    language: AppLanguage,
    theme: ThemeMode,
    weekStart: WeekStart,
    onLanguage: (AppLanguage) -> Unit,
    onTheme: (ThemeMode) -> Unit,
    onWeekStart: (WeekStart) -> Unit,
    onCategories: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { FaIcon(Fa.Back, stringResource(R.string.common_back), Modifier.size(20.dp)) }
            TitleText(
                stringResource(R.string.settings_title),
                fontSize = 28.sp,
                color = MaterialTheme.colorScheme.tertiary,
            )
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AccountCard(account, onSignIn, onSignOut)
            if (account.email != null) {
                SyncCard(account, onSyncNow)
                SecurityCard(password, onCurrentPasswordChange, onNewPasswordChange, onRepeatPasswordChange, onChangePassword)
            }
            Choice(
                label = stringResource(R.string.settings_language),
                options = AppLanguage.entries,
                selected = language,
                text = {
                    when (it) {
                        AppLanguage.System -> stringResource(R.string.settings_system)
                        AppLanguage.Spanish -> "Español"
                        AppLanguage.English -> "English"
                    }
                },
                onSelect = onLanguage,
            )
            Choice(
                label = stringResource(R.string.settings_theme),
                options = ThemeMode.entries,
                selected = theme,
                text = {
                    stringResource(
                        when (it) {
                            ThemeMode.System -> R.string.settings_system
                            ThemeMode.Light -> R.string.settings_theme_light
                            ThemeMode.Dark -> R.string.settings_theme_dark
                        },
                    )
                },
                onSelect = onTheme,
            )
            Choice(
                label = stringResource(R.string.settings_week_start),
                options = WeekStart.entries,
                selected = weekStart,
                text = {
                    stringResource(if (it == WeekStart.Sunday) R.string.settings_sunday else R.string.settings_monday)
                },
                onSelect = onWeekStart,
            )

            FocusCard(Modifier.fillMaxWidth()) {
                SectionLabel(stringResource(R.string.settings_data))
                Spacer(Modifier.height(8.dp))
                SettingsLink(Fa.Tag, stringResource(R.string.categories_title), stringResource(R.string.settings_categories_hint), onCategories)
            }

            FocusCard(Modifier.fillMaxWidth()) {
                SectionLabel(stringResource(R.string.settings_about))
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    stringResource(R.string.form_icon_credit),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(R.string.settings_fonts_credit),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> Choice(
    label: String,
    options: List<T>,
    selected: T,
    text: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    FocusCard(Modifier.fillMaxWidth()) {
        SectionLabel(label)
        Spacer(Modifier.height(10.dp))
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, option ->
                SegmentedButton(
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    shape = SegmentedButtonDefaults.itemShape(index, options.size),
                ) { Text(text(option), maxLines = 1) }
            }
        }
    }
}

@Composable
private fun SettingsLink(icon: String, title: String, hint: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            FaIcon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.tertiary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FaIcon(Fa.ChevronRight, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Guest: what an account adds and "Sign in". Signed in: who, and "Sign out" (confirmed). */
@Composable
private fun AccountCard(account: AccountUiState, onSignIn: () -> Unit, onSignOut: () -> Unit) {
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }
    FocusCard(Modifier.fillMaxWidth()) {
        SectionLabel(stringResource(R.string.settings_account))
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            FaIcon(Fa.User, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.tertiary)
            Spacer(Modifier.width(12.dp))
            Text(
                account.email?.let { stringResource(R.string.settings_signed_in_as, it) }
                    ?: stringResource(R.string.settings_no_account),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(12.dp))
        if (account.email == null) {
            Button(onClick = onSignIn, modifier = Modifier.fillMaxWidth().height(FormHeight), shape = RoundedCornerShape(12.dp)) {
                Text(stringResource(R.string.auth_sign_in))
            }
        } else {
            OutlinedButton(
                onClick = { confirmSignOut = true },
                modifier = Modifier.fillMaxWidth().height(FormHeight),
                shape = RoundedCornerShape(12.dp),
            ) {
                FaIcon(Fa.SignOut, null, Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.settings_sign_out))
            }
        }
    }
    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text(stringResource(R.string.settings_sign_out)) },
            text = {
                Text(
                    stringResource(
                        if (account.pending > 0) R.string.settings_sign_out_pending else R.string.settings_sign_out_message,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmSignOut = false
                    onSignOut()
                }) { Text(stringResource(R.string.settings_sign_out), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmSignOut = false }) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }
}

@Composable
private fun SyncCard(account: AccountUiState, onSyncNow: () -> Unit) {
    val syncing = account.syncStatus is SyncStatus.Syncing
    FocusCard(Modifier.fillMaxWidth()) {
        SectionLabel(stringResource(R.string.settings_sync))
        Spacer(Modifier.height(10.dp))
        Text(syncStatusText(account.syncStatus), style = MaterialTheme.typography.bodyMedium)
        account.lastSyncAt?.let {
            Text(
                stringResource(R.string.settings_sync_last, formatDateTime(it)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            if (account.pending == 0) {
                stringResource(R.string.settings_sync_nothing_pending)
            } else {
                pluralStringResource(R.plurals.settings_sync_pending, account.pending, account.pending)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onSyncNow,
            enabled = !syncing,
            modifier = Modifier.fillMaxWidth().height(FormHeight),
            shape = RoundedCornerShape(12.dp),
        ) {
            if (syncing) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                FaIcon(Fa.Sync, null, Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.sync_now))
            }
        }
    }
}

/** Change the account password (sito-auth: every product of the account). */
@Composable
private fun SecurityCard(
    form: PasswordFormState,
    onCurrentChange: (String) -> Unit,
    onNewChange: (String) -> Unit,
    onRepeatChange: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    val enabled = !form.loading && !form.done
    FocusCard(Modifier.fillMaxWidth()) {
        SectionLabel(stringResource(R.string.settings_security))
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.settings_security_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        AccountField(
            value = form.current,
            onValueChange = onCurrentChange,
            label = stringResource(R.string.settings_current_password),
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            password = true,
            contentType = ContentType.Password,
            error = when (form.error) {
                PasswordError.CURRENT_REQUIRED -> stringResource(R.string.auth_error_password_required)
                PasswordError.WRONG_CURRENT -> stringResource(R.string.settings_password_wrong_current)
                else -> null
            },
        )
        AccountField(
            value = form.new,
            onValueChange = onNewChange,
            label = stringResource(R.string.settings_new_password),
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            password = true,
            contentType = ContentType.NewPassword,
            error = stringResource(R.string.auth_error_password_too_short).takeIf { form.error == PasswordError.TOO_SHORT },
        )
        AccountField(
            value = form.repeat,
            onValueChange = onRepeatChange,
            label = stringResource(R.string.settings_repeat_password),
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            password = true,
            imeAction = ImeAction.Done,
            contentType = ContentType.NewPassword,
            error = stringResource(R.string.auth_error_passwords_differ).takeIf { form.error == PasswordError.MISMATCH },
        )
        when {
            form.done -> Text(
                stringResource(R.string.settings_password_updated),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
            form.error == PasswordError.NETWORK -> Text(
                stringResource(R.string.auth_error_network),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            form.error == PasswordError.OTHER -> Text(
                stringResource(R.string.settings_password_failed, form.errorDetail.orEmpty()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = onSubmit,
            enabled = enabled && form.current.isNotEmpty() && form.new.isNotEmpty() && form.repeat.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().height(FormHeight),
            shape = RoundedCornerShape(12.dp),
        ) {
            if (form.loading) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                FaIcon(Fa.Lock, null, Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.settings_change_password))
            }
        }
    }
}

@Composable
private fun syncStatusText(status: SyncStatus): String = when (status) {
    SyncStatus.Idle -> stringResource(R.string.settings_sync_idle)
    SyncStatus.Syncing -> stringResource(R.string.settings_sync_running)
    is SyncStatus.UpToDate -> stringResource(R.string.settings_sync_ok)
    is SyncStatus.Failed ->
        if (status.offline) stringResource(R.string.settings_sync_offline)
        else stringResource(R.string.settings_sync_failed, status.message)
    is SyncStatus.AccountSwitch -> stringResource(R.string.settings_sync_account_switch)
}

private fun formatDateTime(epochMillis: Long): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
        .withLocale(Locale.getDefault())
        .format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))
