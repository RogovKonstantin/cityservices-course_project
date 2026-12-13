package ru.course.cityservices.data

import ru.course.cityservices.domain.CatalogRepository
import ru.course.cityservices.domain.CityService
import ru.course.cityservices.domain.OperationError
import ru.course.cityservices.domain.OperationResult
import ru.course.cityservices.network.CityApi
import java.io.IOException

class CatalogDataRepository(private val api: CityApi) : CatalogRepository {
    override suspend fun load(): OperationResult<List<CityService>> = try {
        OperationResult.Success(api.getServices().map { CityService(it.id, it.title, it.description, it.category) })
    } catch (_: IOException) {
        OperationResult.Failure(OperationError.Transport)
    }
}
