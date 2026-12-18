package dev.sito8943.focushabit.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.sito8943.focushabit.R
import dev.sito8943.focushabit.core.icons.Fa
import dev.sito8943.focushabit.core.icons.FaIcon
import dev.sito8943.kit.auth.SessionState
import dev.sito8943.focushabit.core.di.AppContainer
import dev.sito8943.kit.sync.SyncStatus
import dev.sito8943.kit.ui.auth.AuthScreen
import dev.sito8943.focushabit.feature.calendar.CalendarScreen
import dev.sito8943.focushabit.feature.categories.CategoriesScreen
import dev.sito8943.focushabit.feature.form.HabitFormScreen
import dev.sito8943.focushabit.feature.settings.SettingsScreen
import androidx.activity.compose.LocalActivity
import dev.sito8943.focushabit.feature.habit.HabitDetailScreen
import dev.sito8943.focushabit.feature.today.TodayScreen
import dev.sito8943.focushabit.ui.patterns.FocusCard
import dev.sito8943.focushabit.ui.patterns.TitleText

private enum class Tab { Today, Calendar }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(container: AppContainer) {
    val session = container.sessionRepository
    /**
     * Sign-in screen: first launch until answered (signed in or "continue
     * without account"), like SitoNotas, or opened from Settings. The session
     * is restored synchronously in `FocusHabitApp`, so this is known now.
     */
    var showAuth by rememberSaveable {
        mutableStateOf(session.state.value !is SessionState.Authenticated && !session.loginAnswered())
    }
    /** Opened from Settings: back closes it. On first launch back leaves the app. */
    var authFromSettings by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(Tab.Today) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    /** Over whatever opened it (Settings or the habit form), which stays below. */
    var showCategories by rememberSaveable { mutableStateOf(false) }
    var openHabit by rememberSaveable { mutableStateOf<Long?>(null) }
    /** Habit form: [NEW_HABIT] to create, an id to edit, null when closed. */
    var form by rememberSaveable { mutableStateOf<Long?>(null) }
    /** Category created from the form's "Manage": selected for that habit on return. */
    var createdCategory by rememberSaveable { mutableStateOf<Long?>(null) }
    /**
     * Bumped on every opening, and part of the form ViewModel's key: each
     * opening gets a fresh form. With a fixed key the activity-scoped ViewModel
     * was reused, still holding the last habit and `saving = true`, so the
     * next "+" showed old data and could not save. rememberSaveable keeps the
     * draft across rotation.
     */
    var formSession by rememberSaveable { mutableIntStateOf(0) }
    fun openForm(target: Long) {
        formSession++
        form = target
    }

    val today = viewModel { container.createTodayViewModel() }
    val calendar = viewModel { container.createCalendarViewModel() }
    val syncStatus by container.syncCoordinator.status.collectAsStateWithLifecycle()
    val sessionState by session.state.collectAsStateWithLifecycle()
    val signedIn = sessionState is SessionState.Authenticated

    LifecycleResumeEffect(Unit) {
        container.dates.onResume()
        onPauseOrDispose { }
    }

    BackHandler(enabled = tab != Tab.Today) { tab = Tab.Today }

    if (showAuth) {
        AuthRoute(
            container,
            closable = authFromSettings,
            onClose = {
                showAuth = false
                authFromSettings = false
            },
        )
        return
    }

