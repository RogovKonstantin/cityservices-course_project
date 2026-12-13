package ru.course.cityservices.domain

import java.util.UUID
import kotlin.time.Clock
import ru.course.cityservices.domain.OperationResult.Failure
import ru.course.cityservices.domain.OperationResult.Success

class SubmitRequestUseCase(private val requests: RequestsRepository) {
    suspend operator fun invoke(
        userId: Long,
        serviceId: Long,
        comment: String,
        address: String,
    ): OperationResult<Submission> {
        val validation = RequestValidator.validate(comment.trim(), address.trim())
        if (validation.isNotEmpty()) {
            return Failure(OperationError.Validation(validation.joinToString("\n")))
        }

        val draft = ServiceRequest(
            clientRequestId = UUID.randomUUID().toString(),
            serverId = null,
            userId = userId,
            serviceId = serviceId,
            comment = comment.trim(),
            address = address.trim(),
            createdAt = Clock.System.now(),
            status = RequestStatus.CREATED,
            delivery = DeliveryState.PENDING,
        )
        val saved = requests.saveDraft(draft)
        if (saved is Failure) return saved

        return when (val sent = requests.send(draft)) {
            is Success -> Success(Submission.Confirmed)
            is Failure -> Success(Submission.Queued(sent.error))
        }
    }
}

class RefreshRequestsUseCase(private val requests: RequestsRepository) {
    suspend operator fun invoke(userId: Long, onChange: (StatusChange) -> Unit): OperationResult<Unit> {
        // Read first: an earlier send may have reached the server despite a lost response.
        when (val refreshed = requests.refresh(userId)) {
            is Failure -> return refreshed
            is Success -> refreshed.value.forEach(onChange)
        }
        val pending = when (val result = requests.pending(userId)) {
            is Failure -> return result
            is Success -> result.value
        }
        var firstFailure: Failure? = null
        for (draft in pending) {
            val sent = requests.send(draft)
            if (sent is Failure && firstFailure == null) firstFailure = sent
        }
        return firstFailure ?: Success(Unit)
    }
}
