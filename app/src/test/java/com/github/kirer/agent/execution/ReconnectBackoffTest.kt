package com.github.kirer.agent.execution

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReconnectBackoffTest {
    private val backoff = ReconnectBackoff()

    @Test fun stopsAfterFiveRetriesUntilHealthy() {
        assertEquals(listOf(500L, 1000L, 2000L, 4000L, 8000L), List(5) { backoff.onDisconnect(0) })
        assertNull(backoff.onDisconnect(1))
        assertNull(backoff.onDisconnect(20_000))
        backoff.onConnected(21_000)
        assertEquals(500L, backoff.onDisconnect(31_000))
    }

    @Test fun duplicateConnectedEventsDoNotRestartHealthyWindow() {
        backoff.onDisconnect(0)
        backoff.onConnected(500)
        backoff.onConnected(5_000)
        assertFalse(backoff.checkHealthyReset(10_499))
        assertTrue(backoff.checkHealthyReset(10_500))
        assertFalse(backoff.checkHealthyReset(10_501))
        assertEquals(500L, backoff.onDisconnect(10_502))
    }

    @Test fun shortHealthyIntervalsNeverAccumulate() {
        backoff.onDisconnect(0)
        backoff.onConnected(500)
        backoff.onDisconnectedTransient()
        backoff.onConnected(8_000)
        assertEquals(1000L, backoff.onDisconnect(17_999))
        backoff.onConnected(19_000)
        assertEquals(2000L, backoff.onDisconnect(20_000))
    }
}
