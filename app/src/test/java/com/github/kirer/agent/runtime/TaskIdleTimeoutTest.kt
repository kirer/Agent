package com.github.kirer.agent.runtime

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class TaskIdleTimeoutTest {
    @Test fun expiresAtThreeMinutesSinceLatestOperation() {
        assertEquals(1L, idleRemainingMs(100, 180099))
        assertEquals(0L, idleRemainingMs(100, 180100))
        assertEquals(0L, idleRemainingMs(100, 180101))
        assertEquals(179999L, idleRemainingMs(180099, 180100))
    }

    @Test fun progressFromWorkerMovesDeadlineButLateProgressCannotReviveIt() = runBlocking {
        var now = 0L
        val idle = TaskIdleTimeout { now }
        kotlinx.coroutines.withContext(idle) {
            now = 179999
            recordTaskActivity()
            now = 180000
            assertEquals(179999L, idle.remaining())
            now = 359999
            recordTaskActivity()
            assertEquals(0L, idle.remaining())
        }
    }

    @Test fun completionAtDeadlineIsTooLate() = runBlocking {
        var now = 0L
        val idle = TaskIdleTimeout { now }
        assertNull(idle.run {
            now = 180000
            "late"
        })
    }

    @Test fun activeWorkerCanFinishPastOriginalDeadline() = runBlocking {
        var now = 0L
        val idle = TaskIdleTimeout { now }
        assertEquals("done", idle.run {
            now = 179999
            recordTaskActivity()
            now = 180001
            "done"
        })
    }

    @Test fun stalledExecutionIsCancelledAndCleanedUp() = runBlocking {
        var cleanedUp = false
        var now = 0L
        val idle = TaskIdleTimeout { now }
        now = 179999
        val result = withTimeout(2000) {
            idle.run<String> {
                try {
                    now = 180000
                    awaitCancellation()
                } finally {
                    cleanedUp = true
                }
            }
        }
        assertNull(result)
        assertTrue(cleanedUp)
    }
}
