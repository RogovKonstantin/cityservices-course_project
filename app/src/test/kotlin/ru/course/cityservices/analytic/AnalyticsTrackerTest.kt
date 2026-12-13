package ru.course.cityservices.analytic

import org.junit.Assert.assertEquals
import org.junit.Test

class AnalyticsTrackerTest {
    @Test
    fun recordsEventWithoutAndroidLog() {
        val tracker = AnalyticsTracker { _, _ -> }
        tracker.track("request_created")
        assertEquals(listOf("request_created"), tracker.recentEvents().map { it.first })
    }

    @Test
    fun failingSinkDoesNotInterruptCaller() {
        val tracker = AnalyticsTracker { event, _ ->
            if (event == "lost") error("Logging is unavailable")
        }
        tracker.track("lost")
        tracker.track("next")
        assertEquals(listOf("next"), tracker.recentEvents().map { it.first })
    }
}
