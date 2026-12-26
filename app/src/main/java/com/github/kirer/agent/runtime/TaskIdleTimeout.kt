package com.github.kirer.agent.runtime

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

private const val IDLE_MS = 180_000L

internal fun idleRemainingMs(lastActivity: Long, now: Long): Long =
    (IDLE_MS - (now - lastActivity)).coerceAtLeast(0L)

// Parallel steps inherit one clock per execution. Polling the screen is not activity.
internal class TaskIdleTimeout(private val clock: () -> Long) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<TaskIdleTimeout>

    private var lastActivity = clock()

    // Manual control and approval waits can overlap across parallel steps.
    private var humanWaits = 0

    @Synchronized
    fun remaining() = if (humanWaits > 0) IDLE_MS else idleRemainingMs(lastActivity, clock())

    @Synchronized
    fun beginHumanWait() {
        if (remaining() > 0) humanWaits++
    }

    @Synchronized
    fun endHumanWait() {
        if (humanWaits > 0 && --humanWaits == 0) lastActivity = clock()
    }

    @Synchronized
    fun record() {
        val now = clock()
        if (idleRemainingMs(lastActivity, now) > 0) lastActivity = now
    }

    suspend fun <T> run(block: suspend () -> T): T? = coroutineScope {
        val work = async(this@TaskIdleTimeout) {
            val result = block()
            if (remaining() > 0) result else null
        }
        while (true) {
            val wait = remaining()
            if (wait == 0L) break
            if (withTimeoutOrNull(wait) { work.join() } != null) return@coroutineScope work.await()
        }
        work.cancel()
        null
    }
}

internal suspend fun recordTaskActivity() {
    currentCoroutineContext()[TaskIdleTimeout]?.record()
}
