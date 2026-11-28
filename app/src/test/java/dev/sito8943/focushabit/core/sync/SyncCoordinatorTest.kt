package dev.sito8943.focushabit.core.sync

import dev.sito8943.focushabit.core.auth.AuthSession
import dev.sito8943.focushabit.core.auth.SessionState
import dev.sito8943.focushabit.core.data.FocusHabitDatabase
import dev.sito8943.focushabit.core.data.HabitRepository
import dev.sito8943.focushabit.core.data.VersionClock
import dev.sito8943.focushabit.core.model.Habit
import dev.sito8943.focushabit.core.network.NetworkException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** That it syncs on its own: on sign-in and after local changes. */
@RunWith(RobolectricTestRunner::class)
class SyncCoordinatorTest {

    private lateinit var database: FocusHabitDatabase
    private lateinit var repository: HabitRepository
    private lateinit var server: FakeHabitsServer
    private lateinit var scope: CoroutineScope
    private val session = MutableStateFlow<SessionState>(SessionState.Guest)

    @Before
    fun setUp() {
        database = inMemoryDatabase()
        repository = HabitRepository(database, VersionClock())
        server = FakeHabitsServer()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }

    @After
    fun tearDown() {
        scope.cancel()
        database.close()
    }

    private fun coordinator(): SyncCoordinator {
        val state = InMemorySyncStateStore()
        return SyncCoordinator(
            engine = SyncEngine(SyncPush(database, server), SyncPull(database, server, state), state),
            pendingStats = database.sync().observePendingStats(),
            sessionState = session,
            scope = scope,
            accountGuard = AccountGuard(database, state),
            debounceMillis = 50,
        ).also { it.start() }
    }

    private suspend fun waitUntil(condition: suspend () -> Boolean) = withTimeout(5_000) {
        while (!condition()) delay(20)
    }

    private fun signIn() {
        session.value = SessionState.Authenticated(AuthSession(1, "ana", "ana@example.com", "token"))
    }

    private suspend fun habit(name: String) = repository.saveHabit(null, Habit(id = 0, name = name, color = "#3B82F6"))

    @Test
    fun `nothing goes up without an account`() = runBlocking {
        val sync = coordinator()
        habit("Local")
        delay(300)

        assertTrue(server.calls.isEmpty())
        assertEquals(SyncStatus.Idle, sync.status.value)
    }

    @Test
    fun `signing in uploads the guest habits and downloads the rest`() = runBlocking {
        val web = server.seedHabit("From the web")
        val sync = coordinator()
        habit("Offline")

        signIn()

        waitUntil { sync.status.value is SyncStatus.UpToDate && database.sync().pendingCount() == 0 }
        assertTrue(server.habits.values.any { it.name == "Offline" })
        assertTrue(database.habits().getByRemoteId(web.id) != null)
    }

    @Test
    fun `local changes go up after the debounce`() = runBlocking {
        signIn()
        val sync = coordinator()
        waitUntil { sync.status.value is SyncStatus.UpToDate }

        habit("New")

        waitUntil { server.habits.values.any { it.name == "New" } }
    }

    @Test
    fun `an offline failure says so and the next trigger retries`() = runBlocking {
        server.failOn = mapOf("getcategories" to NetworkException("no network"))
        signIn()
        val sync = coordinator()
        waitUntil { sync.status.value is SyncStatus.Failed }
        assertTrue((sync.status.value as SyncStatus.Failed).offline)

        server.failOn = emptyMap()
        assertTrue(sync.syncNow().isSuccess)
        assertTrue(sync.status.value is SyncStatus.UpToDate)
    }
}
