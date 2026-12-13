package ru.course.cityservices.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ru.course.cityservices.domain.RequestStatus
import java.io.IOException
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds

interface DemoRequestJournal {
    fun load(): List<RequestDto>?
    fun save(requests: List<RequestDto>)
}

// Счётчик вызовов общий для всех операций демонстрационного сервера.
class FakeApi(private val journal: DemoRequestJournal? = null) : CityApi {
    private val mutex = Mutex()
    private var calls = 0

    private data class DemoUser(val id: Long, val displayName: String, val password: String)

    private val users = mapOf(
        "RUT" to DemoUser(id = 1L, displayName = "RUT MIIT", password = "RUT"),
    )

    private val services = listOf(
        ServiceDto(
            id = 1L,
            title = "Уборка снега",
            description = "Сообщить о необходимости расчистки снега.",
            category = "Дороги"
        ),
        ServiceDto(
            id = 2L,
            title = "Освещение",
            description = "Сообщить о неисправном уличном фонаре.",
            category = "Дворы"
        ),
        ServiceDto(
            id = 3L,
            title = "Дорожное покрытие",
            description = "Сообщить о ямах и повреждениях дороги.",
            category = "Дороги"
        ),
        ServiceDto(
            id = 4L,
            title = "Вывоз мусора",
            description = "Сообщить о переполненном контейнере.",
            category = "Дворы"
        ),
        ServiceDto(
            id = 5L,
            title = "Водоснабжение",
            description = "Сообщить об утечке или отключении воды.",
            category = "Коммуникации"
        ),
        ServiceDto(
            id = 6L,
            title = "Благоустройство",
            description = "Предложить улучшение двора или парка.",
            category = "Дворы"
        ),
        ServiceDto(
            id = 7L,
            title = "Парковки",
            description = "Сообщить о нарушении правил парковки или разметки.",
            category = "Транспорт"
        ),
        ServiceDto(
            id = 8L,
            title = "Зелёные насаждения",
            description = "Сообщить о повреждённом дереве или клумбе.",
            category = "Дворы"
        )
    )

    private var serverRequests: List<RequestDto>? = null

    private fun requests(): List<RequestDto> =
        serverRequests ?: (journal?.load() ?: demoRequests()).also { serverRequests = it }

    private fun demoRequests(): List<RequestDto> {
        val now = Clock.System.now()
        return listOf(
            RequestDto(100001, "demo-100001", 1, 1, "В работе",
                "Пункт у дома 12 не расчищен третий день.", "ул. Ленина, 12", now - 3.days),
            RequestDto(100002, "demo-100002", 1, 2, "Выполнена",
                "Фонарь у подъезда не горит с пятницы.", "ул. Ленина, 12", now - 6.days),
            RequestDto(100003, "demo-100003", 1, 4, "Принята",
                "Контейнер во дворе переполнен.", "пр. Мира, 4", now - 1.days),
            RequestDto(100004, "demo-100004", 2, 3, "Создана",
                "Яма на выезде со двора, примерно 40 см.", "ул. Садовая, 3", now - 5.days),
        )
    }

    private fun save(requests: List<RequestDto>) {
        journal?.save(requests)
        serverRequests = requests
    }

    override suspend fun login(username: String, password: String): AuthResponse {
        delay(duration = LOGIN_DELAY.milliseconds)
        if (mutex.withLock { ++calls % 11 == 0 }) {
            return AuthResponse(
                success = false,
                userId = -1L,
                displayName = "",
                unavailable = true
            )
        }

        val user = users[username.trim()]
            ?: return AuthResponse(
                success = false,
                userId = -1L,
                displayName = "",
                error = "Неверное имя пользователя или пароль."
            )

        if (user.password != password) {
            return AuthResponse(
                success = false,
                userId = -1L,
                displayName = "",
                error = "Неверное имя пользователя или пароль."
            )
        }

        return AuthResponse(success = true, userId = user.id, displayName = user.displayName)
    }

    override suspend fun getServices(): List<ServiceDto> {
        delay(CATALOG_DELAY.milliseconds)
        if (mutex.withLock { ++calls % 7 == 0 }) throw IOException("Сеть недоступна")
        return services
    }

    override suspend fun getRequests(userId: Long): List<RequestDto> {
        delay(REQUESTS_DELAY.milliseconds)
        return withContext(Dispatchers.IO) {
            mutex.withLock {
                if (++calls % 13 == 0) throw IOException("Сеть недоступна")
                val before = requests()
                val after = before.map { if (it.userId == userId) advanceStatus(it) else it }
                if (before != after) save(after)
                after.filter { it.userId == userId }
            }
        }
    }

    override suspend fun createRequest(command: CreateRequestDto): RequestDto {
        delay(CREATE_DELAY.milliseconds)
        return withContext(Dispatchers.IO) {
            mutex.withLock {
                val call = ++calls
                val requests = requests()
                val existing = requests.firstOrNull {
                    it.userId == command.userId && it.clientRequestId == command.clientRequestId
                }
                if (existing != null) return@withLock existing

                val created = RequestDto(
                    id = maxOf(1_000_000L, requests.maxOf { it.id }) + 1,
                    clientRequestId = command.clientRequestId,
                    userId = command.userId,
                    serviceId = command.serviceId,
                    status = "Создана",
                    comment = command.comment,
                    address = command.address,
                    createdAt = Clock.System.now(),
                )
                save(requests + created)

                // Сервер сохраняет заявку до имитации потери ответа.
                if (call % 5 == 0) throw IOException("Ответ не получен")
                created
            }
        }
    }

    private fun advanceStatus(request: RequestDto): RequestDto {
        val next = RequestStatus.fromTitle(request.status).next() ?: return request
        return if (Random.nextFloat() < 0.35f) request.copy(status = next.title) else request
    }

    companion object {

        const val LOGIN_DELAY = 700L

        const val CATALOG_DELAY = 800L

        const val REQUESTS_DELAY = 600L

        const val CREATE_DELAY = 900L
    }
}
