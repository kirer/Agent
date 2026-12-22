package com.github.kirer.agent.execution

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EchoWindowTrackerTest {
    @Test
    fun matchingWindowEventIsEchoAndOtherEventIsUserIntervention() {
        val tracker = EchoWindowTracker(echoWindowMillis = 1_500)
        tracker.register("a1", targetWindowId = 10, expectedEventTypes = setOf(1, 2), now = 1_000)
        assertEquals(
            EchoDecision.ECHO,
            tracker.onEvent(ObservedAccessibilityEvent(type = 1, windowId = 10, timestamp = 1_100)),
        )
        assertFalse(tracker.isInterrupted("a1"))
        assertEquals(
            EchoDecision.USER_INTERVENTION,
            tracker.onEvent(ObservedAccessibilityEvent(type = 1, windowId = 11, timestamp = 1_200)),
        )
        assertTrue(tracker.isInterrupted("a1"))
    }

    @Test
    fun expiredWindowEventIsIgnored() {
        val tracker = EchoWindowTracker(echoWindowMillis = 100)
        tracker.register("a2", 10, setOf(1), now = 1_000)
        assertEquals(
            EchoDecision.IGNORED,
            tracker.onEvent(ObservedAccessibilityEvent(1, 10, 1_200)),
        )
    }
}
