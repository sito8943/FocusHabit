package dev.sito8943.focushabit.feature.form

import dev.sito8943.focushabit.core.data.HabitRepository
import dev.sito8943.focushabit.core.sync.inMemoryDatabase
import dev.sito8943.kit.sync.VersionClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import android.os.Looper

@RunWith(RobolectricTestRunner::class)
class HabitFormViewModelTest {

    private fun settle(vm: HabitFormViewModel) {
        val end = System.currentTimeMillis() + 5_000
        while (vm.state.value.saving && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `a failed save resets saving, keeps the input and flags the failure`() {
        val database = inMemoryDatabase()
        val vm = HabitFormViewModel(null, HabitRepository(database, VersionClock()))
        vm.update { it.copy(name = "Run") }
        database.openHelper.writableDatabase.execSQL("DROP TABLE habits") // the write now throws
        var saved = false

        vm.save { saved = true }
        settle(vm)

        val state = vm.state.value
        assertFalse(saved)
        assertFalse(state.saving)
        assertTrue(state.saveFailed)
        assertEquals("Run", state.name)
        assertTrue(state.canSave) // one tap retries
    }

    @Test
    fun `editing after a failure clears the banner`() {
        val database = inMemoryDatabase()
        val vm = HabitFormViewModel(null, HabitRepository(database, VersionClock()))
        vm.update { it.copy(name = "Run") }
        database.openHelper.writableDatabase.execSQL("DROP TABLE habits")
        vm.save {}
        settle(vm)

        vm.update { it.copy(name = "Run daily") }

        assertFalse(vm.state.value.saveFailed)
    }
}
