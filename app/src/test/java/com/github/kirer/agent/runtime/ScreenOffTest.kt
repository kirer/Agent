package com.github.kirer.agent.runtime

import android.content.Intent
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class ScreenOffTest {
    @Test fun onlyScreenOffBroadcastStopsWork() {
        assertTrue(isScreenOff(Intent.ACTION_SCREEN_OFF))
        assertFalse(isScreenOff(Intent.ACTION_SCREEN_ON))
        assertFalse(isScreenOff(Intent.ACTION_USER_PRESENT))
        assertFalse(isScreenOff(null))
    }

    @Test fun screenOffStopsWorkAndReleasesListener() = runBlocking {
        var stop: () -> Unit = {}
        var listening = false
        var cleaned = false
        try {
            withTimeout(1500) {
                whileScreenOn<Unit>({ callback ->
                    stop = callback
                    listening = true
                    return@whileScreenOn { listening = false }
                }) {
                    try {
                        stop()
                        awaitCancellation()
                    } finally {
                        cleaned = true
                    }
                }
            }
            fail("Task continued")
        } catch (e: ScreenOff) {
            assertEquals("屏幕已关闭，任务已自动结束。", e.message)
        }
        assertTrue(cleaned)
        assertFalse(listening)
    }

    @Test fun alreadyOffPreventsExecution() = runBlocking {
        try {
            whileScreenOn<Unit>({ stop ->
                stop()
                return@whileScreenOn {}
            }) { fail("Started while screen was off") }
            fail("Expected screen-off cancellation")
        } catch (_: ScreenOff) {
            Unit
        }
    }

    @Test fun normalCompletionDetachesListener() = runBlocking {
        var detached = false
        assertEquals("done", whileScreenOn({ { detached = true } }) { "done" })
        assertTrue(detached)
    }
}
