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

    // --- Sync ---------------------------------------------------------------

    @Query("SELECT * FROM habits")
    suspend fun getAll(): List<HabitEntity>

    @Query("SELECT * FROM habits WHERE remote_id = :remoteId")
    suspend fun getByRemoteId(remoteId: Long): HabitEntity?

    @Query("SELECT * FROM habits WHERE client_id = :clientId")
    suspend fun getByClientId(clientId: String): HabitEntity?

    @Query("SELECT * FROM habits WHERE remote_id IS NULL AND deleted_at IS NULL ORDER BY id")
    suspend fun pendingCreates(): List<HabitEntity>

    @Query("SELECT * FROM habits WHERE remote_id IS NOT NULL AND dirty = 1 AND deleted_at IS NULL ORDER BY id")
    suspend fun pendingUpdates(): List<HabitEntity>

    @Query("SELECT * FROM habits WHERE remote_id IS NOT NULL AND deleted_at IS NOT NULL AND remote_deleted = 0 ORDER BY id")
    suspend fun pendingDeletes(): List<HabitEntity>

    @Query("SELECT * FROM habits WHERE remote_id IS NOT NULL AND deleted_at IS NULL AND remote_deleted = 1 ORDER BY id")
    suspend fun pendingRestores(): List<HabitEntity>

    /** Keeps `dirty` if she edited it while the request was in flight. */
    @Query(
        """
        UPDATE habits SET remote_id = :remoteId, remote_deleted = 0,
            dirty = CASE WHEN local_version = :version THEN 0 ELSE 1 END
        WHERE id = :id
        """,
    )
    suspend fun markCreated(id: Long, remoteId: Long, version: Long)

    /**
     * The server confirmed a PATCH: [serverUpdatedAt] is its new `updatedAt` (the next base). If she edited it
     * meanwhile the row stays dirty and keeps its local `updated_at`, but the base still moves.
     */
    @Query(
        """
        UPDATE habits SET server_updated_at = :serverUpdatedAt,
            dirty = CASE WHEN local_version = :version THEN 0 ELSE dirty END,
            updated_at = CASE WHEN local_version = :version THEN :updatedAt ELSE updated_at END
        WHERE id = :id
        """,
    )
    suspend fun markUpdated(id: Long, version: Long, updatedAt: String, serverUpdatedAt: String?)

    // The server bumps `updatedAt` on a delete or restore and does not say how much: base unknown until the next pull.
    @Query("UPDATE habits SET remote_deleted = :deleted, server_updated_at = NULL WHERE id IN (:ids)")
    suspend fun markRemoteDeleted(ids: List<Long>, deleted: Boolean)

    /** The server does not have it any more: created again, as a new row (new `client_id`). */
    @Query("UPDATE habits SET remote_id = NULL, remote_deleted = 0, dirty = 1, client_id = :clientId WHERE id = :id")
    suspend fun unlinkRemote(id: Long, clientId: String)

    /** A pulled row is the server copy of this local one (lost create answer, same day marked twice). */
    @Query("UPDATE habits SET remote_id = :remoteId, remote_deleted = :remoteDeleted WHERE id = :id")
    suspend fun link(id: Long, remoteId: Long, remoteDeleted: Boolean)

    @Query("DELETE FROM habits WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM habits")
    suspend fun deleteAll()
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

    // --- Sync ---------------------------------------------------------------

    @Query("SELECT * FROM categories")
    suspend fun getAll(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE remote_id = :remoteId")
    suspend fun getByRemoteId(remoteId: Long): CategoryEntity?

    @Query("SELECT * FROM categories WHERE client_id = :clientId")
    suspend fun getByClientId(clientId: String): CategoryEntity?

    @Query("SELECT * FROM categories WHERE remote_id IS NULL AND deleted_at IS NULL ORDER BY id")
    suspend fun pendingCreates(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE remote_id IS NOT NULL AND dirty = 1 AND deleted_at IS NULL ORDER BY id")
    suspend fun pendingUpdates(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE remote_id IS NOT NULL AND deleted_at IS NOT NULL AND remote_deleted = 0 ORDER BY id")
    suspend fun pendingDeletes(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE remote_id IS NOT NULL AND deleted_at IS NULL AND remote_deleted = 1 ORDER BY id")
    suspend fun pendingRestores(): List<CategoryEntity>

    /** Keeps `dirty` if she edited it while the request was in flight. */
    @Query(
        """
        UPDATE categories SET remote_id = :remoteId, remote_deleted = 0,
            dirty = CASE WHEN local_version = :version THEN 0 ELSE 1 END
        WHERE id = :id
        """,
    )
    suspend fun markCreated(id: Long, remoteId: Long, version: Long)

    /**
     * The server confirmed a PATCH: [serverUpdatedAt] is its new `updatedAt` (the next base). If she edited it
     * meanwhile the row stays dirty and keeps its local `updated_at`, but the base still moves.
     */
    @Query(
        """
        UPDATE categories SET server_updated_at = :serverUpdatedAt,
            dirty = CASE WHEN local_version = :version THEN 0 ELSE dirty END,
            updated_at = CASE WHEN local_version = :version THEN :updatedAt ELSE updated_at END
        WHERE id = :id
        """,
    )
    suspend fun markUpdated(id: Long, version: Long, updatedAt: String, serverUpdatedAt: String?)

    // The server bumps `updatedAt` on a delete or restore and does not say how much: base unknown until the next pull.
    @Query("UPDATE categories SET remote_deleted = :deleted, server_updated_at = NULL WHERE id IN (:ids)")
    suspend fun markRemoteDeleted(ids: List<Long>, deleted: Boolean)

    /** The server does not have it any more: created again, as a new row (new `client_id`). */
    @Query("UPDATE categories SET remote_id = NULL, remote_deleted = 0, dirty = 1, client_id = :clientId WHERE id = :id")
    suspend fun unlinkRemote(id: Long, clientId: String)

    /** A pulled row is the server copy of this local one (lost create answer, same day marked twice). */
    @Query("UPDATE categories SET remote_id = :remoteId, remote_deleted = :remoteDeleted WHERE id = :id")
    suspend fun link(id: Long, remoteId: Long, remoteDeleted: Boolean)

    @Query("DELETE FROM categories WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM categories")
    suspend fun deleteAll()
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

    // --- Sync ---------------------------------------------------------------

    @Query("SELECT * FROM habit_logs")
    suspend fun getAll(): List<HabitLogEntity>

    @Query("SELECT * FROM habit_logs WHERE remote_id = :remoteId")
    suspend fun getByRemoteId(remoteId: Long): HabitLogEntity?

    @Query("SELECT * FROM habit_logs WHERE client_id = :clientId")
    suspend fun getByClientId(clientId: String): HabitLogEntity?

    /** A row of that day the server does not know yet, deleted or not: the pull links it. */
    @Query("SELECT * FROM habit_logs WHERE habit_id = :habitId AND log_date = :date AND remote_id IS NULL ORDER BY deleted_at IS NOT NULL, id LIMIT 1")
    suspend fun unlinkedOn(habitId: Long, date: String): HabitLogEntity?

    /**
     * Logs of a deleted habit are not pushed: deleting the habit on the
     * server takes them with it. Creates of a habit without `remote_id` come
     * out with a null [PendingLog.habitRemoteId] and wait.
     */
    @Query(
        """
        SELECT l.id, l.remote_id AS remoteId, l.client_id AS clientId, h.remote_id AS habitRemoteId,
            l.log_date AS logDate, l.local_version AS localVersion
        FROM habit_logs l JOIN habits h ON h.id = l.habit_id
        WHERE l.remote_id IS NULL AND l.deleted_at IS NULL AND h.deleted_at IS NULL
        ORDER BY l.id
        """,
    )
    suspend fun pendingCreates(): List<PendingLog>

    @Query(
        """
        SELECT l.* FROM habit_logs l JOIN habits h ON h.id = l.habit_id
        WHERE l.remote_id IS NOT NULL AND l.deleted_at IS NOT NULL AND l.remote_deleted = 0 AND h.deleted_at IS NULL
        ORDER BY l.id
        """,
    )
    suspend fun pendingDeletes(): List<HabitLogEntity>

    @Query(
        """
        SELECT l.* FROM habit_logs l JOIN habits h ON h.id = l.habit_id
        WHERE l.remote_id IS NOT NULL AND l.deleted_at IS NULL AND l.remote_deleted = 1 AND h.deleted_at IS NULL
        ORDER BY l.id
        """,
    )
    suspend fun pendingRestores(): List<HabitLogEntity>

    @Query(
        """
        UPDATE habit_logs SET remote_id = :remoteId, remote_deleted = 0,
            dirty = CASE WHEN local_version = :version THEN 0 ELSE 1 END
        WHERE id = :id
        """,
    )
    suspend fun markCreated(id: Long, remoteId: Long, version: Long)

    @Query("UPDATE habit_logs SET remote_deleted = :deleted WHERE id IN (:ids)")
    suspend fun markRemoteDeleted(ids: List<Long>, deleted: Boolean)

    /** The server deleted the habit and its logs with it. */
    @Query(
        """
        UPDATE habit_logs SET remote_deleted = 1, deleted_at = COALESCE(deleted_at, :at)
        WHERE habit_id = :habitId AND remote_id IS NOT NULL
        """,
    )
    suspend fun markRemoteDeletedOf(habitId: Long, at: String)

    @Query("UPDATE habit_logs SET remote_id = NULL, remote_deleted = 0, dirty = 1, client_id = :clientId WHERE id = :id")
    suspend fun unlinkRemote(id: Long, clientId: String)

    @Query("UPDATE habit_logs SET remote_id = :remoteId, remote_deleted = :remoteDeleted WHERE id = :id")
    suspend fun link(id: Long, remoteId: Long, remoteDeleted: Boolean)

    @Update
    suspend fun update(log: HabitLogEntity)

    @Query("DELETE FROM habit_logs WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM habit_logs")
    suspend fun deleteAll()
}

/** A log to create, with the server id of its habit (null = the habit is not there yet). */
data class PendingLog(
    val id: Long,
    val remoteId: Long?,
    val clientId: String,
    val habitRemoteId: Long?,
    val logDate: String,
    val localVersion: Long,
)

/** How much is waiting to go up, and the newest local write (it re-arms the auto sync). */
data class PendingStats(val count: Int, val version: Long)

/**
 * The "pending" conditions of the three tables together. They mirror the
 * `pending*` queries of each DAO: change both.
 */
@Dao
interface SyncDao {

    @Query(
        """
        SELECT ($PENDING_COUNT) AS count,
            MAX(
                COALESCE((SELECT MAX(local_version) FROM categories), 0),
                COALESCE((SELECT MAX(local_version) FROM habits), 0),
                COALESCE((SELECT MAX(local_version) FROM habit_logs), 0)
            ) AS version
        """,
    )
    fun observePendingStats(): Flow<PendingStats>

    @Query("SELECT $PENDING_COUNT")
    suspend fun pendingCount(): Int

    companion object {
        private const val ROW_PENDING =
            "((deleted_at IS NULL AND (remote_id IS NULL OR dirty = 1)) " +
                "OR (remote_id IS NOT NULL AND (deleted_at IS NOT NULL) <> remote_deleted))"

        const val PENDING_COUNT =
            "(SELECT COUNT(*) FROM categories WHERE $ROW_PENDING)" +
                " + (SELECT COUNT(*) FROM habits WHERE $ROW_PENDING)" +
                " + (SELECT COUNT(*) FROM habit_logs l JOIN habits h ON h.id = l.habit_id WHERE h.deleted_at IS NULL" +
                " AND ((l.remote_id IS NULL AND l.deleted_at IS NULL)" +
                " OR (l.remote_id IS NOT NULL AND (l.deleted_at IS NOT NULL) <> l.remote_deleted)))"
    }
}
