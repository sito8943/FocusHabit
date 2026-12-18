package dev.sito8943.focushabit.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sito8943.focushabit.BuildConfig
import dev.sito8943.focushabit.R
import dev.sito8943.focushabit.core.icons.Fa
import dev.sito8943.focushabit.core.icons.FaIcon
import dev.sito8943.focushabit.core.settings.AppLanguage
import dev.sito8943.focushabit.core.settings.ThemeMode
import dev.sito8943.focushabit.core.settings.WeekStart
import dev.sito8943.focushabit.ui.patterns.TitleText
import dev.sito8943.kit.auth.PasswordFormState
import dev.sito8943.kit.ui.settings.AccountSection
import dev.sito8943.kit.ui.settings.ProvideSettingsStyle
import dev.sito8943.kit.ui.settings.SecuritySection
import dev.sito8943.kit.ui.settings.SettingsDefaults
import dev.sito8943.kit.ui.settings.SettingsDivider
import dev.sito8943.kit.ui.settings.SettingsLinkRow
import dev.sito8943.kit.ui.settings.SettingsNote
import dev.sito8943.kit.ui.settings.SettingsRow
import dev.sito8943.kit.ui.settings.SettingsSection
import dev.sito8943.kit.ui.settings.SettingsSegmentedRow
import dev.sito8943.kit.ui.settings.SyncSection

/**
 * Settings with SitoKit's cells. The cards keep FocusCard's look (20 dp,
 * white on the tinted background, hairline shadow) and the headers
 * SectionLabel's (uppercase, letter-spaced).
 */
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
        ProvideSettingsStyle(focusSettingsStyle()) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                AccountSection(
                    email = account.email,
                    pending = account.pending,
                    onSignIn = onSignIn,
                    onSignOut = onSignOut,
                    accountIcon = { CellIcon(Fa.User) },
                    signOutIcon = { CellIcon(Fa.SignOut, tinted = false) },
                )
                if (account.email != null) {
                    SyncSection(
                        status = account.syncStatus,
                        lastSyncAt = account.lastSyncAt,
                        pending = account.pending,
                        onSyncNow = onSyncNow,
                        onRetry = onSyncNow,
                        syncIcon = { CellIcon(Fa.Sync, tinted = false) },
                    )
                    SecuritySection(
                        form = password,
                        onCurrentChange = onCurrentPasswordChange,
                        onNewChange = onNewPasswordChange,
                        onRepeatChange = onRepeatPasswordChange,
                        onSubmit = onChangePassword,
                        passwordIcon = { CellIcon(Fa.Lock, tinted = false) },
                    )
                }

                SettingsSection(stringResource(R.string.settings_preferences)) {
                    SettingsSegmentedRow(
                        title = stringResource(R.string.settings_language),
                        options = AppLanguage.entries,
                        selected = language,
                        label = {
                            when (it) {
                                AppLanguage.System -> stringResource(R.string.settings_system)
                                AppLanguage.Spanish -> "Español"
                                AppLanguage.English -> "English"
                            }
                        },
                        onSelect = onLanguage,
                    )
                    SettingsDivider()
                    SettingsSegmentedRow(
                        title = stringResource(R.string.settings_theme),
                        options = ThemeMode.entries,
                        selected = theme,
                        label = {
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
                    SettingsDivider()
                    SettingsSegmentedRow(
                        title = stringResource(R.string.settings_week_start),
                        options = WeekStart.entries,
                        selected = weekStart,
                        label = {
                            stringResource(if (it == WeekStart.Sunday) R.string.settings_sunday else R.string.settings_monday)
                        },
                        onSelect = onWeekStart,
                    )
                }

                SettingsSection(stringResource(R.string.settings_data)) {
                    SettingsLinkRow(
                        title = stringResource(R.string.categories_title),
                        subtitle = stringResource(R.string.settings_categories_hint),
                        leading = { CellIcon(Fa.Tag) },
                        onClick = onCategories,
                    )
                }

                SettingsSection(stringResource(R.string.settings_about)) {
                    SettingsRow(title = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME))
                    SettingsDivider()
                    SettingsNote(stringResource(R.string.form_icon_credit), style = MaterialTheme.typography.bodySmall)
                    SettingsNote(stringResource(R.string.settings_fonts_credit), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

/** FocusCard and SectionLabel, as SitoKit cell style. */
@Composable
private fun focusSettingsStyle() = SettingsDefaults.style(
    shape = RoundedCornerShape(12.dp),
    border = null,
    shadowElevation = 1.dp,
    headerStyle = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium, letterSpacing = 1.6.sp),
)

/** Font Awesome glyph for a cell; [tinted] = brand colour (navy), else the cell's own colour. */
@Composable
private fun CellIcon(name: String, tinted: Boolean = true) {
    if (tinted) {
        FaIcon(name, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.tertiary)
    } else {
        FaIcon(name, null, Modifier.size(18.dp))
    }
}
