package ru.course.cityservices.network

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

class FakeApiTest {
    @Test
    fun catalogContainsEightServices() = runTest {
        assertEquals(8, FakeApi().getServices().size)
    }

    @Test
    fun retryAfterLostResponseAndRestartReturnsExistingRequest() = runTest {
        val journal = MemoryJournal()
        val api = FakeApi(journal)
        repeat(4) { api.createRequest(command("request-$it")) }

        val retry = command("same-request")
        try {
            api.createRequest(retry)
            throw AssertionError("Expected the fifth call to lose its response")
        } catch (_: IOException) {
            // The server accepted the request before losing the response.
        }

        val restarted = FakeApi(journal)
        val accepted = restarted.getRequests(1).single { it.clientRequestId == retry.clientRequestId }
        val returned = restarted.createRequest(retry)
        assertEquals(accepted.id, returned.id)
        assertEquals(1, restarted.getRequests(1).count { it.clientRequestId == retry.clientRequestId })
    }

    private fun command(key: String) = CreateRequestDto(key, 1, 1, "Тестовое обращение", "ул. Ленина, 12")

    private class MemoryJournal : DemoRequestJournal {
        private var entries: List<RequestDto>? = null
        override fun load() = entries
        override fun save(requests: List<RequestDto>) {
            entries = requests
        }
    }
}
