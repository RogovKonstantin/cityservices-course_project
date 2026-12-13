package ru.course.cityservices.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ru.course.cityservices.analytic.AnalyticsTracker
import ru.course.cityservices.domain.OperationError
import ru.course.cityservices.domain.OperationResult
import ru.course.cityservices.domain.RefreshRequestsUseCase
import ru.course.cityservices.domain.SessionData
import ru.course.cityservices.domain.SessionRepository
import ru.course.cityservices.domain.Submission
import ru.course.cityservices.domain.SubmitRequestUseCase
import java.util.UUID
import kotlin.time.Duration.Companion.seconds

sealed interface SessionState {
    data object Starting : SessionState
    data class SignedOut(val restoreError: OperationError? = null) : SessionState
    data class SignedIn(val id: String, val user: SessionData, val logoutError: OperationError?) : SessionState
    data object SigningOut : SessionState
}

data class SyncState(val running: Boolean = false, val error: OperationError? = null)

// Called on Main. One scope owns every send and synchronization of an active session.
class SessionCoordinator(
    private val appScope: CoroutineScope,
    private val sessions: SessionRepository,
    private val submitRequest: SubmitRequestUseCase,
    private val refreshRequests: RefreshRequestsUseCase,
    private val notificationStore: NotificationStore,
    private val analytics: AnalyticsTracker,
) {
    private class ActiveSession(val id: String, val user: SessionData, parent: CoroutineScope) {
        val job = SupervisorJob(parent.coroutineContext[Job])
        val scope = CoroutineScope(parent.coroutineContext + job)
        val requests = Mutex()
    }

    private val transitions = Mutex()
    private var active: ActiveSession? = null
    private val state = MutableStateFlow<SessionState>(SessionState.Starting)
    val session = state.asStateFlow()
    private val synchronization = MutableStateFlow(SyncState())
    val syncState = synchronization.asStateFlow()
    val notifications = notificationStore.notifications

    init {
        appScope.launch {
            transitions.withLock {
                when (val restored = sessions.restore()) {
                    is OperationResult.Success -> {
                        val user = restored.value
                        if (user == null) state.value = SessionState.SignedOut() else start(user)
                    }
                    is OperationResult.Failure -> state.value = SessionState.SignedOut(restored.error)
                }
            }
        }
    }

    suspend fun login(username: String, password: String): OperationResult<SessionData> =
        appScope.async {
            transitions.withLock {
                if (state.value !is SessionState.SignedOut) return@withLock inactiveSession()
                val result = sessions.login(username.trim(), password)
                when (result) {
                    is OperationResult.Success -> {
                        start(result.value)
                        analytics.track("login_success", mapOf("user" to result.value.username))
                    }
                    is OperationResult.Failure -> {
                        val event = if (result.error is OperationError.Authorization) "login_failed" else "login_error"
                        analytics.track(event)
                    }
                }
                result
            }
        }.await()

    fun logout(sessionId: String) {
        appScope.launch {
            transitions.withLock {
                val current = active?.takeIf { it.id == sessionId } ?: return@withLock
                active = null
                state.value = SessionState.SigningOut
                current.job.cancelAndJoin()
                notificationStore.clear()
                synchronization.value = SyncState()

                when (val result = sessions.logout()) {
                    is OperationResult.Success -> {
                        state.value = SessionState.SignedOut()
                        analytics.track("logout")
                    }
                    is OperationResult.Failure -> start(current.user, logoutError = result.error)
                }
            }
        }
    }

    suspend fun submit(
        sessionId: String, serviceId: Long, comment: String, address: String,
    ): OperationResult<Submission> {
        val current = active?.takeIf { it.id == sessionId } ?: return inactiveSession()
        return current.scope.async {
            val result = current.requests.withLock { submitRequest(current.user.userId, serviceId, comment, address) }
            if (result is OperationResult.Success) {
                when (result.value) {
                    Submission.Confirmed -> analytics.track("request_created", mapOf("serviceId" to serviceId.toString()))
                    is Submission.Queued -> analytics.track("request_saved_locally")
                }
            }
            result
        }.await()
    }

    fun refresh(sessionId: String) {
        val current = active?.takeIf { it.id == sessionId } ?: return
        if (!synchronization.value.running) current.scope.launch { synchronize(current) }
    }

    fun markRead(sessionId: String, notificationId: Long) {
        if (active?.id == sessionId) notificationStore.markRead(notificationId)
    }

    private fun start(user: SessionData, logoutError: OperationError? = null) {
        val current = ActiveSession(UUID.randomUUID().toString(), user, appScope)
        active = current
        state.value = SessionState.SignedIn(current.id, user, logoutError)
        current.scope.launch {
            while (true) {
                synchronize(current)
                delay(30.seconds)
            }
        }
    }

    private suspend fun synchronize(current: ActiveSession) {
        if (synchronization.value.running) return
        synchronization.value = SyncState(running = true)
        try {
            val result = current.requests.withLock {
                refreshRequests(current.user.userId) { change ->
                    if (active === current) {
                        notificationStore.add(change)
                        analytics.track("request_status_changed", mapOf("requestId" to change.serverId.toString()))
                    }
                }
            }
            currentCoroutineContext().ensureActive()
            if (active === current) {
                synchronization.value = SyncState(error = (result as? OperationResult.Failure)?.error)
            }
        } finally {
            if (active === current && synchronization.value.running) {
                synchronization.value = SyncState()
            }
        }
    }

    private fun inactiveSession() =
        OperationResult.Failure(OperationError.Authorization("Сессия завершена. Войдите снова."))
}
