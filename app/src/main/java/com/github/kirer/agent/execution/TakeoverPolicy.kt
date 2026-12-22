package com.github.kirer.agent.execution

enum class TakeoverReason {
    FLAG_SECURE,
    LOGIN,
    OTP,
    PAYMENT,
    CAPTCHA,
}

object TakeoverDecider {
    fun decide(texts: List<String>, secureWindow: Boolean): TakeoverReason? {
        if (secureWindow) return TakeoverReason.FLAG_SECURE
        val text = texts.joinToString(" ")
        return when {
            listOf("登录", "login", "sign in").any { text.contains(it, ignoreCase = true) } -> TakeoverReason.LOGIN
            listOf("验证码", "otp", "verification code").any { text.contains(it, ignoreCase = true) } -> TakeoverReason.OTP
            listOf("支付", "付款", "pay", "payment").any { text.contains(it, ignoreCase = true) } -> TakeoverReason.PAYMENT
            text.contains("captcha", ignoreCase = true) -> TakeoverReason.CAPTCHA
            else -> null
        }
    }
}

object VisionFallbackPolicy {
    fun describe(enabled: Boolean): String {
        return if (enabled) "VISION 兜底已开启，但 M4 未接入真实 VLM，结果保持未验证。"
        else "VISION 兜底不可用：节点树缺失时转人工接管。"
    }
}
