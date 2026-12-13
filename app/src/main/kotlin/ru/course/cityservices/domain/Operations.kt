package ru.course.cityservices.domain

import kotlinx.coroutines.flow.Flow

sealed interface OperationResult<out T> {
    data class Success<T>(val value: T) : OperationResult<T>
    data class Failure(val error: OperationError) : OperationResult<Nothing>
}

sealed interface OperationError {
    data class Validation(val message: String) : OperationError
    data class Authorization(val message: String) : OperationError
    data object Transport : OperationError
    data object Storage : OperationError
    data object InvalidData : OperationError
}

sealed interface Submission {
    data object Confirmed : Submission
    data class Queued(val reason: OperationError) : Submission
}

fun interface CatalogRepository {
    suspend fun load(): OperationResult<List<CityService>>
}

interface SessionRepository {
    suspend fun login(username: String, password: String): OperationResult<SessionData>
    suspend fun restore(): OperationResult<SessionData?>
    suspend fun logout(): OperationResult<Unit>
}

interface RequestsRepository {
    fun observe(userId: Long): Flow<OperationResult<List<ServiceRequest>>>
    suspend fun saveDraft(request: ServiceRequest): OperationResult<Unit>
    suspend fun send(request: ServiceRequest): OperationResult<Unit>
    suspend fun pending(userId: Long): OperationResult<List<ServiceRequest>>
    suspend fun refresh(userId: Long): OperationResult<List<StatusChange>>
}

data class StatusChange(val serverId: Long, val from: RequestStatus, val to: RequestStatus)
