package dev.sito8943.focushabit.core.sync

import dev.sito8943.focushabit.core.data.FocusHabitDatabase
import dev.sito8943.focushabit.core.data.HabitRepository
import dev.sito8943.focushabit.core.model.Category
import dev.sito8943.focushabit.core.model.Habit
import dev.sito8943.kit.network.ApiException
import dev.sito8943.kit.sync.VersionClock
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** `baseUpdatedAt` on PATCH and what a 409 with `conflicts` does: the server wins. */
@RunWith(RobolectricTestRunner::class)
class SyncConflictTest {

    private lateinit var database: FocusHabitDatabase
    private lateinit var repository: HabitRepository
    private lateinit var server: FakeHabitsServer
    private lateinit var state: InMemorySyncStateStore
    private lateinit var push: SyncPush
    private lateinit var engine: SyncEngine

    @Before
    fun setUp() {
        database = inMemoryDatabase()
        repository = HabitRepository(database, VersionClock())
        server = FakeHabitsServer()
        state = InMemorySyncStateStore()
        push = SyncPush(database, server)
        engine = SyncEngine(push, SyncPull(database, server, state, pageSize = 2), state)
    }

    @After
    fun tearDown() = database.close()

    private suspend fun newHabit(name: String): Long {
        repository.saveHabit(null, Habit(id = 0, name = name, color = "#3B82F6"))
        return database.habits().getAll().first { it.name == name }.id
    }

    private suspend fun rename(id: Long, name: String) =
        repository.saveHabit(id, repository.getHabit(id)!!.copy(name = name))

    @Test
    fun `an update sends the updatedAt the server last returned`() = runBlocking {
        val id = newHabit("Run")
        engine.sync(USER)
        val remoteId = database.habits().get(id)!!.remoteId!!
        val created = server.habits.getValue(remoteId).updatedAt

        // The pull after the create stores the server's value; local edits do not touch it.
        engine.sync(USER)
        rename(id, "Run more")
        engine.sync(USER)

        assertEquals(created, server.patchedHabits.single().baseUpdatedAt)
        val row = database.habits().get(id)!!
        assertEquals(server.habits.getValue(remoteId).updatedAt, row.serverUpdatedAt)
        assertEquals(server.habits.getValue(remoteId).updatedAt, row.updatedAt)

        // The next edit is based on the PATCH answer.
        rename(id, "Run even more")
        engine.sync(USER)
        assertEquals(row.serverUpdatedAt, server.patchedHabits.last().baseUpdatedAt)
        assertEquals("Run even more", server.habits.getValue(remoteId).name)
    }

    @Test
    fun `a categories update sends the base too`() = runBlocking {
        val id = repository.saveCategory(Category(0, "Health", "#22C55E"))
        engine.sync(USER)
        engine.sync(USER)
        val remoteId = database.categories().get(id)!!.remoteId!!
        repository.saveCategory(Category(id, "Health+", "#22C55E"))

        engine.sync(USER)

        assertNotNull(server.patchedCategories.single().baseUpdatedAt)
        assertEquals("Health+", server.categories.getValue(remoteId).name)
    }

    @Test
    fun `a conflict replaces the local row with the server copy and leaves it clean`() = runBlocking {
        val id = newHabit("Run")
        engine.sync(USER)
        engine.sync(USER)
        val remoteId = database.habits().get(id)!!.remoteId!!
        server.editHabit(remoteId, "Web name")
        rename(id, "Phone name")

        engine.sync(USER)

        val row = database.habits().get(id)!!
        assertEquals("Web name", row.name)
        assertFalse(row.dirty)
        assertNull(row.deletedAt)
        assertEquals(server.habits.getValue(remoteId).updatedAt, row.serverUpdatedAt)
        assertEquals("Web name", server.habits.getValue(remoteId).name)
        assertEquals(0, database.sync().pendingCount())
    }

    @Test
    fun `a conflict with a row deleted on the server deletes it here`() = runBlocking {
        val id = newHabit("Run")
        engine.sync(USER)
        engine.sync(USER)
        val remoteId = database.habits().get(id)!!.remoteId!!
        server.deleteHabitElsewhere(remoteId)
        rename(id, "Phone name")

        engine.sync(USER)

        val row = database.habits().get(id)!!
        assertNotNull(row.deletedAt)
        assertTrue(row.remoteDeleted)
        assertFalse(row.dirty)
        assertEquals(0, database.sync().pendingCount())
        assertEquals(0, server.calls.count { it == "deletehabits" })
    }

    @Test
    fun `rows that did not conflict are pushed after the conflicting ones are replaced`() = runBlocking {
        val stale = newHabit("A")
        val fresh = newHabit("B")
        engine.sync(USER)
        engine.sync(USER)
        val staleRemote = database.habits().get(stale)!!.remoteId!!
        val freshRemote = database.habits().get(fresh)!!.remoteId!!
        server.editHabit(staleRemote, "A web")
        rename(stale, "A phone")
        rename(fresh, "B phone")
        server.calls.clear()

        // Push alone: no pull in between, so the first batch has both.
        push.pushHabits()

        assertEquals(2, server.calls.count { it == "updateHabits" })
        assertEquals("A web", database.habits().get(stale)!!.name)
        assertEquals("B phone", server.habits.getValue(freshRemote).name)
        assertEquals("A web", server.habits.getValue(staleRemote).name)
        assertFalse(database.habits().get(fresh)!!.dirty)
        assertEquals(0, database.sync().pendingCount())
    }

    @Test
    fun `a 409 without conflicts is still an error`() = runBlocking {
        val id = newHabit("Run")
        engine.sync(USER)
        engine.sync(USER)
        rename(id, "Run 2")
        server.failOn = mapOf("updateHabits" to ApiException(409, """{"message":"Conflict"}"""))

        val error = assertThrows(ApiException::class.java) { runBlocking { push.pushHabits() } }

        assertEquals(409, error.status)
        assertTrue(database.habits().get(id)!!.dirty)
    }

    @Test
    fun `only a 409 with conflicts is parsed as a conflict`() {
        val body = """{"message":"Conflict","conflicts":[{"id":5,"name":"Web","updatedAt":"2026-11-28T10:15:30.123456Z","deletedAt":null,"extra":1}]}"""
        val rows = ApiException(409, body).conflictsOrNull(RemoteHabit.serializer())!!
        assertEquals(5L, rows.single().id)
        assertEquals("2026-11-28T10:15:30.123456Z", rows.single().updatedAt)

        assertNull(ApiException(409, """{"message":"Conflict"}""").conflictsOrNull(RemoteHabit.serializer()))
        assertNull(ApiException(409, "Conflict").conflictsOrNull(RemoteHabit.serializer()))
        assertNull(ApiException(409, null).conflictsOrNull(RemoteHabit.serializer()))
        assertNull(ApiException(400, body).conflictsOrNull(RemoteHabit.serializer()))
    }

    private companion object {
        const val USER = 7L
    }
}
