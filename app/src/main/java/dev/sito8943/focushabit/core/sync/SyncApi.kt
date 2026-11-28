package dev.sito8943.focushabit.core.sync

import dev.sito8943.focushabit.core.network.RestClient
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/** The three resources of the habits server; same endpoints for each. */
enum class SyncResource(val path: String) {
    CATEGORIES("/categories"),
    HABITS("/habits"),
    LOGS("/logs"),
}

/**
 * What the sync needs from `servers/habits` (docs/sync-api.md). An interface
 * so `SyncPush`/`SyncPull` are tested without HTTP.
 */
interface HabitEndpoints {
    /** [updatedSince] null = every row of the user, deleted ones included. */
    suspend fun categories(updatedSince: String?, page: Int, size: Int): PageResponse<RemoteCategory>
    suspend fun habits(updatedSince: String?, page: Int, size: Int): PageResponse<RemoteHabit>
    suspend fun logs(updatedSince: String?, page: Int, size: Int): PageResponse<RemoteLog>

    /** @return server ids in request order. */
    suspend fun createCategories(bodies: List<CategoryBody>): List<Long>
    suspend fun createHabits(bodies: List<HabitBody>): List<Long>
    suspend fun createLogs(bodies: List<LogBody>): List<Long>

    /** @return the rows after the update. */
    suspend fun updateCategories(bodies: List<CategoryBody>): List<RemoteCategory>
    suspend fun updateHabits(bodies: List<HabitBody>): List<RemoteHabit>

    /** Soft delete. Already deleted ids are fine. */
    suspend fun delete(resource: SyncResource, ids: List<Long>)
    suspend fun restore(resource: SyncResource, ids: List<Long>)
}

class HabitsApi(private val client: RestClient) : HabitEndpoints {

    override suspend fun categories(updatedSince: String?, page: Int, size: Int): PageResponse<RemoteCategory> =
        client.get(listPath(SyncResource.CATEGORIES, updatedSince, page, size), auth = true)

    override suspend fun habits(updatedSince: String?, page: Int, size: Int): PageResponse<RemoteHabit> =
        client.get(listPath(SyncResource.HABITS, updatedSince, page, size), auth = true)

    override suspend fun logs(updatedSince: String?, page: Int, size: Int): PageResponse<RemoteLog> =
        client.get(listPath(SyncResource.LOGS, updatedSince, page, size), auth = true)

    override suspend fun createCategories(bodies: List<CategoryBody>): List<Long> =
        client.post("${SyncResource.CATEGORIES.path}/batch", bodies, auth = true)

    override suspend fun createHabits(bodies: List<HabitBody>): List<Long> =
        client.post("${SyncResource.HABITS.path}/batch", bodies, auth = true)

    override suspend fun createLogs(bodies: List<LogBody>): List<Long> =
        client.post("${SyncResource.LOGS.path}/batch", bodies, auth = true)

    override suspend fun updateCategories(bodies: List<CategoryBody>): List<RemoteCategory> =
        client.patch("${SyncResource.CATEGORIES.path}/batch", bodies)

    override suspend fun updateHabits(bodies: List<HabitBody>): List<RemoteHabit> =
        client.patch("${SyncResource.HABITS.path}/batch", bodies)

    override suspend fun delete(resource: SyncResource, ids: List<Long>) {
        client.delete<Unit, List<Long>>(resource.path, ids)
    }

    override suspend fun restore(resource: SyncResource, ids: List<Long>) {
        client.patch<Unit, List<Long>>("${resource.path}/restore", ids)
    }

    private fun listPath(resource: SyncResource, updatedSince: String?, page: Int, size: Int): String {
        val since = updatedSince?.let { "&updatedSince=" + URLEncoder.encode(it, StandardCharsets.UTF_8.name()) }.orEmpty()
        return "${resource.path}?page=$page&size=$size$since"
    }
}
