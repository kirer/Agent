package com.github.kirer.agent.execution

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One lock covers a whole observe/act cycle, never just the final click. */
class ScreenControl {
    private val gate = Mutex()
    private val user = Any()
    private val input = Mutex()
    val help = MutableStateFlow("")
    val manual = MutableStateFlow(false)
    var generation = 0
        private set
    private var closed = false

    suspend fun take() {
        if (manual.value) return
        gate.lock(user)
        synchronized(this) {
            if (closed) gate.unlock(user) else manual.value = true
        }
    }

    // Called inside begin/end. Keep the cycle lock until the caller discards this frame.
    internal suspend fun awaitTakeover(texts: List<String>, secureWindow: Boolean = false): Boolean {
        val reason = TakeoverDecider.decide(texts, secureWindow) ?: return false
        synchronized(this) {
            if (closed) throw kotlinx.coroutines.CancellationException("Display closed")
            help.value = when (reason) {
                TakeoverReason.FLAG_SECURE -> "受保护窗口，请手动处理"
                TakeoverReason.LOGIN -> "应用提示登录"
                TakeoverReason.OTP, TakeoverReason.CAPTCHA -> "应用需要本人验证"
                TakeoverReason.PAYMENT -> "应用显示支付提示"
            }
            manual.value = true
        }
        manual.first { !it }
        return true
    }

    suspend fun handBack() = input.withLock {
        synchronized(this) {
            if (manual.value) {
                help.value = ""
                generation++
                manual.value = false
                if (gate.holdsLock(user)) gate.unlock(user)
            }
        }
    }

    suspend fun send(action: suspend () -> Boolean) = input.withLock { manual.value && action() }

    suspend fun begin() {
        gate.lock()
        if (closed) {
            gate.unlock()
            throw kotlinx.coroutines.CancellationException("Display closed")
        }
    }
    fun end() = gate.unlock()

    @Synchronized fun close() {
        closed = true
        help.value = ""
        if (manual.value) {
            manual.value = false
            if (gate.holdsLock(user)) gate.unlock(user)
        }
    }
}
