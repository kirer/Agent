package com.github.kirer.agent.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PiiRedactorTest {
    @Test
    fun redactsOtpPasswordIdBankCardAndTokens() {
        val input = "验证码: 123456 密码：abc123 身份证 11010519491231002X 银行卡 6222020200112233445 " +
            "Bearer token.abc sk-abcdefghijk"
        val result = PiiRedactor.redact(input)
        assertTrue(result.redacted)
        assertTrue(result.text.contains("<OTP_REDACTED>"))
        assertTrue(result.text.contains("<PASSWORD_REDACTED>"))
        assertTrue(result.text.contains("<ID_REDACTED>"))
        assertTrue(result.text.contains("<BANK_CARD_REDACTED>"))
        assertTrue(result.text.contains("Bearer <TOKEN_REDACTED>"))
        assertTrue(result.text.contains("<TOKEN_REDACTED>"))
        assertFalse(result.text.contains("123456"))
        assertFalse(result.text.contains("6222020200112233445"))
    }

    @Test
    fun redactsCommonChineseAndEnglishVariants() {
        for (input in listOf(
            "验证码为 123456",
            "您的验证码是123456",
            "verification code: 123456",
            "密码是 example",
            "api_key=example_secret_value",
        )) {
            val result = PiiRedactor.redact(input)
            assertTrue("not redacted: $input -> ${result.text}", result.redacted)
            assertFalse(result.text.contains("123456"))
            assertFalse(result.text.contains("example_secret_value"))
        }
    }

    @Test
    fun leavesPlainTextUntouched() {
        val result = PiiRedactor.redact("帮我整理今天的会议记录")
        assertFalse(result.redacted)
        assertTrue(result.text == "帮我整理今天的会议记录")
    }
}
