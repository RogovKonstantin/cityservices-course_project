package ru.course.cityservices.data

import ru.course.cityservices.domain.OperationError
import ru.course.cityservices.domain.OperationResult
import ru.course.cityservices.domain.SessionData
import ru.course.cityservices.domain.SessionRepository
import ru.course.cityservices.network.CityApi
import ru.course.cityservices.storage.SessionStore
import java.io.IOException

class SessionDataRepository(private val api: CityApi, private val store: SessionStore) : SessionRepository {
    override suspend fun login(username: String, password: String): OperationResult<SessionData> {
        val response = try {
            api.login(username, password)
        } catch (_: IOException) {
            return OperationResult.Failure(OperationError.Transport)
        }
        if (response.unavailable) return OperationResult.Failure(OperationError.Transport)
        if (!response.success) {
            return OperationResult.Failure(
                OperationError.Authorization(response.error ?: "Не удалось выполнить вход")
            )
        }
        if (response.userId <= 0) return OperationResult.Failure(OperationError.InvalidData)
        return accessStore {
            store.save(username, response.userId, response.displayName)
            SessionData(username, response.userId, response.displayName)
        }
    }

    override suspend fun restore(): OperationResult<SessionData?> = accessStore { store.load() }

    override suspend fun logout(): OperationResult<Unit> = accessStore { store.clear() }

    private suspend fun <T> accessStore(block: suspend () -> T): OperationResult<T> = try {
        OperationResult.Success(block())
    } catch (_: IOException) {
        OperationResult.Failure(OperationError.Storage)
    }
}
