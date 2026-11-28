package dev.sito8943.focushabit.core.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitDao {

    @Query("SELECT * FROM habits WHERE deleted_at IS NULL ORDER BY created_at, id")
    fun observeActive(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habits WHERE id = :id")
    suspend fun get(id: Long): HabitEntity?

    @Insert
    suspend fun insert(habit: HabitEntity): Long

    @Update
    suspend fun update(habit: HabitEntity)

    @Query("UPDATE habits SET deleted_at = :at, updated_at = :at, local_version = :version WHERE id = :id")
    suspend fun softDelete(id: Long, at: String, version: Long)

    /** Its habits lose the category: an edit of theirs to push (local wins until then). */
    @Query(
        """
        UPDATE habits SET category_id = NULL, dirty = 1, updated_at = :at, local_version = :version
        WHERE category_id = :categoryId
        """,
    )
    suspend fun clearCategory(categoryId: Long, at: String, version: Long)
}

@Dao
interface CategoryDao {

    @Query("SELECT * FROM categories WHERE deleted_at IS NULL ORDER BY name COLLATE NOCASE, id")
    fun observe(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun get(id: Long): CategoryEntity?

    @Insert
    suspend fun insert(category: CategoryEntity): Long

    @Update
    suspend fun update(category: CategoryEntity)

    @Query("UPDATE categories SET deleted_at = :at, updated_at = :at, local_version = :version WHERE id = :id")
    suspend fun softDelete(id: Long, at: String, version: Long)
}

@Dao
interface HabitLogDao {

    /** Days done for the visible habits. */
    @Query(
        """
        SELECT l.* FROM habit_logs l JOIN habits h ON h.id = l.habit_id
        WHERE h.deleted_at IS NULL AND l.deleted_at IS NULL
        """,
    )
    fun observeActive(): Flow<List<HabitLogEntity>>

    @Query("SELECT * FROM habit_logs WHERE habit_id = :habitId AND log_date = :date AND deleted_at IS NULL")
    suspend fun activeOn(habitId: Long, date: String): List<HabitLogEntity>

    /**
     * An unmarked row of that day, to restore instead of creating another: the
     * server keeps one row per habit and day. The one it knows comes first.
     */
    @Query(
        """
        SELECT * FROM habit_logs WHERE habit_id = :habitId AND log_date = :date AND deleted_at IS NOT NULL
        ORDER BY remote_id IS NULL, id LIMIT 1
        """,
    )
    suspend fun deletedOn(habitId: Long, date: String): HabitLogEntity?

    @Insert
    suspend fun insert(log: HabitLogEntity): Long

    @Query("UPDATE habit_logs SET deleted_at = :at, updated_at = :at, local_version = :version WHERE id = :id")
    suspend fun softDelete(id: Long, at: String, version: Long)

    /**
     * Marks an unmarked day again. A row the server never confirmed takes a
     * new [clientId]: replaying the old one would return the server row as it
     * is, deleted (no restore), while a new one makes the server restore the
     * day's row by habit and date.
     */
    @Query(
        """
        UPDATE habit_logs SET deleted_at = NULL, updated_at = :at, local_version = :version,
            client_id = CASE WHEN remote_id IS NULL THEN :clientId ELSE client_id END
        WHERE id = :id
        """,
    )
    suspend fun restore(id: Long, at: String, version: Long, clientId: String = newClientId())

    /** The habit went: the server soft-deletes its logs with it, nothing to push for them. */
    @Query("UPDATE habit_logs SET deleted_at = :at, updated_at = :at WHERE habit_id = :habitId AND deleted_at IS NULL")
    suspend fun softDeleteOf(habitId: Long, at: String)
}
