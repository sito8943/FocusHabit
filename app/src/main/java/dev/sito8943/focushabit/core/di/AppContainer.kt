package dev.sito8943.focushabit.core.di

import android.content.Context
import dev.sito8943.focushabit.BuildConfig
import dev.sito8943.focushabit.core.auth.AndroidKeystoreSessionStore
import dev.sito8943.focushabit.core.auth.SessionRepository
import dev.sito8943.focushabit.core.auth.SessionStore
import dev.sito8943.focushabit.core.network.RestClient
import dev.sito8943.focushabit.feature.auth.AuthViewModel
import dev.sito8943.focushabit.feature.auth.data.AuthApi
import dev.sito8943.focushabit.core.data.FocusHabitDatabase
import dev.sito8943.focushabit.core.data.HabitRepository
import dev.sito8943.focushabit.core.data.VersionClock
import dev.sito8943.focushabit.core.settings.SyncPreferences
import dev.sito8943.focushabit.core.sync.AccountGuard
import dev.sito8943.focushabit.core.sync.HabitsApi
import dev.sito8943.focushabit.core.sync.SyncCoordinator
import dev.sito8943.focushabit.core.sync.SyncEngine
import dev.sito8943.focushabit.core.sync.SyncPull
import dev.sito8943.focushabit.core.sync.SyncPush
import dev.sito8943.focushabit.core.settings.AppSettings
import dev.sito8943.focushabit.feature.calendar.CalendarViewModel
import dev.sito8943.focushabit.feature.categories.CategoriesViewModel
import dev.sito8943.focushabit.feature.form.HabitFormViewModel
import dev.sito8943.focushabit.feature.habit.HabitDetailViewModel
import dev.sito8943.focushabit.feature.settings.SettingsViewModel
import dev.sito8943.focushabit.feature.today.HabitListOptionsStore
import dev.sito8943.focushabit.feature.today.TodayViewModel
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json

/**
 * Day shown on Today and highlighted on Calendar, shared by both like the
 * web's global `selectedDate`. [today] is refreshed when the app resumes so
 * the app does not stay on yesterday after midnight.
 */
class DateState {
    val today = MutableStateFlow(LocalDate.now())
    val selected = MutableStateFlow(today.value)

    fun onResume() {
        val previous = today.value
        val current = LocalDate.now()
        if (current == previous) return
        today.value = current
        // Was following "today": keep following it.
        if (selected.value == previous) selected.value = current
    }
}

/** The single place where dependencies are built. No Hilt, like SitoWallet. */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val json = Json {
        // A new backend field must not break a version that does not know it.
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    private val sessionStore: SessionStore by lazy { AndroidKeystoreSessionStore(appContext, json) }

    /**
     * Two clients, one session: sito-auth and the habits API are different
     * hosts, but both read the token and refresh through `SessionRepository`.
     * The client <-> session cycle is broken with thunks, like SitoNotas.
     */
    private val authClient: RestClient by lazy {
        RestClient(baseUrl = BuildConfig.AUTH_BASE_URL, json = json, tokens = { sessionRepository })
    }

    private val habitsClient: RestClient by lazy {
        RestClient(baseUrl = BuildConfig.API_BASE_URL, json = json, tokens = { sessionRepository })
    }

    val authApi: AuthApi by lazy { AuthApi(authClient) }

    val sessionRepository: SessionRepository by lazy {
        SessionRepository(store = sessionStore, api = { authApi }, scope = applicationScope)
    }

    private val database: FocusHabitDatabase by lazy { FocusHabitDatabase.build(appContext) }

    val settings: AppSettings by lazy { AppSettings(appContext) }
    val listOptions: HabitListOptionsStore by lazy { HabitListOptionsStore(appContext) }

    private val versionClock = VersionClock()

    val repository: HabitRepository by lazy { HabitRepository(database, versionClock) }

    val syncPreferences: SyncPreferences by lazy { SyncPreferences(appContext) }

    private val habitsApi by lazy { HabitsApi(habitsClient) }

    val syncCoordinator: SyncCoordinator by lazy {
        SyncCoordinator(
            engine = SyncEngine(
                push = SyncPush(database, habitsApi),
                pull = SyncPull(database, habitsApi, syncPreferences),
                state = syncPreferences,
            ),
            pendingStats = database.sync().observePendingStats(),
            sessionState = sessionRepository.state,
            scope = applicationScope,
            accountGuard = AccountGuard(database, syncPreferences),
        )
    }

    val dates = DateState()

    fun createSettingsViewModel() = SettingsViewModel(
        session = sessionRepository,
        syncCoordinator = syncCoordinator,
        pendingStats = database.sync().observePendingStats(),
        lastSyncAt = syncPreferences.lastSyncAt,
        authApi = authApi,
    )

    fun createAuthViewModel() = AuthViewModel(authApi, sessionRepository)

    fun createTodayViewModel() = TodayViewModel(repository, dates, settings, listOptions)

    fun createCalendarViewModel() = CalendarViewModel(repository, dates)

    fun createHabitDetailViewModel(habitId: Long) =
        HabitDetailViewModel(habitId, repository, dates, settings)

    fun createHabitFormViewModel(habitId: Long?) = HabitFormViewModel(habitId, repository)

    fun createCategoriesViewModel() = CategoriesViewModel(repository)
}
