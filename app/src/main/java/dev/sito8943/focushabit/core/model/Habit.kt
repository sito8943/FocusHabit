package dev.sito8943.focushabit.core.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/** Build = something to do. Quit = something to stop doing; its logs are relapses. */
enum class HabitKind(val storage: String) {
    Build("build"),
    Quit("quit");

    companion object {
        fun from(value: String): HabitKind = entries.firstOrNull { it.storage == value } ?: Build
    }
}

sealed interface Frequency {
    data object Daily : Frequency

    /** Only on these days of the week. */
    data class Weekdays(val days: Set<DayOfWeek>) : Frequency

    /** Due again [days] days after the last time it was done. */
    data class EveryNDays(val days: Int) : Frequency

    /** Any [times] days of each week (first day from Settings). */
    data class TimesPerWeek(val times: Int) : Frequency

    /** Any [times] days of each calendar month. */
    data class TimesPerMonth(val times: Int) : Frequency

    /** At least [times] of these [days] each week (first day from Settings). */
    data class MinOfDays(val days: Set<DayOfWeek>, val times: Int) : Frequency

    /**
     * Stored as two columns: a type and a number. Weekdays: a bitmask, Monday = bit 0.
     * At least N of some days: that bitmask plus N × 128 (bits 7 and up).
     */
    val storage: Pair<String, Int>
        get() = when (this) {
            Daily -> "daily" to 1
            is Weekdays -> "weekdays" to mask(days)
            is EveryNDays -> "interval" to days
            is TimesPerWeek -> "week" to times
            is TimesPerMonth -> "month" to times
            is MinOfDays -> "weekdays_min" to (mask(days) or (times shl DAYS_BITS))
        }

    companion object {
        fun from(type: String, value: Int): Frequency = when (type) {
            "weekdays" -> Weekdays(days(value)).takeIf { it.days.isNotEmpty() } ?: Daily
            "weekdays_min" -> days(value).takeIf { it.isNotEmpty() }
                ?.let { MinOfDays(it, (value shr DAYS_BITS).coerceIn(1, it.size)) } ?: Daily
            "interval" -> EveryNDays(value.coerceAtLeast(1))
            "week" -> TimesPerWeek(value.coerceIn(1, 7))
            "month" -> TimesPerMonth(value.coerceIn(1, 31))
            else -> Daily
        }

        private const val DAYS_BITS = 7

        private fun mask(days: Set<DayOfWeek>): Int = days.fold(0) { mask, day -> mask or (1 shl (day.value - 1)) }

        private fun days(value: Int): Set<DayOfWeek> =
            DayOfWeek.entries.filter { value and (1 shl (it.value - 1)) != 0 }.toSet()
    }
}

data class Habit(
    val id: Long,
    val name: String,
    /** `#rrggbb`, one of [HabitColors.palette] when created here. */
    val color: String,
    /** Font Awesome 7 Free solid icon name, or null to show the initial. */
    val icon: String? = null,
    val kind: HabitKind = HabitKind.Build,
    /** Quit habits are always daily. */
    val frequency: Frequency = Frequency.Daily,
    /** Build: done this many times in total. Quit: this many days in a row without it. */
    val goal: Int? = null,
    val startDate: LocalDate = LocalDate.MIN,
    /** Optional last day it counts (inclusive). Null: no end. */
    val endDate: LocalDate? = null,
    /** Optional time of day to do it. Only orders and labels the list (no reminder). */
    val time: LocalTime? = null,
    /** Optional [Category] id. Null: none. */
    val categoryId: Long? = null,
)

data class HabitLog(
    val habitId: Long,
    val date: LocalDate,
)

/** The six swatches of the web form, in the same order. The first is the default. */
object HabitColors {
    val palette = listOf("#e74c3c", "#3498db", "#2ecc71", "#f39c12", "#9b59b6", "#1abc9c")
    val default = palette.first()
}
