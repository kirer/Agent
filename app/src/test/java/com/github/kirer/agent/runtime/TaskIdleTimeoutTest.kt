package com.github.kirer.agent.runtime

import com.github.kirer.agent.execution.ScreenControl
import com.github.kirer.agent.policy.ApprovalSource
import com.github.kirer.agent.policy.DisplayClicks
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class TaskIdleTimeoutTest {
    @Test fun manualControlSharesTaskClockAndRestartsIdleOnHandBack() = runBlocking {
        var now = 0L
        val idle = TaskIdleTimeout { now }
        assertEquals(true, idle.run {
            val control = ScreenControl(currentCoroutineContext()[TaskIdleTimeout])
            try {
                control.take()
                now = 181000
                assertTrue(control.send { currentCoroutineContext()[TaskIdleTimeout] === idle })
                control.handBack()
                now += 179999
                assertEquals(1L, idle.remaining())
                true
            } finally {
                control.close()
            }
        })
    }

    @Test fun approvalInFourthMinuteStillLeavesFullIdleWindow() = runBlocking {
        var now = 0L
        val idle = TaskIdleTimeout { now }
        val clicks = DisplayClicks()
        assertEquals(true, idle.run {
            clicks.await("step", System.currentTimeMillis() + 300000) {
                now = 220000
                assertTrue(clicks.decide("step", true, ApprovalSource.UI_CARD))
            }.also { assertEquals(180000L, idle.remaining()) }
        })
    }

    @Test fun closingManualDisplayReleasesOnlyItsOwnWaitAndCannotReviveExpiredTask() = runBlocking {
        var now = 0L
        val idle = TaskIdleTimeout { now }
        val control = ScreenControl(idle)
        control.take()
        idle.beginHumanWait()
        control.close()
        control.close()
        now = 200000
        assertTrue(idle.remaining() > 0)
        idle.endHumanWait()
        now += 180000
        idle.beginHumanWait()
        idle.endHumanWait()
        assertEquals(0L, idle.remaining())
    }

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
