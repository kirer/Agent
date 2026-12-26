package com.github.kirer.agent.execution

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One lock covers a whole observe/act cycle, never just the final click. */
class ScreenControl {
    private val gate = Mutex()
    // Non-null until end(), even while the current frame is paused for hand-back.
    private var cycle: CompletableDeferred<Unit>? = null
    private val input = Mutex()
    val help = MutableStateFlow("")
    val manual = MutableStateFlow(false)
    var generation = 0
        private set
    private var closed = false

    suspend fun take() {
        val requestedAt = synchronized(this) { generation }
        while (true) {
            val running = synchronized(this) {
                if (closed || manual.value || generation != requestedAt) return
                cycle ?: run {
                    enterManual()
                    return
                }
            }
            running.await()
        }
    }

    // A pending take can finish as soon as the cycle itself requests human input.
    private fun enterManual() {
        manual.value = true
        cycle?.complete(Unit)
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
            enterManual()
        }
        manual.first { !it }
        return true
    }

    suspend fun handBack() = input.withLock {
        synchronized(this) {
            if (manual.value) {
                help.value = ""
                generation++
                // A new request must wait for the paused frame to be discarded.
                if (cycle != null) cycle = CompletableDeferred()
                manual.value = false
            }
        }
    }

    suspend fun send(action: suspend () -> Boolean) = input.withLock { manual.value && action() }

    suspend fun begin() {
        gate.lock()
        try {
            while (true) {
                synchronized(this) {
                    if (closed) throw kotlinx.coroutines.CancellationException("Display closed")
                    if (!manual.value) {
                        cycle = CompletableDeferred()
                        return
                    }
                }
                manual.first { !it }
            }
        } catch (failure: Throwable) {
            gate.unlock()
            throw failure
        }
    }

    fun end() {
        synchronized(this) {
            val finished = cycle
            cycle = null
            finished?.complete(Unit)
        }
        gate.unlock()
    }

    @Synchronized fun close() {
        closed = true
        help.value = ""
        manual.value = false
        cycle?.complete(Unit)
    }
}
