package com.github.kirer.agent.runtime

import android.content.Context
import com.github.kirer.agent.data.AgentRepository
import com.github.kirer.agent.orchestrator.*
import com.github.kirer.agent.skill.SkillDefinition
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.currentCoroutineContext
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
    private val context: Context,
    private val foregroundChange: ((Boolean) -> Unit)? = null,
) {
    private val runningJobs = ConcurrentHashMap<String, Job>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun startNewTask(goal: String): String? {
        repository.deleteExpiredJobTraces(System.currentTimeMillis())
        val jobId = UUID.randomUUID().toString()
        val title = goal.replace('\n', ' ').trim().take(24).ifBlank { "新任务" }
        repository.createTask(jobId, title, goal, TaskBudget(6, 12000, 1400))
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
            if (task.status == TaskStatus.WAITING_USER) {
                val checkpoint = repository.latestCheckpoint(task.jobId)
                if (checkpoint?.step == 20 && org.json.JSONObject(checkpoint.stateJson)
                        .optLong("expires", Long.MAX_VALUE) < System.currentTimeMillis()) {
                    repository.transition(task.jobId, setOf(TaskStatus.WAITING_USER), TaskStatus.FAILED,
                        "确认已过期，未执行。")
                }
                return@forEach
            }
            repository.transition(task.jobId, setOf(TaskStatus.RUNNING, TaskStatus.RECOVERING, TaskStatus.QUEUED),
                TaskStatus.PAUSED_BY_USER, "执行中断，请确认是否重新开始。")
        }
    }

    suspend fun decide(token: String, approved: Boolean) {
        val id = token.split(':').getOrNull(1) ?: return
        val raw = repository.latestCheckpoint(id)?.stateJson ?: return
        if (token != PlanTicket.issue(id, raw)) return
        if (approved && !PlanTicket.valid(token, id, raw, System.currentTimeMillis())) {
            repository.transition(id, setOf(TaskStatus.WAITING_USER), TaskStatus.PAUSED_BY_USER, "计划已过期，继续以重新确认。")
            return
        }
        if (!repository.consumePlan(id, raw, approved)) return
        if (approved) {
            runningJobs[id]?.join()
            launchStep(id, token)
        }
    }

    @Synchronized
    private fun launchStep(jobId: String, approved: String? = null) {
        if (runningJobs[jobId]?.isActive == true) return
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val task = repository.getTask(jobId) ?: return@launch
            if (!repository.transition(jobId, setOf(TaskStatus.QUEUED, TaskStatus.PAUSED_BY_USER,
                    TaskStatus.CHECKPOINTED, TaskStatus.RECOVERING), TaskStatus.RUNNING, "正在处理…")) return@launch
            var startedSkill: SkillDefinition? = null
            val result = try {
                runScreenTask(context::observeScreenOff, repository::transition, jobId) {
                    try {
                        withTimeoutOrNull(900000) {
                            TaskIdleTimeout(android.os.SystemClock::elapsedRealtime).run {
                                assistant.execute(jobId, task.goal, approved) { startedSkill = it }
                            }
                        }
                    } finally {
                        assistant.clearTaskConfig(jobId)
                    }
                } ?: if (repository.getTask(jobId)?.status == TaskStatus.WAITING_USER) return@launch else AssistantResult("任务超时，请稍后重试。", false)
            } catch (_: BudgetReached) {
                repository.transition(jobId, setOf(TaskStatus.RUNNING), TaskStatus.PAUSED_BY_USER, "当日模型预算已用完，请调整预算或明天继续。")
                return@launch
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                AssistantResult("未能完成任务，请检查模型配置、网络或应用权限。", false)
            }
            ensureActive()
            if (repository.finishExecution(jobId, result.success, result.text, result.executedSkill(startedSkill)) && result.success && result.plan != null) {
                assistant.learn(jobId, result.plan, task.goal, result.capabilities)
            }
        }
        runningJobs[jobId] = job
        job.invokeOnCompletion {
            synchronized(this@RuntimeManager) {
                runningJobs.remove(jobId, job)
                foregroundChange?.invoke(runningJobs.isNotEmpty())
            }
        }
        foregroundChange?.invoke(true)
        job.start()
    }
}

internal suspend fun <T> runScreenTask(
    observe: (() -> Unit) -> () -> Unit,
    transition: suspend (String, Set<TaskStatus>, TaskStatus, String) -> Boolean,
    jobId: String,
    block: suspend () -> T,
): T = try {
    whileScreenOn(observe, block)
} catch (e: CancellationException) {
    // Explicit pause/cancel persists first. An old job must not cancel a resumed run.
    currentCoroutineContext().ensureActive()
    val summary = if (e is ScreenOff) e.message.orEmpty() else "执行已中断，任务已取消。"
    transition(jobId, setOf(TaskStatus.RUNNING), TaskStatus.CANCELLED, summary)
    throw e
}

internal fun AssistantResult.executedSkill(started: SkillDefinition?) = plan?.skill ?: started
