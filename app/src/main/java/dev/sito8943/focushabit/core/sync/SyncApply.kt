package dev.sito8943.focushabit.core.sync

import dev.sito8943.focushabit.core.data.CategoryEntity
import dev.sito8943.focushabit.core.data.FocusHabitDatabase
import dev.sito8943.focushabit.core.data.HabitEntity
import dev.sito8943.focushabit.core.data.HabitLogEntity

/*
 * "Server wins": overwrite a local row with the server's copy, a deletion
 * included (`deletedAt` set = deleted here too), nothing left to push and the
 * server's `updatedAt` stored as the base of the next PATCH. Used by the pull
 * (row without local changes) and by the push (409 on a stale PATCH).
 */

internal suspend fun FocusHabitDatabase.applyServerCategory(item: RemoteCategory, local: CategoryEntity) =
    categories().update(item.toEntity(local.clientId).copy(id = local.id, localVersion = local.localVersion))

internal suspend fun FocusHabitDatabase.applyServerHabit(item: RemoteHabit, local: HabitEntity, localCategoryId: Long?) =
    habits().update(item.toEntity(local.clientId, localCategoryId).copy(id = local.id, localVersion = local.localVersion))

internal suspend fun FocusHabitDatabase.applyServerLog(item: RemoteLog, local: HabitLogEntity, localHabitId: Long) =
    logs().update(item.toEntity(local.clientId, localHabitId).copy(id = local.id, localVersion = local.localVersion))

internal fun RemoteCategory.toEntity(clientId: String) = CategoryEntity(
    remoteId = id,
    clientId = clientId,
    name = name,
    color = color,
    icon = icon,
    prefabKey = prefabKey,
    createdAt = createdAt ?: updatedAt.orEmpty(),
    updatedAt = updatedAt.orEmpty(),
    serverUpdatedAt = updatedAt,
    deletedAt = deletedAt,
    remoteDeleted = deletedAt != null,
    dirty = false,
)

internal fun RemoteHabit.toEntity(clientId: String, localCategoryId: Long?) = HabitEntity(
    remoteId = id,
    clientId = clientId,
    name = name,
    color = color,
    createdAt = createdAt ?: updatedAt.orEmpty(),
    updatedAt = updatedAt.orEmpty(),
    serverUpdatedAt = updatedAt,
    deletedAt = deletedAt,
    remoteDeleted = deletedAt != null,
    dirty = false,
    icon = icon,
    kind = kind,
    frequency = frequency,
    frequencyValue = frequencyValue,
    goal = goal,
    startDate = startDate,
    endDate = endDate,
    time = time,
    categoryId = localCategoryId,
)

internal fun RemoteLog.toEntity(clientId: String, localHabitId: Long) = HabitLogEntity(
    remoteId = id,
    clientId = clientId,
    habitId = localHabitId,
    logDate = logDate,
    updatedAt = updatedAt.orEmpty(),
    deletedAt = deletedAt,
    remoteDeleted = deletedAt != null,
    dirty = false,
)
