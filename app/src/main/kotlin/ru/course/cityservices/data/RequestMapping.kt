package ru.course.cityservices.data

import ru.course.cityservices.domain.DeliveryState
import ru.course.cityservices.domain.RequestStatus
import ru.course.cityservices.domain.ServiceRequest
import ru.course.cityservices.network.RequestDto
import ru.course.cityservices.storage.RequestEntity
import kotlin.time.Instant

internal fun RequestEntity.toDomain() = ServiceRequest(
    clientRequestId = clientRequestId,
    serverId = serverId,
    userId = userId,
    serviceId = serviceId,
    comment = comment,
    address = address,
    createdAt = Instant.fromEpochMilliseconds(createdAt),
    status = RequestStatus.fromTitle(status),
    delivery = DeliveryState.valueOf(delivery),
)

internal fun ServiceRequest.toEntity() = RequestEntity(
    userId = userId,
    clientRequestId = clientRequestId,
    serverId = serverId,
    serviceId = serviceId,
    status = status.title,
    comment = comment,
    address = address,
    createdAt = createdAt.toEpochMilliseconds(),
    delivery = delivery.name,
)

internal fun RequestDto.toEntity() = RequestEntity(
    userId = userId,
    clientRequestId = clientRequestId,
    serverId = id,
    serviceId = serviceId,
    status = status,
    comment = comment,
    address = address,
    createdAt = createdAt.toEpochMilliseconds(),
    delivery = DeliveryState.CONFIRMED.name,
)
