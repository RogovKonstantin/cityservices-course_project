package ru.course.cityservices.data

import android.database.sqlite.SQLiteException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import ru.course.cityservices.domain.DeliveryState
import ru.course.cityservices.domain.OperationError
import ru.course.cityservices.domain.OperationResult
import ru.course.cityservices.domain.RequestStatus
import ru.course.cityservices.domain.RequestsRepository
import ru.course.cityservices.domain.ServiceRequest
import ru.course.cityservices.domain.StatusChange
import ru.course.cityservices.network.CityApi
import ru.course.cityservices.network.CreateRequestDto
import ru.course.cityservices.network.RequestDto
import ru.course.cityservices.storage.RequestDao
import ru.course.cityservices.storage.RequestEntity
import java.io.IOException

class RequestsDataRepository(private val api: CityApi, private val dao: RequestDao) : RequestsRepository {
    override fun observe(userId: Long): Flow<OperationResult<List<ServiceRequest>>> =
        dao.observe(userId)
            .map<List<RequestEntity>, OperationResult<List<ServiceRequest>>> { rows ->
                OperationResult.Success(rows.map { it.toDomain() })
            }
            .catch { failure ->
                if (failure !is SQLiteException) throw failure
                emit(OperationResult.Failure(OperationError.Storage))
            }

    override suspend fun saveDraft(request: ServiceRequest): OperationResult<Unit> =
        accessStorage { dao.insert(request.toEntity()) }

    override suspend fun pending(userId: Long): OperationResult<List<ServiceRequest>> =
        accessStorage { dao.pending(userId).map { it.toDomain() } }

    override suspend fun send(request: ServiceRequest): OperationResult<Unit> {
        val response = try {
            api.createRequest(
                CreateRequestDto(request.clientRequestId, request.userId, request.serviceId, request.comment, request.address)
            )
        } catch (_: IOException) {
            return OperationResult.Failure(OperationError.Transport)
        }
        if (!response.belongsTo(request.userId) || response.clientRequestId != request.clientRequestId) {
            return OperationResult.Failure(OperationError.InvalidData)
        }
        return accessStorage { dao.update(listOf(response.toEntity())) }
    }

    override suspend fun refresh(userId: Long): OperationResult<List<StatusChange>> {
        val received = try {
            api.getRequests(userId)
        } catch (_: IOException) {
            return OperationResult.Failure(OperationError.Transport)
        }
        if (received.any { !it.belongsTo(userId) } ||
            received.map { it.clientRequestId }.toSet().size != received.size
        ) {
            return OperationResult.Failure(OperationError.InvalidData)
        }
        return accessStorage {
            val previous = dao.forUser(userId).associateBy { it.clientRequestId }
            val changes = received.mapNotNull { item ->
                val old = previous[item.clientRequestId] ?: return@mapNotNull null
                if (old.delivery != DeliveryState.CONFIRMED.name || old.status == item.status) {
                    return@mapNotNull null
                }
                StatusChange(item.id, RequestStatus.fromTitle(old.status), RequestStatus.fromTitle(item.status))
            }
            val updates = received.map { it.toEntity() }.filter { previous[it.clientRequestId] != it }
            if (updates.isNotEmpty()) dao.update(updates)
            changes
        }
    }

    private fun RequestDto.belongsTo(userId: Long): Boolean =
        this.userId == userId && id > 0 && clientRequestId.isNotBlank()

    private suspend fun <T> accessStorage(block: suspend () -> T): OperationResult<T> = try {
        OperationResult.Success(block())
    } catch (_: SQLiteException) {
        OperationResult.Failure(OperationError.Storage)
    }
}
