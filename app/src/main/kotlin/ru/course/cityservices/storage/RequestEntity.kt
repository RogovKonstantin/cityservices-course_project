package ru.course.cityservices.storage

import androidx.room.Entity
import androidx.room.Index

@Entity(tableName = "requests", primaryKeys = ["userId", "clientRequestId"], indices = [
    Index(value = ["userId", "createdAt"]),
])
data class RequestEntity(
    val userId: Long,
    val clientRequestId: String,
    val serverId: Long?,
    val serviceId: Long,
    val status: String,
    val comment: String,
    val address: String,
    val createdAt: Long,
    val delivery: String,
)
