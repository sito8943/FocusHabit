package dev.sito8943.focushabit.core.sync

import kotlinx.serialization.Serializable

/*
 * Wire shapes of docs/sync-api.md. Request bodies have no default values on
 * purpose: kotlinx-serialization skips a property equal to its default, and a
 * PATCH replaces the whole row.
 */

@Serializable
data class PageResponse<T>(
    val items: List<T> = emptyList(),
    val page: Int = 0,
    val size: Int = 0,
    val totalItems: Long = 0,
    val totalPages: Int = 0,
)

@Serializable
data class RemoteCategory(
    val id: Long,
    val clientId: String? = null,
    val name: String = "",
    val color: String = "",
    val icon: String? = null,
    val prefabKey: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val deletedAt: String? = null,
)

@Serializable
data class RemoteHabit(
    val id: Long,
    val clientId: String? = null,
    val name: String = "",
    val color: String = "",
    val icon: String? = null,
    val kind: String = "build",
    val frequency: String = "daily",
    val frequencyValue: Int = 1,
    val goal: Int? = null,
    val startDate: String = "",
    val endDate: String? = null,
    val time: String? = null,
    val categoryId: Long? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val deletedAt: String? = null,
)

@Serializable
data class RemoteLog(
    val id: Long,
    val clientId: String? = null,
    val habitId: Long,
    val logDate: String,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val deletedAt: String? = null,
)

/** Create (without [id]) and PATCH (with it) body of a category. */
@Serializable
data class CategoryBody(
    val id: Long? = null,
    val clientId: String,
    val name: String,
    val color: String,
    val icon: String?,
    val prefabKey: String?,
    /** PATCH only: the row's `updatedAt` as the server last returned it. Null = not sent (no conflict check). */
    val baseUpdatedAt: String? = null,
)

@Serializable
data class HabitBody(
    val id: Long? = null,
    val clientId: String,
    val name: String,
    val color: String,
    val icon: String?,
    val kind: String,
    val frequency: String,
    val frequencyValue: Int,
    val goal: Int?,
    val startDate: String,
    val endDate: String?,
    val time: String?,
    val categoryId: Long?,
    /** PATCH only: the row's `updatedAt` as the server last returned it. Null = not sent (no conflict check). */
    val baseUpdatedAt: String? = null,
)

/** Body of a `409` on a PATCH batch with stale rows: the server's current copy of each. */
@Serializable
data class ConflictBody<T>(val message: String? = null, val conflicts: List<T>? = null)

@Serializable
data class LogBody(
    val clientId: String,
    val habitId: Long,
    val logDate: String,
)
