package dev.sito8943.focushabit.feature.form

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.sito8943.focushabit.core.data.HabitRepository
import dev.sito8943.focushabit.core.model.Category
import dev.sito8943.focushabit.core.model.Frequency
import dev.sito8943.focushabit.core.model.Habit
import dev.sito8943.focushabit.core.model.HabitColors
import dev.sito8943.focushabit.core.model.HabitKind
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class FrequencyType { Daily, Weekdays, MinOfDays, EveryNDays, PerWeek, PerMonth }

/** Picks days of the week. */
val FrequencyType.usesWeekdays: Boolean get() = this == FrequencyType.Weekdays || this == FrequencyType.MinOfDays

data class HabitFormState(
    val loading: Boolean = false,
    val name: String = "",
    val icon: String? = null,
    val color: String = HabitColors.default,
    val kind: HabitKind = HabitKind.Build,
    val frequencyType: FrequencyType = FrequencyType.Daily,
    /** Monday–Friday until she picks other days. */
    val weekdays: Set<DayOfWeek> = DayOfWeek.entries.take(5).toSet(),
    val everyDays: Int = 2,
    val perWeek: Int = 3,
    val perMonth: Int = 10,
    /** "At least this many" of [weekdays] each week. */
    val minTimes: Int = 2,
    val goalEnabled: Boolean = false,
    val goal: Int = 30,
    /** First day it counts: today for a new habit. Lower bound of [endDate]. */
    val startDate: LocalDate = LocalDate.now(),
    /** Null: never ends. */
    val endDate: LocalDate? = null,
    /** Null: no time of day. */
    val time: LocalTime? = null,
    /** Null: no category. */
    val categoryId: Long? = null,
    /** The user's categories, offered as chips. */
    val categories: List<Category> = emptyList(),
    val saving: Boolean = false,
    /** The last save failed: the input is kept and the form offers Retry. */
    val saveFailed: Boolean = false,
) {
    val canSave: Boolean
        get() = !loading && !saving && name.isNotBlank() &&
            (!frequencyType.usesWeekdays || weekdays.isNotEmpty() || kind == HabitKind.Quit) &&
            (endDate == null || endDate >= startDate)

    fun frequency(): Frequency = when (frequencyType) {
        FrequencyType.Daily -> Frequency.Daily
        FrequencyType.Weekdays -> Frequency.Weekdays(weekdays)
        FrequencyType.MinOfDays -> Frequency.MinOfDays(weekdays, minTimes.coerceIn(1, weekdays.size.coerceAtLeast(1)))
        FrequencyType.EveryNDays -> Frequency.EveryNDays(everyDays)
        FrequencyType.PerWeek -> Frequency.TimesPerWeek(perWeek)
        FrequencyType.PerMonth -> Frequency.TimesPerMonth(perMonth)
    }
}

class HabitFormViewModel(
    private val habitId: Long?,
    private val repository: HabitRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(HabitFormState(loading = habitId != null))
    val state: StateFlow<HabitFormState> = _state.asStateFlow()

    val isEdit: Boolean = habitId != null

    init {
        if (habitId != null) {
            viewModelScope.launch {
                val habit = repository.getHabit(habitId)
                _state.update { (habit?.toForm() ?: HabitFormState()).copy(categories = it.categories) }
            }
        }
        viewModelScope.launch {
            repository.observeCategories().collect { categories ->
                _state.update { form ->
                    // A category deleted meanwhile is no longer selectable. One just created
                    // (selected before this list caught up) is kept: it was never in the old list.
                    val deleted = { id: Long -> form.categories.any { it.id == id } && categories.none { it.id == id } }
                    form.copy(categories = categories, categoryId = form.categoryId?.takeUnless(deleted))
                }
            }
        }
    }

    fun update(change: (HabitFormState) -> HabitFormState) = _state.update { change(it).copy(saveFailed = false) }

    fun save(onSaved: () -> Unit) {
        val form = _state.value
        if (!form.canSave) return
        _state.update { it.copy(saving = true, saveFailed = false) }
        viewModelScope.launch {
            try {
                repository.saveHabit(
                    id = habitId,
                    draft = Habit(
                        id = habitId ?: 0,
                        name = form.name.trim(),
                        color = form.color,
                        icon = form.icon,
                        kind = form.kind,
                        frequency = form.frequency(),
                        goal = form.goal.takeIf { form.goalEnabled },
                        endDate = form.endDate,
                        time = form.time,
                        categoryId = form.categoryId,
                    ),
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _state.update { it.copy(saving = false, saveFailed = true) }
                return@launch
            }
            onSaved()
        }
    }
}

private fun Habit.toForm(): HabitFormState {
    val base = HabitFormState(
        name = name,
        icon = icon,
        color = color,
        kind = kind,
        goalEnabled = goal != null,
        goal = goal ?: 30,
        startDate = startDate.takeIf { it != LocalDate.MIN } ?: LocalDate.now(),
        endDate = endDate,
        time = time,
        categoryId = categoryId,
    )
    return when (val f = frequency) {
        Frequency.Daily -> base
        is Frequency.Weekdays -> base.copy(frequencyType = FrequencyType.Weekdays, weekdays = f.days)
        is Frequency.MinOfDays ->
            base.copy(frequencyType = FrequencyType.MinOfDays, weekdays = f.days, minTimes = f.times)
        is Frequency.EveryNDays -> base.copy(frequencyType = FrequencyType.EveryNDays, everyDays = f.days)
        is Frequency.TimesPerWeek -> base.copy(frequencyType = FrequencyType.PerWeek, perWeek = f.times)
        is Frequency.TimesPerMonth -> base.copy(frequencyType = FrequencyType.PerMonth, perMonth = f.times)
    }
}
