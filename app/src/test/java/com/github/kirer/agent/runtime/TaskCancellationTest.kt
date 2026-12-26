package com.github.kirer.agent.runtime

import com.github.kirer.agent.domain.TaskStatus
import com.github.kirer.agent.execution.ScreenControl
import com.github.kirer.agent.orchestrator.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class TaskCancellationTest {
    @Test fun closedDisplayCancelsRunningParentThroughGraph() = runBlocking {
        val control = ScreenControl()
        val step = Step("读取", "SCREEN", "", "", JSONObject(), "app", emptyList())
        var status = TaskStatus.RUNNING
        try {
            runScreenTask({ {} }, { id, from, to, summary ->
                assertEquals("parent", id)
                assertEquals(setOf(TaskStatus.RUNNING), from)
                assertFalse(summary.contains("Display closed"))
                status = to
                true
            }, "parent") {
                TaskIdleTimeout { 0L }.run {
                    GraphRunner().run(Plan(listOf(step))) { _, _, _ ->
                        control.close()
                        control.begin()
                        Outcome("unexpected", true)
                    }
                }
            }
            fail("Cancellation was swallowed")
        } catch (e: CancellationException) {
            assertEquals("Display closed", e.message)
        }
        assertEquals(TaskStatus.CANCELLED, status)
    }

    @Test fun screenOffKeepsItsCancellationSummary() = runBlocking {
        var summary: String? = null
        try {
            runScreenTask({ stop -> stop(); {} }, { _, _, status, text ->
                assertEquals(TaskStatus.CANCELLED, status)
                summary = text
                true
            }, "parent") { fail("Started while screen was off") }
            fail("Expected screen-off cancellation")
        } catch (e: ScreenOff) {
            assertEquals(e.message, summary)
        }
    }

    @Test fun pausedJobCannotCancelResumedRun() = runBlocking {
        var transitions = 0
        val job = launch {
            runScreenTask({ {} }, { _, _, _, _ -> transitions++; true }, "parent") {
                cancel()
                awaitCancellation()
            }
        }
        job.join()
        assertTrue(job.isCancelled)
        assertEquals(0, transitions)
    }
}
