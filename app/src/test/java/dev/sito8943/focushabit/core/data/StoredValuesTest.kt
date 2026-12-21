package dev.sito8943.focushabit.core.data

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StoredValuesTest {

    @Test
    fun `a good date parses`() {
        assertEquals(LocalDate.of(2026, 11, 1), parseStoredDate("2026-11-01", "habits", "start_date", 1))
    }

    @Test
    fun `a bad date is null, not a fallback`() {
        assertNull(parseStoredDate("not-a-date", "habits", "start_date", 1))
        assertNull(parseStoredDate("2026-13-45", "habit_logs", "log_date", 2))
        assertNull(parseStoredDate("", "habits", "start_date", 3))
    }

    @Test
    fun `a bad time is null`() {
        assertEquals(LocalTime.of(8, 30), parseStoredTime("08:30", "habits", "time", 1))
        assertNull(parseStoredTime("25:99", "habits", "time", 1))
    }

    @Test
    fun `a habit with an unreadable start date falls back to the created day, then to MIN`() {
        val base = HabitEntity(name = "Read", color = "#e74c3c", createdAt = "2026-11-02T08:00:00Z")
        assertEquals(LocalDate.of(2026, 11, 2), base.copy(startDate = "garbage").toModel().startDate)
        assertEquals(LocalDate.MIN, base.copy(startDate = "garbage", createdAt = "garbage").toModel().startDate)
        val bad = base.copy(startDate = "2026-11-01", endDate = "x", time = "y").toModel()
        assertNull(bad.endDate)
        assertNull(bad.time)
    }
}
