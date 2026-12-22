package com.github.kirer.agent.scheduler

import com.github.kirer.agent.domain.TaskStatus

data class DependencyState(
    val jobId: String,
    val dependsOnJobId: String?,
    val status: TaskStatus,
)

object DependencyScheduler {
    fun readyDependents(completedJobId: String, tasks: List<DependencyState>): List<String> {
        return tasks
            .filter { it.dependsOnJobId == completedJobId && it.status == TaskStatus.WAITING_RESOURCE }
            .map { it.jobId }
    }
}

class ResourceLockManager {
    private val holders = mutableMapOf<String, String>()
    private val waiting = mutableMapOf<String, MutableList<String>>()

    fun tryAcquire(jobId: String, resource: String): Boolean {
        val holder = holders[resource]
        if (holder == null || holder == jobId) {
            holders[resource] = jobId
            waiting[resource]?.remove(jobId)
            return true
        }
        val queue = waiting.getOrPut(resource) { mutableListOf() }
        if (jobId !in queue) queue += jobId
        return false
    }

    fun release(jobId: String, resource: String): String? {
        if (holders[resource] != jobId) return null
        val next = waiting[resource]?.removeFirstOrNull()
        if (next == null) holders.remove(resource) else holders[resource] = next
        return next
    }

    fun releaseWaitingLocks(jobId: String): List<String> {
        val targets = holders
            .filter { (resource, holder) ->
                holder == jobId && (resource == GUI_FOREGROUND || resource.startsWith(NOTIFICATION_REPLY_PREFIX))
            }
            .keys
            .toList()
        targets.forEach { release(jobId, it) }
        return targets
    }

    fun releaseAll(jobId: String): List<String> {
        val targets = holders.filter { it.value == jobId }.keys.toList()
        targets.forEach { release(jobId, it) }
        return targets
    }

    fun holder(resource: String): String? = holders[resource]

    fun waiters(resource: String): List<String> = waiting[resource].orEmpty().toList()

    companion object {
        const val GUI_FOREGROUND = "GUI_FOREGROUND"
        const val NOTIFICATION_REPLY_PREFIX = "NOTIFICATION_REPLY:"
    }
}
