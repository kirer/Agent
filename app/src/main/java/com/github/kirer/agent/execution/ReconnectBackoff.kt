package com.github.kirer.agent.execution

/** One instance per connection. Supply monotonic timestamps in milliseconds. */
internal class ReconnectBackoff {
    private val delaysMs = longArrayOf(500, 1_000, 2_000, 4_000, 8_000)
    private var attempts = 0
    private var healthySinceMs: Long? = null

    fun onConnected(nowMs: Long) {
        if (healthySinceMs == null) healthySinceMs = nowMs
    }

    fun onDisconnectedTransient() {
        healthySinceMs = null
    }

    fun checkHealthyReset(nowMs: Long): Boolean {
        val since = healthySinceMs ?: return false
        if (attempts == 0 || nowMs - since < 10_000) return false
        attempts = 0
        return true
    }

    /** Returns the next delay in milliseconds, or null when retries are exhausted. */
    fun onDisconnect(nowMs: Long): Long? {
        checkHealthyReset(nowMs)
        healthySinceMs = null
        if (attempts >= delaysMs.size) return null
        return delaysMs[attempts++]
    }
}
