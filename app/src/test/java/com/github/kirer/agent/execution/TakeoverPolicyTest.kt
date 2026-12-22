package com.github.kirer.agent.execution

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TakeoverPolicyTest {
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
