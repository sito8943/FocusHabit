package dev.sito8943.focushabit.core.settings

import android.content.Context
import dev.sito8943.focushabit.core.sync.SyncResource
import dev.sito8943.focushabit.core.sync.SyncStateStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Sync cursors (per user and resource, as the server wrote them), the owner
 * of the synced rows and the last successful sync. SharedPreferences: no
 * DataStore dependency for four keys.
 */
class SyncPreferences(context: Context) : SyncStateStore {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _lastSyncAt = MutableStateFlow(prefs.getLong(KEY_LAST_SYNC, 0L).takeIf { it > 0 })
    override val lastSyncAt: Flow<Long?> = _lastSyncAt.asStateFlow()

    override fun cursor(userId: Long, resource: SyncResource): String? = prefs.getString(cursorKey(userId, resource), null)

    override fun setCursor(userId: Long, resource: SyncResource, value: String?) {
        prefs.edit().apply {
            if (value == null) remove(cursorKey(userId, resource)) else putString(cursorKey(userId, resource), value)
        }.apply()
    }

    override fun dataOwner(): Long? = prefs.getLong(KEY_OWNER, 0L).takeIf { prefs.contains(KEY_OWNER) }

    override fun setDataOwner(userId: Long) {
        prefs.edit().putLong(KEY_OWNER, userId).apply()
    }

    override fun setLastSyncAt(epochMillis: Long) {
        prefs.edit().putLong(KEY_LAST_SYNC, epochMillis).apply()
        _lastSyncAt.value = epochMillis
    }

    private fun cursorKey(userId: Long, resource: SyncResource) = "cursor_${resource.name.lowercase()}_$userId"

    private companion object {
        const val PREFS = "focus_habit_sync"
        const val KEY_OWNER = "data_owner"
        const val KEY_LAST_SYNC = "last_sync_at"
    }
}
