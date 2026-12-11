package dev.sito8943.focushabit.core.sync

import dev.sito8943.kit.network.RestClient
import dev.sito8943.kit.network.ApiException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** The three resources of the habits server; same endpoints for each. */
enum class SyncResource(val path: String) {
    CATEGORIES("/categories"),
    HABITS("/habits"),
    LOGS("/logs"),
}

/**
 * A PATCH batch was rejected whole (409 with `conflicts`): [rows] are the
 * server's current copies of the rows whose `baseUpdatedAt` was stale or that
 * are deleted there. Nothing of the batch was written.
 */
class SyncConflictException(val rows: List<Any>) : Exception("Sync conflict on ${rows.size} row(s)")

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

    /**
     * @return the rows after the update.
     * @throws SyncConflictException a row's `baseUpdatedAt` is stale or the row is deleted on the server.
     */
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
        conflictAware(RemoteCategory.serializer()) { client.patch("${SyncResource.CATEGORIES.path}/batch", bodies) }

    override suspend fun updateHabits(bodies: List<HabitBody>): List<RemoteHabit> =
        conflictAware(RemoteHabit.serializer()) { client.patch("${SyncResource.HABITS.path}/batch", bodies) }

    override suspend fun delete(resource: SyncResource, ids: List<Long>) {
        client.delete<Unit, List<Long>>(resource.path, ids)
    }

    override suspend fun restore(resource: SyncResource, ids: List<Long>) {
        client.patch<Unit, List<Long>>("${resource.path}/restore", ids)
    }

    /** A `409` with `conflicts` becomes [SyncConflictException]; any other error (the logs 409) passes as is. */
    private suspend fun <T : Any> conflictAware(row: KSerializer<T>, call: suspend () -> List<T>): List<T> {
        try {
            return call()
        } catch (error: ApiException) {
            val rows = error.conflictsOrNull(row) ?: throw error
            throw SyncConflictException(rows)
        }
    }

    private fun listPath(resource: SyncResource, updatedSince: String?, page: Int, size: Int): String {
        val since = updatedSince?.let { "&updatedSince=" + URLEncoder.encode(it, StandardCharsets.UTF_8.name()) }.orEmpty()
        return "${resource.path}?page=$page&size=$size$since"
    }
}

private const val HTTP_CONFLICT = 409
private val lenientJson = Json { ignoreUnknownKeys = true }

/** The rows of a `409` body `{ message, conflicts }`; null for any other 409 (the logs one) or a body that is not JSON. */
internal fun <T : Any> ApiException.conflictsOrNull(row: KSerializer<T>): List<T>? {
    if (status != HTTP_CONFLICT) return null
    val text = body?.takeIf { it.isNotBlank() } ?: return null
    return try {
        lenientJson.decodeFromString(ConflictBody.serializer(row), text).conflicts?.filterNotNull()
    } catch (_: SerializationException) {
        null
    }
}
