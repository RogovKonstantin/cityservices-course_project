package ru.course.cityservices.network

import kotlin.time.Instant

interface CityApi {
    suspend fun login(username: String, password: String): AuthResponse
    suspend fun getServices(): List<ServiceDto>
    suspend fun getRequests(userId: Long): List<RequestDto>
    suspend fun createRequest(command: CreateRequestDto): RequestDto
}

data class CreateRequestDto(
    val clientRequestId: String,
    val userId: Long,
    val serviceId: Long,
    val comment: String,
    val address: String,
)

data class AuthResponse(
    val success: Boolean,
    val userId: Long,
    val displayName: String,
    val error: String? = null,
    val unavailable: Boolean = false,
)

data class ServiceDto(val id: Long, val title: String, val description: String, val category: String)

data class RequestDto(
    val id: Long,
    val clientRequestId: String,
    val userId: Long,
    val serviceId: Long,
    val status: String,
    val comment: String,
    val address: String,
    val createdAt: Instant,
)
