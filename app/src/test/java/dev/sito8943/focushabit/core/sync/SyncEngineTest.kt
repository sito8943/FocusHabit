package dev.sito8943.focushabit.core.sync

import dev.sito8943.focushabit.core.data.FocusHabitDatabase
import dev.sito8943.focushabit.core.data.HabitRepository
import dev.sito8943.focushabit.core.model.Category
import dev.sito8943.focushabit.core.model.Habit
import dev.sito8943.kit.sync.VersionClock
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Push and pull against a real Room database and a fake server. What is
 * checked is order and id pairing: a child sent before its parent points to
 * an id the server does not know, and a wrong `remote_id` makes the next
 * PATCH overwrite another row.
 */
@RunWith(RobolectricTestRunner::class)
class SyncEngineTest {

    private lateinit var database: FocusHabitDatabase
    private lateinit var repository: HabitRepository
    private lateinit var server: FakeHabitsServer
    private lateinit var state: InMemorySyncStateStore
    private lateinit var push: SyncPush
    private lateinit var pull: SyncPull
    private lateinit var engine: SyncEngine

    private val day = LocalDate.parse("2026-11-27")

    @Before
    fun setUp() {
        database = inMemoryDatabase()
        repository = HabitRepository(database, VersionClock())
        server = FakeHabitsServer()
        state = InMemorySyncStateStore()
        push = SyncPush(database, server)
        pull = SyncPull(database, server, state, pageSize = 2)
        engine = SyncEngine(push, pull, state)
    }

    @After
    fun tearDown() = database.close()

    private suspend fun newHabit(name: String, categoryId: Long? = null): Long {
        repository.saveHabit(null, Habit(id = 0, name = name, color = "#3B82F6", categoryId = categoryId))
        return database.habits().getAll().first { it.name == name }.id
    }

    @Test
    fun `creates go up parents first and keep the server ids in request order`() = runBlocking {
        val health = repository.saveCategory(Category(0, "Health", "#22C55E"))
        val run = newHabit("Run", categoryId = health)
        val read = newHabit("Read")
        repository.toggleLog(run, day)

        val result = engine.sync(USER)

        assertEquals(
            listOf("createCategories", "createHabits", "createLogs"),
            server.calls.filter { it.startsWith("create") },
        )
        val categoryRemote = database.categories().get(health)!!.remoteId!!
        val runRemote = database.habits().get(run)!!.remoteId!!
        assertEquals(categoryRemote, server.habits.getValue(runRemote).categoryId)
        assertNull(server.habits.getValue(database.habits().get(read)!!.remoteId!!).categoryId)
        val log = database.logs().getAll().single()
        assertEquals(runRemote, server.logs.getValue(log.remoteId!!).habitId)
        assertEquals(PushResult(created = 4), result.pushed) // 1 category, 2 habits, 1 log
        assertEquals(0, database.sync().pendingCount())
    }

    @Test
    fun `a log waits for its habit's server id`() = runBlocking {
        val habit = newHabit("Run")
        repository.toggleLog(habit, day)

        val waiting = push.pushLogs()

        assertEquals(1, waiting.waiting)
        assertTrue(server.calls.none { it == "createLogs" })
        push.push()
        assertNotNull(database.logs().getAll().single().remoteId)
        assertEquals(0, database.sync().pendingCount())
    }

    @Test
    fun `a habit waits while its category has no server id`() = runBlocking {
        val category = repository.saveCategory(Category(0, "Health", "#22C55E"))
        newHabit("Run", categoryId = category)

        val result = push.pushHabits()

        assertEquals(1, result.waiting)
        assertTrue(server.habits.isEmpty())
    }

    @Test
    fun `pull pages from the stored cursor and sends it back as the server wrote it`() = runBlocking {
        val first = server.seedHabit("Web 1")
        server.seedHabit("Web 2")
        val third = server.seedHabit("Web 3")

        pull.pull(USER)

        assertEquals(3, database.habits().getAll().size)
        assertEquals(third.updatedAt, state.cursor(USER, SyncResource.HABITS))
        assertEquals(SyncResource.HABITS to null, server.sinceSeen.first { it.first == SyncResource.HABITS })

        server.habits[first.id] = first.copy(name = "Web 1 renamed", updatedAt = server.tick())
        server.sinceSeen.clear()
        pull.pull(USER)

        assertEquals(third.updatedAt, server.sinceSeen.first { it.first == SyncResource.HABITS }.second)
        assertEquals("Web 1 renamed", database.habits().getByRemoteId(first.id)!!.name)
        assertEquals(3, database.habits().getAll().size)
    }

