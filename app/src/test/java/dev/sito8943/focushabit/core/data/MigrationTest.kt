package dev.sito8943.focushabit.core.data

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        FocusHabitDatabase::class.java,
    )

    @Test
    fun `6 to 7 adds an empty end day and keeps the habits`() {
        helper.createDatabase(DB, 6).use { db ->
            db.execSQL(
                "INSERT INTO habits (id, client_id, name, color, created_at, updated_at, start_date) " +
                    "VALUES (1, 'c1', 'Read', '#e74c3c', '2026-11-01T08:00:00Z', '2026-11-01T08:00:00Z', '2026-11-01')",
            )
        }

        val db = helper.runMigrationsAndValidate(DB, 7, true, FocusHabitDatabase.MIGRATION_6_7)

        db.query("SELECT name, start_date, end_date FROM habits").use { c ->
            assertEquals(1, c.count)
            c.moveToFirst()
            assertEquals("Read", c.getString(0))
            assertEquals("2026-11-01", c.getString(1))
            assertTrue(c.isNull(2))
        }
    }

    @Test
    fun `5 to 6 keeps the guest data as pending creates without the recovery code`() {
        helper.createDatabase(DB, 5).use { db ->
            db.execSQL(
                "INSERT INTO categories (id, code, name, color, icon, created_at, prefab_key) " +
                    "VALUES (3, 'AB12', 'Health', '#22C55E', 'heart', '2026-10-01T08:00:00Z', 'health')",
            )
            habit(db, id = 1, remoteId = null, deletedAt = null, categoryId = 3)
            habit(db, id = 2, remoteId = null, deletedAt = null, categoryId = null)
            // Waited for a Supabase delete: hidden, gone.
            habit(db, id = 4, remoteId = 77, deletedAt = "'2026-11-01T00:00:00Z'", categoryId = null)
            log(db, id = 10, habitId = 1, day = "2026-11-20", deletedAt = null)
            log(db, id = 11, habitId = 1, day = "2026-11-21", deletedAt = null)
            log(db, id = 12, habitId = 1, day = "2026-11-21", deletedAt = null) // live duplicate
            log(db, id = 13, habitId = 2, day = "2026-11-21", deletedAt = "'2026-11-22T00:00:00Z'")
            log(db, id = 14, habitId = 4, day = "2026-11-21", deletedAt = null) // of a deleted habit
        }

        val db = helper.runMigrationsAndValidate(DB, 6, true, FocusHabitDatabase.MIGRATION_5_6)

        db.query("SELECT id, remote_id, client_id, created_at, updated_at, dirty, category_id, kind FROM habits ORDER BY id").use { c ->
            assertEquals(2, c.count)
            c.moveToFirst()
            assertEquals(1, c.getLong(0))
            assertTrue(c.isNull(1))
            assertTrue(UUID_V4.matches(c.getString(2)))
            assertEquals("2026-10-01T09:00:00Z", c.getString(3))
            assertEquals(c.getString(3), c.getString(4))
            assertEquals(1, c.getInt(5))
            assertEquals(3, c.getLong(6))
            assertEquals("quit", c.getString(7))
        }
        db.query("SELECT habit_id, log_date, client_id, dirty, deleted_at FROM habit_logs ORDER BY id").use { c ->
            val rows = buildList {
                while (c.moveToNext()) {
                    assertTrue(UUID_V4.matches(c.getString(2)))
                    assertEquals(1, c.getInt(3))
                    assertTrue(c.isNull(4))
                    add(c.getLong(0) to c.getString(1))
                }
            }
            assertEquals(listOf(1L to "2026-11-20", 1L to "2026-11-21"), rows)
        }
        db.query("SELECT name, prefab_key, client_id, updated_at, dirty FROM categories").use { c ->
            assertEquals(1, c.count)
            c.moveToFirst()
            assertEquals("Health", c.getString(0))
            assertEquals("health", c.getString(1))
            assertTrue(UUID_V4.matches(c.getString(2)))
            assertEquals("2026-10-01T08:00:00Z", c.getString(3))
            assertEquals(1, c.getInt(4))
        }
        val clientIds = buildList {
            listOf("habits", "habit_logs", "categories").forEach { table ->
                db.query("SELECT client_id FROM $table").use { c -> while (c.moveToNext()) add(c.getString(0)) }
            }
        }
        assertEquals(clientIds.size, clientIds.toSet().size)
        db.query("PRAGMA table_info(habits)").use { c ->
            val columns = buildList { while (c.moveToNext()) add(c.getString(c.getColumnIndexOrThrow("name"))) }
            assertFalse("code" in columns)
        }
        db.query("PRAGMA foreign_key_check").use { assertEquals(0, it.count) }
        db.close()
    }

    private fun habit(db: SupportSQLiteDatabase, id: Long, remoteId: Long?, deletedAt: String?, categoryId: Long?) {
        db.execSQL(
            "INSERT INTO habits (id, remote_id, code, name, color, created_at, deleted_at, icon, kind, frequency, " +
                "frequency_value, goal, start_date, time, category_id) VALUES ($id, $remoteId, 'AB12', 'Habit $id', " +
                "'#3B82F6', '2026-10-01T09:00:00Z', $deletedAt, 'leaf', 'quit', 'daily', 1, NULL, '2026-10-01', NULL, $categoryId)",
        )
    }

    private fun log(db: SupportSQLiteDatabase, id: Long, habitId: Long, day: String, deletedAt: String?) {
        db.execSQL(
            "INSERT INTO habit_logs (id, remote_id, habit_id, log_date, deleted_at) VALUES ($id, NULL, $habitId, '$day', $deletedAt)",
        )
    }

    private companion object {
        const val DB = "migration-test"
        val UUID_V4 = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$")
    }
}
