package dev.sito8943.focushabit.core.sync

import kotlinx.coroutines.flow.Flow

/**
 * Persistent sync state. `SyncPreferences` implements it on
 * SharedPreferences; tests use one in memory.
 */
interface SyncStateStore {
    /** Highest server `updatedAt` pulled for [resource], exactly as the server wrote it. */
    fun cursor(userId: Long, resource: SyncResource): String?
    fun setCursor(userId: Long, resource: SyncResource, value: String?)

    fun clearCursors(userId: Long) {
        SyncResource.entries.forEach { setCursor(userId, it, null) }
    }

    /** Account that owns the synced rows on this phone; null = none yet. */
    fun dataOwner(): Long?
    fun setDataOwner(userId: Long)

    val lastSyncAt: Flow<Long?>
    fun setLastSyncAt(epochMillis: Long)
}
