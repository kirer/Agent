package com.github.kirer.agent.runtime

import com.github.kirer.agent.data.AgentRepository
import com.github.kirer.agent.data.local.JobTraceEntity
import com.github.kirer.agent.data.local.ModelCallEntity
import com.github.kirer.agent.domain.TaskBudget
import com.github.kirer.agent.domain.TaskStatus
import com.github.kirer.agent.model.ModelGateway
import com.github.kirer.agent.model.ModelRequest
import com.github.kirer.agent.model.ModelTier
import com.github.kirer.agent.model.PiiRedactionPolicy
import com.github.kirer.agent.model.PiiRedactor
import com.github.kirer.agent.model.TokenBudget
import com.github.kirer.agent.scheduler.ResourceLockManager
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class RuntimeManager(
    private val repository: AgentRepository,
    private val gateway: ModelGateway,
    private val lockManager: ResourceLockManager = ResourceLockManager(),
    private val foregroundChange: ((Boolean) -> Unit)? = null,
) {
    private val jobMutexes = ConcurrentHashMap<String, Mutex>()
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
        if (task.status != TaskStatus.CHECKPOINTED && task.status != TaskStatus.RECOVERING) {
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
            repository.updateTaskStatus(task.jobId, TaskStatus.PAUSED_BY_USER, "检测到用户操作")
            repository.appendEvent(task.jobId, "PAUSED_BY_USER")
            repository.upsertTaskCard(task.jobId, task.title, TaskStatus.PAUSED_BY_USER, "检测到用户操作", false)
            lockManager.releaseWaitingLocks(task.jobId)
        }
        repository.appendAssistantMessage("检测到用户操作，已暂停 ${active.size} 个任务。")
        return active.size
    }

    suspend fun recoverInterruptedTasks() {
        repository.getRunningTasks().forEach { task ->
            repository.updateTaskStatus(task.jobId, TaskStatus.RECOVERING)
            repository.appendEvent(task.jobId, "TASK_RECOVERING")
            launchStep(task.jobId)
        }
    }

    @Synchronized
    private fun launchStep(jobId: String) {
        if (runningJobs[jobId]?.isActive == true) return
        val job = scope.launch {
            try {
                jobMutexes.computeIfAbsent(jobId) { Mutex() }.withLock { runStep(jobId) }
            } finally {
                runningJobs.remove(jobId)
                foregroundChange?.invoke(runningJobs.isNotEmpty())
            }
        }
        runningJobs[jobId] = job
        foregroundChange?.invoke(true)
    }

    private suspend fun runStep(jobId: String) {
        val task = repository.getTask(jobId) ?: return
        if (task.status.isTerminal) return
        repository.updateTaskStatus(jobId, TaskStatus.RUNNING)
        repository.appendEvent(jobId, "TASK_STARTED")

        val checkpoint = repository.latestCheckpoint(jobId)
        val step = checkpoint?.step ?: 0
        val budget = TaskBudget.fromJson(task.budgetJson)
        if (step >= budget.maxSteps) {
            repository.updateTaskStatus(jobId, TaskStatus.WAITING_USER, "预算已达上限")
            repository.appendEvent(jobId, "BUDGET_EXCEEDED")
            repository.upsertTaskCard(jobId, task.title, TaskStatus.WAITING_USER, "预算已达上限", false)
            repository.appendAssistantMessage("任务预算已达上限，已挂起：${task.title}")
            return
        }

        val redaction = PiiRedactor.redact(task.goal)
        val request = ModelRequest(
            jobId = jobId,
            tier = ModelTier.PLANNER,
            systemPrompt = "你是 Agent 的运行时。只返回 JSON 对象，不要 markdown 代码块。动作只能是 CHECKPOINT 或 COMPLETE，格式：{\"action\":\"CHECKPOINT|COMPLETE\",\"summary\":\"一句话\"}。不执行外部副作用。",
            trustedUserContext = redaction.text,
            untrustedObservations = emptyList(),
            toolSchemas = emptyList(),
            responseSchema = RuntimeResponsePolicy.schema,
            budget = TokenBudget(
                maxInputTokens = budget.maxInputTokens,
                maxOutputTokens = budget.maxOutputTokens,
                maxSteps = budget.maxSteps,
            ),
            piiPolicy = PiiRedactionPolicy(enabled = true),
            step = step,
            checkpointSummary = checkpoint?.stateJson,
        )
        val startedAt = System.currentTimeMillis()
        val result = runCatching { gateway.complete(request) }
        val latencyMs = System.currentTimeMillis() - startedAt
        val response = result.getOrElse { error ->
            if (error is CancellationException) throw error
            repository.updateTaskStatus(jobId, TaskStatus.FAILED, "模型调用失败")
            repository.appendEvent(jobId, "MODEL_CALL_FAILED", JSONObject().put("error", error.message ?: "unknown").toString())
            repository.upsertTaskCard(jobId, task.title, TaskStatus.FAILED, "模型调用失败", false)
            repository.appendAssistantMessage("任务失败：模型调用失败")
            return
        }

        repository.recordModelCall(
            ModelCallEntity(
                callId = UUID.randomUUID().toString(),
                jobId = jobId,
                tier = ModelTier.PLANNER,
                modelId = response.modelId,
                inputTokens = response.inputTokens,
                outputTokens = response.outputTokens,
                latencyMs = latencyMs,
                estimatedCost = 0.0,
                redacted = redaction.redacted,
                createdAt = System.currentTimeMillis(),
            ),
        )

        when (val evaluated = RuntimeResponsePolicy.evaluate(response.content)) {
            is RuntimePolicyResult.Rejected -> {
                repository.appendJobTrace(
                    JobTraceEntity(
                        traceId = UUID.randomUUID().toString(),
                        jobId = jobId,
                        step = step,
                        kind = "MODEL_RESPONSE",
                        inputSummary = "prompt-redacted=${redaction.redacted}",
                        outputSummary = "rejected=${evaluated.reason}",
                        createdAt = System.currentTimeMillis(),
                        expiresAt = System.currentTimeMillis() + TRACE_TTL_MILLIS,
                    ),
                )
                repository.updateTaskStatus(jobId, TaskStatus.FAILED, "模型输出被策略拒绝：${evaluated.reason}")
                repository.appendEvent(
                    jobId,
                    "MODEL_OUTPUT_REJECTED",
                    JSONObject().put("reason", evaluated.reason).toString(),
                )
                repository.upsertTaskCard(
                    jobId,
                    task.title,
                    TaskStatus.FAILED,
                    "模型输出被策略拒绝：${evaluated.reason}",
                    false,
                )
                repository.appendAssistantMessage("任务被拒绝：模型输出未通过策略校验")
            }

            is RuntimePolicyResult.Accepted -> {
                repository.appendJobTrace(
                    JobTraceEntity(
                        traceId = UUID.randomUUID().toString(),
                        jobId = jobId,
                        step = step,
                        kind = "MODEL_RESPONSE",
                        inputSummary = "prompt-redacted=${redaction.redacted}",
                        outputSummary = "action=${evaluated.action}; summary=${evaluated.summary}",
                        createdAt = System.currentTimeMillis(),
                        expiresAt = System.currentTimeMillis() + TRACE_TTL_MILLIS,
                    ),
                )
                when (evaluated.action) {
                    "CHECKPOINT" -> {
                        val nextStep = step + 1
                        val stateJson = JSONObject().put("summary", evaluated.summary).toString()
                        repository.saveCheckpoint(jobId, nextStep, stateJson)
                        val canContinue = nextStep < budget.maxSteps
                        val nextStatus = if (canContinue) TaskStatus.CHECKPOINTED else TaskStatus.WAITING_USER
                        val summary = if (canContinue) evaluated.summary else "预算已达上限：${evaluated.summary}"
                        repository.updateTaskStatus(jobId, nextStatus, summary)
                        repository.appendEvent(
                            jobId,
                            "CHECKPOINT_SAVED",
                            JSONObject().put("step", nextStep).put("summary", evaluated.summary).toString(),
                        )
                        repository.upsertTaskCard(jobId, task.title, nextStatus, summary, canContinue)
                        repository.appendAssistantMessage(
                            if (canContinue) {
                                "已保存检查点。点击任务卡上的“继续任务”。"
                            } else {
                                "任务预算已达上限，已挂起。"
                            },
                        )
                    }

                    "COMPLETE" -> {
                        repository.updateTaskStatus(jobId, TaskStatus.SUCCEEDED, evaluated.summary)
                        repository.appendEvent(jobId, "TASK_COMPLETED")
                        repository.upsertTaskCard(jobId, task.title, TaskStatus.SUCCEEDED, evaluated.summary, false)
                        repository.appendAssistantMessage("任务完成：${evaluated.summary}")
                    }
                }
            }
        }
    }

    companion object {
        private const val TRACE_TTL_MILLIS = 24 * 60 * 60 * 1000L
    }
}