    @Test
    fun `a row with local changes is not overwritten by the pull, the stale push then loses to the server`() = runBlocking {
        val id = newHabit("Run")
        engine.sync(USER)
        engine.sync(USER) // the second pull stores the server's updatedAt (a create answers ids only)
        val remoteId = database.habits().get(id)!!.remoteId!!
        // Edited on the web and here before syncing.
        server.habits[remoteId] = server.habits.getValue(remoteId).copy(name = "Web name", updatedAt = server.tick())
        repository.saveHabit(id, repository.getHabit(id)!!.copy(name = "Phone name"))

        val pulled = pull.pull(USER)
        assertEquals(1, pulled.skippedPending)
        assertEquals("Phone name", database.habits().get(id)!!.name)

        engine.sync(USER)

        assertEquals("Web name", database.habits().get(id)!!.name)
        assertEquals("Web name", server.habits.getValue(remoteId).name)
        assertEquals(0, database.sync().pendingCount())
    }

    @Test
    fun `unmark then mark the same day restores the same row`() = runBlocking {
        val habit = newHabit("Run")
        repository.toggleLog(habit, day)
        engine.sync(USER)
        val remoteId = database.logs().getAll().single().remoteId!!

        repository.toggleLog(habit, day) // unmark
        engine.sync(USER)
        assertNotNull(server.logs.getValue(remoteId).deletedAt)

        repository.toggleLog(habit, day) // mark again
        engine.sync(USER)

        assertTrue("restorelogs" in server.calls)
        assertNull(server.logs.getValue(remoteId).deletedAt)
        assertEquals(1, server.logs.size)
        val local = database.logs().getAll().single()
        assertEquals(remoteId, local.remoteId)
        assertNull(local.deletedAt)
        assertEquals(0, database.sync().pendingCount())
    }

    @Test
    fun `re-marking a day whose create was never confirmed uses a new client id`() = runBlocking {
        val habit = newHabit("Run")
        push.pushHabits()
        repository.toggleLog(habit, day)
        val first = database.logs().getAll().single().clientId
        repository.toggleLog(habit, day)
        repository.toggleLog(habit, day)

        val again = database.logs().getAll().single()
        assertNotEquals(first, again.clientId)
        assertNull(again.deletedAt)
    }

    @Test
    fun `the same day marked here and on the web ends as one row`() = runBlocking {
        val habit = newHabit("Run")
        engine.sync(USER)
        val habitRemote = database.habits().get(habit)!!.remoteId!!
        val web = server.seedLog(habitRemote, day.toString())
        repository.toggleLog(habit, day)

        engine.sync(USER)

        val local = database.logs().getAll().single()
        assertEquals(web.id, local.remoteId)
        assertEquals(1, server.logs.size)
        assertEquals(0, database.sync().pendingCount())
    }

    @Test
    fun `a create whose answer was lost is linked by client id, not duplicated`() = runBlocking {
        newHabit("Run")
        server.failOn = mapOf("getlogs" to IllegalStateException("cut"))
        // The create reaches the server, the pass dies before the local save... simulated
        // by creating it on the server with the local client id.
        val local = database.habits().getAll().single()
        server.createHabits(
            listOf(HabitBody(null, local.clientId, local.name, local.color, null, "build", "daily", 1, null, "2026-11-28", null, null, null)),
        )
        server.failOn = emptyMap()

        engine.sync(USER)

        assertEquals(1, server.habits.size)
        assertEquals(server.habits.keys.single(), database.habits().getAll().single().remoteId)
    }

    @Test
    fun `deleting a habit deletes it on the server with its logs and nothing stays pending`() = runBlocking {
        val habit = newHabit("Run")
        repository.toggleLog(habit, day)
        engine.sync(USER)

        repository.deleteHabit(habit)
        engine.sync(USER)

        assertTrue(server.calls.contains("deletehabits"))
        assertTrue(server.calls.none { it == "deletelogs" })
        assertTrue(server.logs.values.all { it.deletedAt != null })
        assertEquals(0, database.sync().pendingCount())
    }

    @Test
    fun `a deleted category is deleted on the server and its habits lose it`() = runBlocking {
        val category = repository.saveCategory(Category(0, "Health", "#22C55E"))
        val habit = newHabit("Run", categoryId = category)
        engine.sync(USER)

        repository.deleteCategory(category)
        engine.sync(USER)

        val remote = server.habits.getValue(database.habits().get(habit)!!.remoteId!!)
        assertNull(remote.categoryId)
        assertNotNull(server.categories.values.single().deletedAt)
        assertEquals(0, database.sync().pendingCount())
    }

    @Test
    fun `pulled rows of another device translate their parents`() = runBlocking {
        val habit = server.seedHabit("Web")
        server.seedLog(habit.id, "2026-11-20")

        engine.sync(USER)

        val local = database.habits().getByRemoteId(habit.id)!!
        assertEquals(local.id, database.logs().getAll().single().habitId)
        assertEquals(0, database.sync().pendingCount())
    }

    @Test
    fun `reports receiving then sending`() = runBlocking {
        newHabit("Run")
        val phases = mutableListOf<dev.sito8943.kit.sync.SyncPhase>()

        engine.sync(USER) { phase, _, _ -> phases += phase }

        assertEquals(
            listOf(dev.sito8943.kit.sync.SyncPhase.RECEIVING, dev.sito8943.kit.sync.SyncPhase.SENDING),
            phases,
        )
    }

    private companion object {
        const val USER = 7L
    }
}
