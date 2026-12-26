package com.github.kirer.agent.execution

import com.github.kirer.agent.runtime.ScreenRoute
import com.github.kirer.agent.runtime.TaskIdleTimeout
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One lock covers a whole observe/act cycle, never just the final click. */
class ScreenControl internal constructor(
    private val idle: TaskIdleTimeout? = null,
    private val task: Job? = null,
) {
    private val gate = Mutex()
    // Non-null until end(), even while the current frame is paused for hand-back.
    private var cycle: CompletableDeferred<Unit>? = null
    private val input = Mutex()
    private val gestures = CoroutineScope(SupervisorJob(task) + Dispatchers.IO + (idle ?: EmptyCoroutineContext))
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
        if (!manual.value) idle?.beginHumanWait()
        manual.value = true
        cycle?.complete(Unit)
    }

    // Called inside begin/end. Keep the cycle lock until the caller discards this frame.
    internal suspend fun awaitTakeover(
        texts: List<String>, secureWindow: Boolean = false, sensitiveForm: Boolean = false,
    ): Boolean {
        val reason = TakeoverDecider.decide(texts, secureWindow)
        if (reason == null && !sensitiveForm && ScreenRoute.safe(texts)) return false
        synchronized(this) {
            if (closed) throw kotlinx.coroutines.CancellationException("Display closed")
            help.value = when (reason) {
                null -> "页面含敏感操作，请手动处理"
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
                idle?.endHumanWait()
                manual.value = false
            }
        }
    }

    // Task details only awaits the result. The task's display owns the pending card.
    suspend fun send(action: suspend () -> Boolean): Boolean {
        // Reserve input before dispatch so handBack cannot overtake this gesture.
        if (!manual.value || !input.tryLock()) return false
        val gesture = gestures.async {
            (manual.value && action()).also { if (it) idle?.record() }
        }
        // Also release if the display closes before the IO coroutine starts.
        gesture.invokeOnCompletion { input.unlock() }
        return gesture.await()
    }

    internal fun dispatchGesture(interactive: () -> Boolean, dispatch: () -> Boolean): Boolean =
        interactive() && manual.value && task?.isActive == true && gestures.isActive && dispatch()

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
        gestures.cancel()
        if (manual.value) idle?.endHumanWait()
        help.value = ""
        manual.value = false
        cycle?.complete(Unit)
    }
}
