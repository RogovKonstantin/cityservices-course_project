package ru.course.cityservices.domain

import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.course.cityservices.domain.OperationResult.Failure
import ru.course.cityservices.domain.OperationResult.Success

class SubmitRequestUseCaseTest {
    @Test
    fun blankAddressStopsBeforeStorageAndNetwork() = runTest {
        val repository = RecordingRequests()
        val result = SubmitRequestUseCase(repository)(1, 1, "Достаточный комментарий", " ")
        assertEquals(Failure(OperationError.Validation("Адрес не заполнен")), result)
        assertTrue(repository.saved.isEmpty())
        assertTrue(repository.sent.isEmpty())
    }

    @Test
    fun transportFailureLeavesOnlyTheOriginalDraft() = runTest {
        val repository = RecordingRequests()
        val result = SubmitRequestUseCase(repository)(1, 1, "Достаточный комментарий", "ул. Ленина, 12")
        assertEquals(Success(Submission.Queued(OperationError.Transport)), result)
        assertEquals(DeliveryState.PENDING, repository.saved.single().delivery)
        assertEquals(repository.saved, repository.sent)
    }

    private class RecordingRequests : RequestsRepository {
        val saved = mutableListOf<ServiceRequest>()
        val sent = mutableListOf<ServiceRequest>()
        override fun observe(userId: Long) = flowOf(Success(saved.toList()))
        override suspend fun pending(userId: Long) = Success(saved.toList())
        override suspend fun refresh(userId: Long) = Success(emptyList<StatusChange>())
        override suspend fun saveDraft(request: ServiceRequest): Success<Unit> {
            saved.add(request)
            return Success(Unit)
        }
        override suspend fun send(request: ServiceRequest): Failure {
            sent.add(request)
            return Failure(OperationError.Transport)
        }
    }
}