    if (showCategories) {
        CategoriesRoute(
            container,
            onClose = { showCategories = false },
            // Only when opened from the habit form: she expects a new category to be this habit's.
            onCreated = if (form != null) { id -> createdCategory = id } else null,
        )
        return
    }
    if (showSettings) {
        SettingsRoute(
            container,
            onClose = { showSettings = false },
            onSignIn = {
                authFromSettings = true
                showAuth = true
            },
            onCategories = { showCategories = true },
        )
        return
    }
    form?.let { target ->
        HabitFormRoute(
            container,
            target.takeIf { it != NEW_HABIT },
            formSession,
            onClose = { form = null },
            onManageCategories = { showCategories = true },
            createdCategory = createdCategory,
            onCreatedCategoryApplied = { createdCategory = null },
        )
        return
    }
    openHabit?.let { habitId ->
        HabitDetailRoute(container, habitId, onClose = { openHabit = null }, onEdit = { openForm(habitId) })
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TitleText(
                            stringResource(R.string.app_name),
                            fontSize = 28.sp,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                },
                actions = {
                    if (signedIn) SyncButton(syncStatus) { container.syncCoordinator.requestSync() }
                    IconButton(onClick = { showSettings = true }) {
                        FaIcon(Fa.Settings, contentDescription = stringResource(R.string.settings_title), Modifier.size(22.dp))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        bottomBar = {
            // Same bar as SitoWallet: full-width Material 3, label under the icon,
            // accent on the active tab. The centre is the filled "+".
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                TabItem(Tab.Today, tab, Fa.Today, R.string.tab_today) { tab = it }
                Box(Modifier.weight(1f).align(Alignment.CenterVertically), contentAlignment = Alignment.Center) {
                    Surface(
                        onClick = { openForm(NEW_HABIT) },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shadowElevation = 2.dp,
                        modifier = Modifier.size(52.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            FaIcon(Fa.Plus, stringResource(R.string.habit_new), Modifier.size(24.dp))
                        }
                    }
                }
                TabItem(Tab.Calendar, tab, Fa.Calendar, R.string.tab_calendar) { tab = it }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        // The bottom bar's inset is already in `padding`; the keyboard is not:
        // without imePadding the add form stays hidden under it (edge-to-edge).
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding(),
        ) {
            SyncBanner(syncStatus)
            when (tab) {
                Tab.Today -> {
                    val state by today.state.collectAsStateWithLifecycle()
                    TodayScreen(
                        state = state,
                        onToggle = today::toggle,
                        onOpen = { openHabit = it },
                        onSelectDay = today::select,
                        onBackToToday = today::backToToday,
                        onOptions = today::setOptions,
                    )
                }

                Tab.Calendar -> {
                    val state by calendar.state.collectAsStateWithLifecycle()
                    val weekStart by container.settings.weekStart.collectAsStateWithLifecycle()
                    CalendarScreen(
                        state = state,
                        weekStart = weekStart.dayOfWeek,
                        onPrevious = calendar::previousMonth,
                        onNext = calendar::nextMonth,
                        onSelect = { day ->
                            calendar.select(day)
                            tab = Tab.Today
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsRoute(
    container: AppContainer,
    onClose: () -> Unit,
    onSignIn: () -> Unit,
    onCategories: () -> Unit,
) {
    val vm = viewModel { container.createSettingsViewModel() }
    val account by vm.account.collectAsStateWithLifecycle()
    val password by vm.password.collectAsStateWithLifecycle()
    val settings = container.settings
    val language by settings.language.collectAsStateWithLifecycle()
    val theme by settings.theme.collectAsStateWithLifecycle()
    val weekStart by settings.weekStart.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    BackHandler(onBack = onClose)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        SettingsScreen(
            account = account,
            password = password,
            onSignIn = onSignIn,
            onSignOut = vm::signOut,
            onSyncNow = vm::syncNow,
            onCurrentPasswordChange = vm::onCurrentPasswordChange,
            onNewPasswordChange = vm::onNewPasswordChange,
            onRepeatPasswordChange = vm::onRepeatPasswordChange,
            onChangePassword = vm::changePassword,
            language = language,
            theme = theme,
            weekStart = weekStart,
            onLanguage = {
                if (it != language) {
                    settings.setLanguage(it)
                    activity?.recreate() // strings and dates are resolved per activity context
                }
            },
            onTheme = settings::setTheme,
            onWeekStart = settings::setWeekStart,
            onCategories = onCategories,
            onBack = onClose,
            modifier = Modifier.safeDrawingPadding().imePadding(),
        )
    }
}

@Composable
private fun AuthRoute(container: AppContainer, closable: Boolean, onClose: () -> Unit) {
    val vm = viewModel { container.createAuthViewModel() }
    val state by vm.state.collectAsStateWithLifecycle()
    val session by container.sessionRepository.state.collectAsStateWithLifecycle()
    // Closes when the session becomes authenticated: the repository is the only source of truth.
    LaunchedEffect(session) {
        if (session is SessionState.Authenticated) onClose()
    }
    BackHandler(enabled = closable, onBack = onClose)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        AuthScreen(
            state = state,
            onEmailChange = vm::onEmailChange,
            onPasswordChange = vm::onPasswordChange,
            onConfirmPasswordChange = vm::onConfirmPasswordChange,
            onSubmit = vm::submit,
            onForgotPassword = vm::forgotPassword,
            onToggleMode = vm::toggleMode,
            onContinueWithoutAccount = {
                vm.continueAsGuest()
                onClose()
            },
            logo = painterResource(R.drawable.logo_glyph),
            logoTint = MaterialTheme.colorScheme.tertiary,
            brandName = {
                TitleText(stringResource(R.string.app_name), fontSize = 40.sp, color = MaterialTheme.colorScheme.tertiary)
            },
            formContainer = { content -> FocusCard(Modifier.fillMaxWidth(), content = content) },
            modifier = Modifier.safeDrawingPadding().imePadding(),
        )
    }
}

@Composable
private fun CategoriesRoute(container: AppContainer, onClose: () -> Unit, onCreated: ((Long) -> Unit)?) {
    val vm = viewModel { container.createCategoriesViewModel() }
    DisposableEffect(vm, onCreated) {
        vm.onCreated = onCreated
        onDispose { vm.onCreated = null }
    }
    val state by vm.state.collectAsStateWithLifecycle()
    BackHandler(onBack = onClose)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        CategoriesScreen(
            state = state,
            onSave = vm::save,
            onDelete = vm::delete,
            onAddPrefab = vm::addPrefab,
            onBack = onClose,
            modifier = Modifier.safeDrawingPadding().imePadding(),
        )
    }
}

private const val NEW_HABIT = -1L

@Composable
private fun RowScope.TabItem(target: Tab, current: Tab, icon: String, label: Int, onSelect: (Tab) -> Unit) {
    val selected = target == current
    NavigationBarItem(
        selected = selected,
        onClick = { onSelect(target) },
        // NavigationBarItem has no indicatorShape: transparent M3 pill, 8 dp highlight drawn behind the icon.
        icon = {
            Box(
                Modifier
                    .size(width = 64.dp, height = 32.dp)
                    .background(
                        if (selected) MaterialTheme.colorScheme.tertiaryContainer else Color.Transparent,
                        MaterialTheme.shapes.small,
                    ),
                contentAlignment = Alignment.Center,
            ) { FaIcon(icon, contentDescription = null, Modifier.size(22.dp)) }
        },
        label = { Text(stringResource(label), style = MaterialTheme.typography.labelMedium) },
        colors = NavigationBarItemDefaults.colors(
            selectedIconColor = MaterialTheme.colorScheme.tertiary,
            selectedTextColor = MaterialTheme.colorScheme.tertiary,
            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
            indicatorColor = Color.Transparent,
        ),
    )
}

@Composable
private fun HabitFormRoute(
    container: AppContainer,
    habitId: Long?,
    session: Int,
    onClose: () -> Unit,
    onManageCategories: () -> Unit,
    createdCategory: Long?,
    onCreatedCategoryApplied: () -> Unit,
) {
    val vm = viewModel(key = "form-${habitId ?: "new"}-$session") { container.createHabitFormViewModel(habitId) }
    LaunchedEffect(createdCategory) {
        createdCategory?.let { id ->
            vm.update { it.copy(categoryId = id) }
            onCreatedCategoryApplied()
        }
    }
    val state by vm.state.collectAsStateWithLifecycle()
    BackHandler(onBack = onClose)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        HabitFormScreen(
            state = state,
            isEdit = vm.isEdit,
            onChange = vm::update,
            onSave = { vm.save(onClose) },
            onClose = onClose,
            onManageCategories = onManageCategories,
            modifier = Modifier.safeDrawingPadding().imePadding(),
        )
    }
}

@Composable
private fun HabitDetailRoute(container: AppContainer, habitId: Long, onClose: () -> Unit, onEdit: () -> Unit) {
    val detail = viewModel(key = "habit-$habitId") { container.createHabitDetailViewModel(habitId) }
    val state by detail.state.collectAsStateWithLifecycle()
    BackHandler(onBack = onClose)
    // Deleted here or by a sync from another device.
    LaunchedEffect(state.loading, state.habit) {
        if (!state.loading && state.habit == null) onClose()
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        HabitDetailScreen(
            state = state,
            onBack = onClose,
            onToggleToday = detail::toggleToday,
            onDelete = { detail.delete(onClose) },
            onEdit = onEdit,
            modifier = Modifier.safeDrawingPadding(),
        )
    }
}

@Composable
private fun SyncButton(status: SyncStatus, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = status != SyncStatus.Syncing) {
        if (status == SyncStatus.Syncing) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            FaIcon(Fa.Sync, contentDescription = stringResource(R.string.sync_now))
        }
    }
}

/** Only when something is wrong. Offline is not an error: changes stay on the phone. */
@Composable
private fun SyncBanner(status: SyncStatus) {
    if (status !is SyncStatus.Failed) return
    val text = if (status.offline) stringResource(R.string.sync_offline) else stringResource(R.string.sync_failed, status.message)
    Surface(
        color = if (status.offline) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.secondaryContainer,
        contentColor = if (status.offline) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(text, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.bodySmall)
    }
}
