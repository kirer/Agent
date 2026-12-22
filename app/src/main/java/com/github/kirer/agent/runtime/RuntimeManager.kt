package com.github.kirer.agent.runtime

import com.github.kirer.agent.data.AgentRepository
import com.github.kirer.agent.orchestrator.*
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import com.github.kirer.agent.domain.TaskBudget
import com.github.kirer.agent.domain.TaskStatus
import com.github.kirer.agent.scheduler.ResourceLockManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class RuntimeManager(
    private val repository: AgentRepository,
    private val lockManager: ResourceLockManager = ResourceLockManager(),
    private val assistant: OrchestratorAgent,
    private val foregroundChange: ((Boolean) -> Unit)? = null,
) {
    private val runningJobs = ConcurrentHashMap<String, Job>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun startNewTask(goal: String): String? {
        repository.deleteExpiredJobTraces(System.currentTimeMillis())
        val jobId = UUID.randomUUID().toString()
        val title = goal.replace('\n', ' ').trim().take(24).ifBlank { "新任务" }
        repository.createTask(jobId, title, goal, TaskBudget())
        launchStep(jobId)
        return jobId
    }

    suspend fun continueTask(jobId: String): Boolean {
        val task = repository.getTask(jobId) ?: return false
        if (task.status != TaskStatus.PAUSED_BY_USER && task.status != TaskStatus.CHECKPOINTED && task.status != TaskStatus.RECOVERING) {
            return false
        }
        launchStep(jobId)
        return true
    }

    suspend fun cancelActiveTask(): Boolean {
        val active = repository.getActiveTasks().firstOrNull() ?: return false
        return cancelTask(active.jobId)
    }

    suspend fun cancelTask(jobId: String): Boolean {
        val task = repository.getTask(jobId) ?: return false
        if (task.status.isTerminal) return false
        val cancelled = repository.cancelTask(jobId)
        if (cancelled) {
            runningJobs.remove(jobId)?.cancel()
            repository.appendAssistantMessage("已取消任务：${task.title}")
        }
        return cancelled
    }

    suspend fun pauseForUserIntervention(): Int {
        val active = repository.getActiveTasks().filter {
            it.status == TaskStatus.RUNNING || it.status == TaskStatus.RECOVERING
        }
        if (active.isEmpty()) return 0
        active.forEach { task ->
            if (!repository.transition(task.jobId, setOf(TaskStatus.RUNNING, TaskStatus.RECOVERING),
                    TaskStatus.PAUSED_BY_USER, "已暂停，可继续")) return@forEach
            runningJobs.remove(task.jobId)?.cancel()
            lockManager.releaseWaitingLocks(task.jobId)
        }
        repository.appendAssistantMessage("检测到用户操作，已暂停 ${active.size} 个任务。")
        return active.size
    }

    suspend fun recoverInterruptedTasks() {
        repository.getActiveTasks().filter { it.jobId !in runningJobs.keys }.forEach { task ->
            repository.transition(task.jobId, setOf(TaskStatus.RUNNING, TaskStatus.RECOVERING, TaskStatus.QUEUED),
                TaskStatus.PAUSED_BY_USER, "执行中断，请确认是否重新开始。")
        }
    }

    @Synchronized
    private fun launchStep(jobId: String) {
        if (runningJobs[jobId]?.isActive == true) return
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val task = repository.getTask(jobId) ?: return@launch
            if (!repository.transition(jobId, setOf(TaskStatus.QUEUED, TaskStatus.PAUSED_BY_USER,
                    TaskStatus.CHECKPOINTED, TaskStatus.RECOVERING), TaskStatus.RUNNING, "正在处理…")) return@launch
            val result = try {
                withTimeoutOrNull(90000) { assistant.execute(jobId, task.goal) }
                    ?: AssistantResult("任务超时，请稍后重试。", false)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                AssistantResult("未能完成任务，请检查模型配置、网络或应用权限。", false)
            }
            ensureActive()
            val status = if (result.success) TaskStatus.SUCCEEDED else TaskStatus.FAILED
            if (repository.transition(jobId, setOf(TaskStatus.RUNNING), status, result.text) && result.searched) {
                repository.appendEvent(jobId, "PRODUCT_RESULT")
                assistant.suggestSkill()
            }
        }
        runningJobs[jobId] = job
        job.invokeOnCompletion {
            runningJobs.remove(jobId, job)
            foregroundChange?.invoke(runningJobs.isNotEmpty())
        }
        foregroundChange?.invoke(true)
        job.start()
    }
}
