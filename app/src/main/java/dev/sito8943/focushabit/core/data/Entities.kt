package dev.sito8943.focushabit.core.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/*
 * Sync state, the same in the three tables (SitoNotas' design, see
 * docs/sync-api.md and `core/sync`):
 *
 * - `remote_id`: server id. Null = not created there yet. The local `id`
 *   never matches it.
 * - `client_id`: UUID sent as `clientId` on create, so a replayed create
 *   returns the existing row instead of a duplicate.
 * - `deleted_at`: soft delete. Rows are never deleted for real here: a delete
 *   has to reach the server, and a create still in flight needs its row.
 * - `remote_deleted`: what the server believes. `(deleted_at != null) !=
 *   remote_deleted` is a delete (or restore) still to push.
 * - `dirty`: fields changed since the last confirmed write (PATCH pending).
 * - `local_version`: bumped on every local write. A confirmation clears
 *   `dirty` only if the version did not move while the request was in flight.
 * - `updated_at`: ISO-8601. The server's when synced, the local clock until then.
 * - `server_updated_at` (categories, habits): the row's `updatedAt` exactly as the
 *   server last returned it; sent as `baseUpdatedAt` on a PATCH. Never a local
 *   clock value. Null = unknown (no base is sent).
 */

/** A user-defined group of habits. */
@Entity(
    tableName = "categories",
    indices = [
        Index(value = ["remote_id"], unique = true),
        Index(value = ["client_id"], unique = true),
    ],
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "remote_id")
    val remoteId: Long? = null,
    @ColumnInfo(name = "client_id")
    val clientId: String = newClientId(),
    val name: String,
    val color: String,
    val icon: String? = null,
    /** Suggestion it came from while not renamed; the UI shows its translated name. */
    @ColumnInfo(name = "prefab_key")
    val prefabKey: String? = null,
    @ColumnInfo(name = "created_at")
    val createdAt: String,
    @ColumnInfo(name = "updated_at")
    val updatedAt: String = createdAt,
    @ColumnInfo(name = "deleted_at")
    val deletedAt: String? = null,
    @ColumnInfo(name = "remote_deleted", defaultValue = "0")
    val remoteDeleted: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    val dirty: Boolean = true,
    @ColumnInfo(name = "local_version", defaultValue = "0")
    val localVersion: Long = 0,
    @ColumnInfo(name = "server_updated_at")
    val serverUpdatedAt: String? = null,
)

/** A habit as stored on this phone. Room is the local source of truth. */
@Entity(
    tableName = "habits",
    indices = [
        Index(value = ["remote_id"], unique = true),
        Index(value = ["client_id"], unique = true),
    ],
)
data class HabitEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "remote_id")
    val remoteId: Long? = null,
    @ColumnInfo(name = "client_id")
    val clientId: String = newClientId(),
    val name: String,
    val color: String,
    /** ISO-8601 instant. Orders the list. */
    @ColumnInfo(name = "created_at")
    val createdAt: String,
    @ColumnInfo(name = "updated_at")
    val updatedAt: String = createdAt,
    @ColumnInfo(name = "deleted_at")
    val deletedAt: String? = null,
    @ColumnInfo(name = "remote_deleted", defaultValue = "0")
    val remoteDeleted: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    val dirty: Boolean = true,
    @ColumnInfo(name = "local_version", defaultValue = "0")
    val localVersion: Long = 0,
    @ColumnInfo(name = "server_updated_at")
    val serverUpdatedAt: String? = null,
    /** Font Awesome icon name. */
    val icon: String? = null,
    /** `build` or `quit`. */
    @ColumnInfo(defaultValue = "build")
    val kind: String = "build",
    /** `daily`, `weekdays`, `interval`, `week`, `month` or `weekdays_min` (see `Frequency.storage`). */
    @ColumnInfo(defaultValue = "daily")
    val frequency: String = "daily",
    @ColumnInfo(name = "frequency_value", defaultValue = "1")
    val frequencyValue: Int = 1,
    val goal: Int? = null,
    /** `YYYY-MM-DD`, local day the habit started counting. */
    @ColumnInfo(name = "start_date", defaultValue = "")
    val startDate: String = "",
    /** `YYYY-MM-DD`, optional last day it counts (inclusive). */
    @ColumnInfo(name = "end_date")
    val endDate: String? = null,
    /** `HH:mm`, optional time of day. */
    val time: String? = null,
    /** Optional local [CategoryEntity] id; cleared when the category is deleted. */
    @ColumnInfo(name = "category_id")
    val categoryId: Long? = null,
)

/**
 * One day marked as done. [logDate] is `YYYY-MM-DD`, the same plain date
 * string the server stores. Unmarking soft-deletes it; marking the same day
 * again restores that row.
 */
@Entity(
    tableName = "habit_logs",
    foreignKeys = [
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["habit_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["remote_id"], unique = true),
        Index(value = ["client_id"], unique = true),
        Index(value = ["habit_id", "log_date"]),
    ],
)
data class HabitLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "remote_id")
    val remoteId: Long? = null,
    @ColumnInfo(name = "client_id")
    val clientId: String = newClientId(),
    @ColumnInfo(name = "habit_id")
    val habitId: Long,
    @ColumnInfo(name = "log_date")
    val logDate: String,
    @ColumnInfo(name = "updated_at")
    val updatedAt: String = "",
    @ColumnInfo(name = "deleted_at")
    val deletedAt: String? = null,
    @ColumnInfo(name = "remote_deleted", defaultValue = "0")
    val remoteDeleted: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    val dirty: Boolean = true,
    @ColumnInfo(name = "local_version", defaultValue = "0")
    val localVersion: Long = 0,
)

/** New UUID for `client_id`. */
fun newClientId(): String = UUID.randomUUID().toString()
