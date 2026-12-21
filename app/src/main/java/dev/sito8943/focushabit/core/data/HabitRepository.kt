package dev.sito8943.focushabit.core.data

import androidx.room.withTransaction
import dev.sito8943.focushabit.core.model.Category
import dev.sito8943.focushabit.core.model.keepPrefabKey
import dev.sito8943.focushabit.core.model.Frequency
import dev.sito8943.focushabit.core.model.Habit
import dev.sito8943.focushabit.core.model.HabitKind
import dev.sito8943.focushabit.core.model.HabitLog
import dev.sito8943.kit.sync.VersionClock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * The only door to Room for the UI. Every write is local and instant; the
 * sync coordinator notices the pending rows and pushes them on its own.
 *
 * Every write bumps `local_version` (and `dirty` for edits). Deletes are
 * soft: the row stays until the server knows, and a create still in flight
 * can find it when its id comes back.
 */
class HabitRepository(
    private val database: FocusHabitDatabase,
    private val versions: VersionClock = VersionClock(),
    private val now: () -> Instant = Instant::now,
) {

    private val habits = database.habits()
    private val logs = database.logs()
    private val categories = database.categories()

    fun observeHabits(): Flow<List<Habit>> =
        habits.observeActive().map { rows -> rows.map { it.toModel() } }

    fun observeCategories(): Flow<List<Category>> =
        categories.observe().map { rows -> rows.map { Category(it.id, it.name, it.color, it.icon, it.prefabKey) } }

    /** New category when [Category.id] is 0, otherwise an edit. Returns its id. */
    suspend fun saveCategory(category: Category): Long {
        val at = now().toString()
        if (category.id == 0L) {
            return categories.insert(
                CategoryEntity(
                    name = category.name,
                    color = category.color,
                    icon = category.icon,
                    prefabKey = keepPrefabKey(category.prefabKey, category.name),
                    createdAt = at,
                    localVersion = versions.next(),
                ),
            )
        }
        val current = categories.get(category.id) ?: return category.id
        categories.update(
            current.copy(
                name = category.name,
                color = category.color,
                icon = category.icon,
                // A rename to anything but the suggestion's name (in either language) makes it a plain name.
                prefabKey = keepPrefabKey(current.prefabKey, category.name),
                updatedAt = at,
                dirty = true,
                localVersion = versions.next(),
            ),
        )
        return category.id
    }

    /** Its habits stay, without a category. */
    suspend fun deleteCategory(id: Long) = database.withTransaction {
        val at = now().toString()
        habits.clearCategory(id, at, versions.next())
        categories.softDelete(id, at, versions.next())
    }

    suspend fun getHabit(id: Long): Habit? = habits.get(id)?.takeIf { it.deletedAt == null }?.toModel()

    fun observeLogs(): Flow<List<HabitLog>> =
        logs.observeActive().map { rows ->
            rows.mapNotNull { row ->
                parseStoredDate(row.logDate, "habit_logs", "log_date", row.id)?.let { HabitLog(row.habitId, it) }
            }
        }

    /** New habit when [id] is null, otherwise an edit of that one. */
    suspend fun saveHabit(id: Long?, draft: Habit) {
        val (frequency, frequencyValue) =
            (if (draft.kind == HabitKind.Quit) Frequency.Daily else draft.frequency).storage
        val at = now().toString()
        if (id == null) {
            habits.insert(
                HabitEntity(
                    name = draft.name,
                    color = draft.color,
                    createdAt = at,
                    localVersion = versions.next(),
                    icon = draft.icon,
                    kind = draft.kind.storage,
                    frequency = frequency,
                    frequencyValue = frequencyValue,
                    goal = draft.goal,
                    startDate = LocalDate.now().toString(),
                    endDate = draft.endDate?.toString(),
                    time = draft.time?.toStorage(),
                    categoryId = draft.categoryId,
                ),
            )
        } else {
            val current = habits.get(id) ?: return
            habits.update(
                current.copy(
                    name = draft.name,
                    color = draft.color,
                    icon = draft.icon,
                    kind = draft.kind.storage,
                    frequency = frequency,
                    frequencyValue = frequencyValue,
                    goal = draft.goal,
                    endDate = draft.endDate?.toString(),
                    time = draft.time?.toStorage(),
                    categoryId = draft.categoryId,
                    updatedAt = at,
                    dirty = true,
                    localVersion = versions.next(),
                ),
            )
        }
    }

    /** Hidden now, soft deleted on the server (habit and its logs) by the next sync. */
    suspend fun deleteHabit(habitId: Long) = database.withTransaction {
        val at = now().toString()
        logs.softDeleteOf(habitId, at)
        habits.softDelete(habitId, at, versions.next())
    }

    /**
     * Marks [date] as done, or undone if it already was (every duplicate
     * included). Marking a day unmarked before restores that row: the server
     * keeps one per habit and day.
     */
    suspend fun toggleLog(habitId: Long, date: LocalDate) = database.withTransaction {
        val day = date.toString()
        val at = now().toString()
        val active = logs.activeOn(habitId, day)
        if (active.isNotEmpty()) {
            active.forEach { logs.softDelete(it.id, at, versions.next()) }
            return@withTransaction
        }
        val unmarked = logs.deletedOn(habitId, day)
        if (unmarked != null) {
            logs.restore(unmarked.id, at, versions.next())
        } else {
            logs.insert(HabitLogEntity(habitId = habitId, logDate = day, updatedAt = at, localVersion = versions.next()))
        }
    }
}

internal fun HabitEntity.toModel() = Habit(
    id = id,
    name = name,
    color = color,
    icon = icon,
    kind = HabitKind.from(kind),
    frequency = Frequency.from(frequency, frequencyValue),
    goal = goal,
    // MIN = "start unknown": Schedule and the form already read it that way.
    startDate = parseStoredDate(startDate, "habits", "start_date", id)
        ?: parseStoredDate(createdAt.take(10), "habits", "created_at", id)
        ?: LocalDate.MIN,
    endDate = endDate?.let { parseStoredDate(it, "habits", "end_date", id) },
    time = time?.let { parseStoredTime(it, "habits", "time", id) },
    categoryId = categoryId,
)

private fun LocalTime.toStorage(): String = "%02d:%02d".format(hour, minute)
