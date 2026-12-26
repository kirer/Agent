package com.github.kirer.agent.execution

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TakeoverPolicyTest {
    @Test fun automaticTakeoverCompletesPendingUiRequestBeforeHandBack() = runBlocking {
        val control = ScreenControl()
        control.begin()
        val ui = async(start = CoroutineStart.UNDISPATCHED) { control.take() }
        assertFalse(ui.isCompleted)
        val cycle = async(start = CoroutineStart.UNDISPATCHED) {
            try { control.awaitTakeover(listOf("Login")) } finally { control.end() }
        }
        assertTrue(control.manual.value)
        yield()
        assertTrue("UI still busy while the cycle waits for hand-back", ui.isCompleted)
        ui.await()
        assertFalse(cycle.isCompleted)
        control.handBack()
        assertTrue(cycle.await())
        assertFalse(control.manual.value)
        assertEquals(1, control.generation)
    }

    @Test fun earlyHandBackDoesNotReplayPendingRequestOrAdmitNewInputDuringDiscard() = runBlocking {
        val control = ScreenControl()
        control.begin()
        val pending = async(start = CoroutineStart.UNDISPATCHED) { control.take() }
        val discard = async(start = CoroutineStart.UNDISPATCHED) {
            control.awaitTakeover(listOf("Login"))
        }
        control.handBack()
        pending.await()
        assertFalse(control.manual.value)
        val next = async(start = CoroutineStart.UNDISPATCHED) { control.take() }
        assertFalse(next.isCompleted)
        assertTrue(discard.await())
        control.end()
        next.await()
        assertTrue(control.manual.value)
        control.handBack()
        assertEquals(2, control.generation)
    }

    @Test fun sensitiveFramesWaitForHandBackAndMustBeDiscarded() = runBlocking {
        val control = ScreenControl()
        for (labels in listOf(listOf("Login"), listOf("确认订单"), listOf("请输入验证码"), listOf("确认支付"), emptyList())) {
            control.begin()
            try {
                val discard = async(start = CoroutineStart.UNDISPATCHED) {
                    control.awaitTakeover(labels, secureWindow = labels.isEmpty())
                }
                assertTrue(control.manual.value)
                assertTrue(control.help.value.isNotBlank())
                assertFalse(discard.isCompleted)
                control.handBack()
                assertTrue(discard.await())
                assertFalse(control.manual.value)
            } finally { control.end() }
        }
        assertEquals(5, control.generation)
        assertFalse(control.awaitTakeover(listOf("普通消息")))
    }

    @Test fun closingDuringAutomaticTakeoverReleasesTheWaitingCycle() = runBlocking {
        val control = ScreenControl()
        val cycle = async(start = CoroutineStart.UNDISPATCHED) {
            control.begin()
            try { control.awaitTakeover(listOf("Login")) } finally { control.end() }
        }
        assertTrue(control.manual.value)
        control.close()
        assertTrue(cycle.await())
        assertFalse(control.manual.value)
        assertFalse(control.send { true })
    }

    @Test fun secureFlagMustBelongToVisibleWindowOnTargetDisplay() {
        val snapshot = """
            mDisplayId=0 rootTaskId=1
              fl=SECURE
            isVisible=true
            mDisplayId=12 rootTaskId=2
              fl=NOT_FOCUSABLE SECURE HARDWARE_ACCELERATED
            isVisible=false
            mDisplayId=12 rootTaskId=3
              fl=NOT_SECURE
            isVisible=true
            mDisplayId=123 rootTaskId=4
              fl=SECURE
            isVisible=true
        """.trimIndent()
        assertFalse(SecureWindow.visible(snapshot, 12))
        assertTrue(SecureWindow.visible(snapshot, 123))
        assertTrue(SecureWindow.visible(snapshot.replace("isVisible=false", "isVisible=true"), 12))
    }

    @Test
    fun secureWindowAndSensitiveTextRequireTakeover() {
        assertEquals(TakeoverReason.FLAG_SECURE, TakeoverDecider.decide(emptyList(), secureWindow = true))
        assertEquals(TakeoverReason.LOGIN, TakeoverDecider.decide(listOf("请登录账号"), false))
        assertEquals(TakeoverReason.OTP, TakeoverDecider.decide(listOf("请输入验证码"), false))
        assertEquals(TakeoverReason.PAYMENT, TakeoverDecider.decide(listOf("确认支付"), false))
        assertEquals(null, TakeoverDecider.decide(listOf("普通消息"), false))
        assertTrue(VisionFallbackPolicy.describe(false).contains("不可用"))
    }
}
