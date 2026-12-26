package com.github.kirer.agent.scheduler

import com.github.kirer.agent.domain.TaskStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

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
    private class Waiter(val jobId: String, var predecessor: String) {
        val ready = CompletableDeferred<Unit>()
        fun state() = DependencyState(jobId, predecessor, TaskStatus.WAITING_RESOURCE)
    }

    private val holders = mutableMapOf<String, String>()
    private val waiting = mutableMapOf<String, MutableList<Waiter>>()

    internal suspend fun <T> withResource(
        jobId: String, resource: String,
        transition: suspend (TaskStatus, TaskStatus) -> Boolean,
        action: suspend () -> T,
    ): T {
        val waiter = synchronized(this) {
            if (tryAcquire(jobId, resource)) null
            else waiting.getValue(resource).first { it.jobId == jobId }
        }
        try {
            if (waiter != null) {
                check(transition(TaskStatus.RUNNING, TaskStatus.WAITING_RESOURCE))
                waiter.ready.await()
                check(transition(TaskStatus.WAITING_RESOURCE, TaskStatus.RUNNING))
            }
            currentCoroutineContext().ensureActive()
            return action()
        } finally {
            synchronized(this) {
                if (holders[resource] == jobId) release(jobId, resource)
                else if (waiter != null) {
                    // Cancellation before promotion bypasses this link in the FIFO chain.
                    val queue = waiting[resource]
                    queue?.remove(waiter)
                    queue?.firstOrNull { it.predecessor == jobId }?.predecessor = waiter.predecessor
                }
            }
        }
    }

    @Synchronized
    fun tryAcquire(jobId: String, resource: String): Boolean {
        val holder = holders[resource]
        if (holder == null || holder == jobId) {
            holders[resource] = jobId
            return true
        }
        val queue = waiting.getOrPut(resource) { mutableListOf() }
        if (queue.none { it.jobId == jobId }) {
            queue += Waiter(jobId, queue.lastOrNull()?.jobId ?: holder)
        }
        return false
    }

    @Synchronized
    fun release(jobId: String, resource: String): String? {
        if (holders[resource] != jobId) return null
        val queue = waiting[resource]
        if (queue.isNullOrEmpty()) {
            holders.remove(resource)
            waiting.remove(resource)
            return null
        }
        val nextId = DependencyScheduler.readyDependents(jobId, queue.map { it.state() }).single()
        val next = queue.removeAt(queue.indexOfFirst { it.jobId == nextId })
        holders[resource] = nextId
        next.ready.complete(Unit)
        return nextId
    }

    @Synchronized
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

    @Synchronized
    fun releaseAll(jobId: String): List<String> {
        val targets = holders.filter { it.value == jobId }.keys.toList()
        targets.forEach { release(jobId, it) }
        return targets
    }

    @Synchronized
    fun holder(resource: String): String? = holders[resource]

    @Synchronized
    fun waiters(resource: String): List<String> = waiting[resource].orEmpty().map { it.jobId }

    companion object {
        const val GUI_FOREGROUND = "GUI_FOREGROUND"
        const val NOTIFICATION_REPLY_PREFIX = "NOTIFICATION_REPLY:"
    }
}
