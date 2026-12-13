package ru.course.cityservices.analytic

import kotlinx.coroutines.CancellationException

fun interface EventSink {
    fun write(event: String, params: Map<String, String>)
}

class AnalyticsTracker(private val sink: EventSink) {
    private val buffer = ArrayDeque<Pair<String, Long>>()

    @Synchronized
    fun track(event: String, params: Map<String, String> = emptyMap()) {
        try {
            sink.write(event, params)
            if (buffer.size == 100) buffer.removeFirst()
            buffer.addLast(event to System.currentTimeMillis())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            // Diagnostics must not change the result of a user operation.
        }
    }

    @Synchronized
    fun recentEvents(): List<Pair<String, Long>> = buffer.toList()
}
