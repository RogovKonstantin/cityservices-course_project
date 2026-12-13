package ru.course.cityservices.core

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.course.cityservices.analytic.AnalyticsTracker
import ru.course.cityservices.domain.OperationResult.Failure
import ru.course.cityservices.domain.OperationResult.Success
import ru.course.cityservices.domain.RefreshRequestsUseCase
import ru.course.cityservices.domain.RequestsRepository
import ru.course.cityservices.domain.ServiceRequest
import ru.course.cityservices.domain.SessionData
import ru.course.cityservices.domain.SessionRepository
import ru.course.cityservices.domain.StatusChange
import ru.course.cityservices.domain.SubmitRequestUseCase

class SessionCoordinatorTest {
    @Test
    fun logoutCancelsRunningRefreshBeforeNewSessionForSameUser() = runTest {
        val requests = BlockingRequests()
        val coordinator = SessionCoordinator(
            backgroundScope,
            DemoSessions(),
            SubmitRequestUseCase(requests),
            RefreshRequestsUseCase(requests),
            NotificationStore(),
            AnalyticsTracker { _, _ -> },
        )
        val old = coordinator.session.first { it is SessionState.SignedIn } as SessionState.SignedIn
        requests.started.await()
        coordinator.logout(old.id)
        coordinator.session.first { it is SessionState.SignedOut }
        assertTrue(requests.cancelled.isCompleted)
        assertTrue(coordinator.notifications.value.isEmpty())

        coordinator.login("RUT", "RUT")
        val next = coordinator.session.value as SessionState.SignedIn
        assertNotEquals(old.id, next.id)
        val result = coordinator.submit(old.id, 1L, "Старый экран", "Адрес")
        assertTrue(result is Failure)
    }

    private class BlockingRequests : RequestsRepository {
        val started = CompletableDeferred<Unit>()
        val cancelled = CompletableDeferred<Unit>()
        override fun observe(userId: Long) = flowOf(Success(emptyList<ServiceRequest>()))
        override suspend fun saveDraft(request: ServiceRequest) = Success(Unit)
        override suspend fun send(request: ServiceRequest) = Success(Unit)
        override suspend fun pending(userId: Long) = Success(emptyList<ServiceRequest>())

        override suspend fun refresh(userId: Long): Success<List<StatusChange>> {
            started.complete(Unit)
            try {
                awaitCancellation()
            } finally {
                cancelled.complete(Unit)
            }
        }
    }

    private class DemoSessions : SessionRepository {
        private val user = SessionData("RUT", 1, "RUT MIIT")
        override suspend fun login(username: String, password: String) = Success(user)
        override suspend fun restore() = Success(user)
        override suspend fun logout() = Success(Unit)
    }
}
