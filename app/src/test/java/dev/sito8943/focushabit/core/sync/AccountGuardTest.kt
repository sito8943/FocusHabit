package dev.sito8943.focushabit.core.sync

import dev.sito8943.focushabit.core.data.FocusHabitDatabase
import dev.sito8943.focushabit.core.data.HabitRepository
import dev.sito8943.focushabit.core.model.Habit
import dev.sito8943.kit.sync.AccountGuard
import dev.sito8943.kit.sync.VersionClock
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AccountGuardTest {

    private lateinit var database: FocusHabitDatabase
    private lateinit var repository: HabitRepository
    private lateinit var server: FakeHabitsServer
    private lateinit var state: InMemorySyncStateStore
    private lateinit var guard: AccountGuard
    private lateinit var engine: SyncEngine

    @Before
    fun setUp() {
        database = inMemoryDatabase()
        repository = HabitRepository(database, VersionClock())
        server = FakeHabitsServer()
        state = InMemorySyncStateStore()
        guard = habitsAccountGuard(database, state)
        engine = SyncEngine(SyncPush(database, server), SyncPull(database, server, state), state)
    }

    @After
    fun tearDown() = database.close()

    private suspend fun habit(name: String) = repository.saveHabit(null, Habit(id = 0, name = name, color = "#3B82F6"))

    @Test
    fun `guest data goes to the first account`() = runBlocking {
        habit("Guest")
        assertEquals(0, guard.check(1))
        assertEquals(1L, state.dataOwner())
        assertEquals(1, database.habits().getAll().size)
    }

    @Test
    fun `another account without pending changes starts clean`() = runBlocking {
        guard.check(1)
        habit("Mine")
        engine.sync(1)

        assertEquals(0, guard.check(2))

        assertTrue(database.habits().getAll().isEmpty())
        assertEquals(2L, state.dataOwner())
        assertEquals(null, state.cursor(1, SyncResource.HABITS))
    }

    @Test
    fun `pending changes of the previous account wait and can be uploaded to the new one`() = runBlocking {
        guard.check(1)
        habit("Synced")
        engine.sync(1)
        habit("Unsynced")

        assertEquals(1, guard.check(2))
        guard.resolve(2, upload = true)

        val left = database.habits().getAll()
        assertEquals(listOf("Unsynced"), left.map { it.name })
        assertTrue(left.all { it.remoteId == null })
        assertEquals(2L, state.dataOwner())
    }

    @Test
    fun `discarding removes everything`() = runBlocking {
        guard.check(1)
        habit("Unsynced")
        guard.resolve(2, upload = false)
        assertTrue(database.habits().getAll().isEmpty())
    }
}
