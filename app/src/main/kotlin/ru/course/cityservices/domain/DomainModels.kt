package ru.course.cityservices.domain

import kotlin.time.Instant

data class CityService(
    val id: Long,
    val title: String,
    val description: String,
    val category: String,
)

enum class RequestStatus(val title: String) {
    CREATED("Создана"),
    ACCEPTED("Принята"),
    IN_PROGRESS("В работе"),
    DONE("Выполнена"),
    UNKNOWN("Неизвестный статус");

    fun next(): RequestStatus? = when (this) {
        CREATED -> ACCEPTED
        ACCEPTED -> IN_PROGRESS
        IN_PROGRESS -> DONE
        DONE, UNKNOWN -> null
    }

    companion object {
        fun fromTitle(title: String): RequestStatus =
            entries.firstOrNull { it.title == title } ?: UNKNOWN
    }
}

enum class DeliveryState { PENDING, CONFIRMED, LEGACY }

data class ServiceRequest(
    val clientRequestId: String,
    val serverId: Long?,
    val userId: Long,
    val serviceId: Long,
    val comment: String,
    val address: String,
    val createdAt: Instant,
    val status: RequestStatus,
    val delivery: DeliveryState,
)

data class SessionData(val username: String, val userId: Long, val displayName: String)

data class NotificationItem(
    val id: Long,
    val text: String,
    val createdAt: Instant,
    val isRead: Boolean = false,
)
