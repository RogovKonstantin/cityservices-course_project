package ru.course.cityservices.ui.screen

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.course.cityservices.analytic.AnalyticsTracker
import ru.course.cityservices.core.SessionCoordinator
import ru.course.cityservices.core.SessionState
import ru.course.cityservices.core.SyncState
import ru.course.cityservices.domain.CatalogRepository
import ru.course.cityservices.domain.CityService
import ru.course.cityservices.domain.OperationError
import ru.course.cityservices.domain.OperationResult
import ru.course.cityservices.domain.RequestStatus
import ru.course.cityservices.domain.RequestsRepository
import ru.course.cityservices.domain.ServiceRequest
import ru.course.cityservices.domain.Submission

internal fun OperationError.message(): String = when (this) {
    is OperationError.Validation -> message
    is OperationError.Authorization -> message
    OperationError.Transport -> "Сервис недоступен. Попробуйте позже."
    OperationError.Storage -> "Не удалось выполнить операцию с локальным хранилищем."
    OperationError.InvalidData -> "Сервис вернул некорректные данные."
}

// Retains the active session's screen models across Activity recreation.
class SessionScreenModels(sessions: SessionCoordinator) : ViewModel() {
    private var currentId: String? = null
    private var owner = newOwner()

    init {
        viewModelScope.launch {
            sessions.session.collect { state ->
                if ((state as? SessionState.SignedIn)?.id != currentId) clearModels()
            }
        }
    }

    fun forSession(id: String): ViewModelStoreOwner {
        if (id != currentId) {
            clearModels()
            currentId = id
        }
        return owner
    }

    override fun onCleared() = clearModels()

    private fun clearModels() {
        owner.viewModelStore.clear()
        owner = newOwner()
        currentId = null
    }

    private fun newOwner() = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }
}

data class LoginUiState(val loading: Boolean = false, val error: String? = null)

class LoginViewModel(private val sessions: SessionCoordinator) : ViewModel() {
    private val current = MutableStateFlow(LoginUiState())
    val state = current.asStateFlow()

    fun login(username: String, password: String) {
        if (current.value.loading) return
        if (username.isBlank() || password.isBlank()) {
            current.value = LoginUiState(error = "Заполните имя пользователя и пароль")
            return
        }
        current.value = LoginUiState(loading = true)
        viewModelScope.launch {
            val result = sessions.login(username, password)
            current.value = LoginUiState(error = (result as? OperationResult.Failure)?.error?.message())
        }
    }
}

data class CatalogUiState(
    val services: List<CityService> = emptyList(),
    val loading: Boolean = true,
    val unread: Int = 0,
    val error: String? = null,
)

class ServicesViewModel(
    private val catalog: CatalogRepository,
    private val analytics: AnalyticsTracker,
    sessions: SessionCoordinator,
) : ViewModel() {
    private val current = MutableStateFlow(CatalogUiState())
    val state = combine(current, sessions.notifications) { catalogState, notifications ->
        catalogState.copy(unread = notifications.count { !it.isRead })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), current.value)

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            current.update { it.copy(loading = true, error = null) }
            when (val result = catalog.load()) {
                is OperationResult.Success -> {
                    current.value = CatalogUiState(result.value, loading = false)
                    analytics.track("catalog_loaded", mapOf("count" to result.value.size.toString()))
                }
                is OperationResult.Failure ->
                    current.update { it.copy(loading = false, error = result.error.message()) }
            }
        }
    }

    fun serviceOpened(id: Long) {
        analytics.track("service_opened", mapOf("id" to id.toString()))
    }
}

data class SubmissionUiState(
    val sending: Boolean = false,
    val result: Submission? = null,
    val error: String? = null,
)

class ServiceDetailViewModel(
    private val sessions: SessionCoordinator,
    private val sessionId: String,
) : ViewModel() {
    private val current = MutableStateFlow(SubmissionUiState())
    val state = current.asStateFlow()

    fun open() {
        current.value = SubmissionUiState()
    }

    fun submit(serviceId: Long, comment: String, address: String) {
        if (current.value.sending || current.value.result != null) return
        current.value = SubmissionUiState(sending = true)
        viewModelScope.launch {
            current.value = when (val result = sessions.submit(sessionId, serviceId, comment, address)) {
                is OperationResult.Success -> SubmissionUiState(result = result.value)
                is OperationResult.Failure -> SubmissionUiState(error = result.error.message())
            }
        }
    }
}

data class RequestsUiState(
    val visible: List<ServiceRequest> = emptyList(),
    val filter: RequestStatus? = null,
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val readError: String? = null,
    val syncError: String? = null,
)

class RequestsViewModel(
    requests: RequestsRepository,
    private val sessions: SessionCoordinator,
    private val session: SessionState.SignedIn,
) : ViewModel() {
    private val filter = MutableStateFlow<RequestStatus?>(null)
    private val cache = requests.observe(session.user.userId)
    val state = combine(cache, filter, sessions.syncState, ::screenState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RequestsUiState())

    fun select(status: RequestStatus?) {
        filter.value = status
    }

    fun refresh() = sessions.refresh(session.id)

    private fun screenState(
        stored: OperationResult<List<ServiceRequest>>,
        selected: RequestStatus?,
        sync: SyncState,
    ): RequestsUiState {
        val requests = (stored as? OperationResult.Success)?.value.orEmpty()
        return RequestsUiState(
            visible = requests.filter { selected == null || it.status == selected },
            filter = selected,
            loading = sync.running && requests.isEmpty(),
            refreshing = sync.running,
            readError = (stored as? OperationResult.Failure)?.error?.message(),
            syncError = sync.error?.message(),
        )
    }
}
