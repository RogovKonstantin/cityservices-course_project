package ru.course.cityservices.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import ru.course.cityservices.domain.NotificationItem
import ru.course.cityservices.domain.StatusChange
import kotlin.time.Clock

class NotificationStore {
    private val items = MutableStateFlow<List<NotificationItem>>(emptyList())
    val notifications = items.asStateFlow()
    private var nextId = 1L

    internal fun add(change: StatusChange) {
        val notification = NotificationItem(
            id = nextId++,
            text = "Статус заявки №${change.serverId}: ${change.from.title} → ${change.to.title}",
            createdAt = Clock.System.now(),
        )
        items.value = listOf(notification) + items.value
    }

    internal fun markRead(id: Long) {
        items.value = items.value.map { if (it.id == id) it.copy(isRead = true) else it }
    }

    internal fun clear() {
        items.value = emptyList()
    }
}
