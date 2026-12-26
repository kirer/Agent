package com.github.kirer.agent.data

import androidx.room.withTransaction
import com.github.kirer.agent.policy.clearReply
import com.github.kirer.agent.policy.DispatchState
import com.github.kirer.agent.policy.ReconcileStatus
import com.github.kirer.agent.core.AppIdentity
import com.github.kirer.agent.data.local.AgentDatabase
import com.github.kirer.agent.data.local.ActionExecutionEntity
import com.github.kirer.agent.data.local.ApprovalDao
import com.github.kirer.agent.data.local.JobTraceDao
import com.github.kirer.agent.data.local.JobTraceEntity
import com.github.kirer.agent.data.local.MemoryDao
import com.github.kirer.agent.data.local.MemoryEntity
import com.github.kirer.agent.data.local.ModelCallDao
import com.github.kirer.agent.data.local.ModelCallEntity
import com.github.kirer.agent.data.local.SessionDao
import com.github.kirer.agent.data.local.SessionItemEntity
import com.github.kirer.agent.data.local.SessionItemType
import com.github.kirer.agent.data.local.SkillDao
import com.github.kirer.agent.data.local.SkillEntity
import com.github.kirer.agent.data.local.TaskCheckpointEntity
import com.github.kirer.agent.data.local.TaskDao
import com.github.kirer.agent.data.local.TaskEntity
import com.github.kirer.agent.data.local.TaskEventEntity
import com.github.kirer.agent.data.local.PendingApprovalEntity
import com.github.kirer.agent.domain.TaskBudget
import com.github.kirer.agent.domain.TaskStatus
import com.github.kirer.agent.skill.SkillDefinition
import com.github.kirer.agent.skill.SkillLifecyclePolicy
import com.github.kirer.agent.skill.SkillLifecycleState
import kotlinx.coroutines.flow.Flow
import org.json.JSONObject
import java.util.UUID

class AgentRepository(private val database: AgentDatabase) {
    private val sessionDao: SessionDao = database.sessionDao()
    private val taskDao: TaskDao = database.taskDao()
    private val modelCallDao: ModelCallDao = database.modelCallDao()
    private val approvalDao: ApprovalDao = database.approvalDao()
    private val memoryDao: MemoryDao = database.memoryDao()
    private val jobTraceDao: JobTraceDao = database.jobTraceDao()
    private val skillDao: SkillDao = database.skillDao()

    fun observeSessionItems(): Flow<List<SessionItemEntity>> =
        sessionDao.observeSession(AppIdentity.MAIN_SESSION_ID)

    fun observeTasks(): Flow<List<TaskEntity>> = taskDao.observeTasks()

    suspend fun ensureInitialized() {
        if (sessionDao.count(AppIdentity.MAIN_SESSION_ID) == 0) {
            appendAssistantMessage("今天想让我帮你做什么？\n试试「分别规划周末行程和打包清单」或「记住偏好：喜欢短回答」。")
        }
    }

    suspend fun appendUserMessage(text: String): SessionItemEntity =
        appendMessage(SessionItemType.USER_MESSAGE, text)

    suspend fun appendAssistantMessage(text: String): SessionItemEntity =
        appendMessage(SessionItemType.ASSISTANT_MESSAGE, text)

    suspend fun appendControlCard(
        kind: String,
        title: String,
        lines: List<String>,
        approvalId: String? = null,
        reconcileId: String? = null,
        packageName: String? = null,
        options: List<SelectionOption>? = null,
        skillId: String? = null,
        skillVersion: Int? = null,
    ): SessionItemEntity {
        return database.withTransaction {
            val item = SessionItemEntity(
                itemId = when (kind) {
                    "SKILL_CARD", "AUTO_SKILL" -> "skill-$skillId-$skillVersion"
                    "PLAN" -> "plan-${approvalId!!.split(':')[1]}"
                    "MCP_RECONCILE", "RECONCILE_CARD" -> "reconcile-$reconcileId"
                    else -> UUID.randomUUID().toString()
                },
                sessionId = AppIdentity.MAIN_SESSION_ID,
                sequence = nextSequence(),
                type = SessionItemType.INLINE_CONTROL_CARD,
                jobId = null,
                payloadJson = SessionPayloads.controlCard(
                    kind,
                    title,
                    lines,
                    approvalId = approvalId,
                    reconcileId = reconcileId,
                    packageName = packageName,
                    options = options,
                    skillId = skillId,
                    skillVersion = skillVersion,
                ),
                updatedAt = System.currentTimeMillis(),
            )
            sessionDao.upsert(item)
            item
        }
    }

    suspend fun upsertTaskCard(
        jobId: String,
        title: String,
        status: TaskStatus,
        summary: String?,
        canContinue: Boolean,
    ) {
        database.withTransaction {
            upsertTaskCardInternal(jobId, title, status, summary, canContinue)
        }
    }

    suspend fun createTask(
        jobId: String,
        title: String,
        goal: String,
        budget: TaskBudget,
        idempotencyKey: String = "task-$jobId",
        parent: String? = null,
        dependency: String? = null,
    ): TaskEntity {
        return database.withTransaction {
            val now = System.currentTimeMillis()
            val task = TaskEntity(
                jobId = jobId,
                title = title,
                goal = goal,
                status = TaskStatus.QUEUED,
                priority = 0,
                parentJobId = parent,
                dependsOnJobId = dependency,
                idempotencyKey = idempotencyKey,
                budgetJson = budget.toJson(),
                resultSummary = null,
                createdAt = now,
                updatedAt = now,
            )
            if (parent != null) check(taskDao.getTask(parent)?.status == TaskStatus.RUNNING)
            taskDao.insertTask(task)
            insertEventInternal(jobId, "TASK_CREATED")
            upsertTaskCardInternal(jobId, title, TaskStatus.QUEUED, null, false)
            task
        }
    }

    private suspend fun clearPlanCard(jobId: String, status: TaskStatus) {
        val old = sessionDao.getItem("plan-$jobId") ?: return
        val label = when (status) {
            TaskStatus.QUEUED -> "已确认执行计划"
            TaskStatus.CANCELLED -> "已取消执行计划"
            else -> "计划已失效"
        }
        sessionDao.upsert(old.copy(type = SessionItemType.ASSISTANT_MESSAGE,
            payloadJson = SessionPayloads.message(label), updatedAt = System.currentTimeMillis()))
    }

    private suspend fun stopChildren(jobId: String) {
        taskDao.children(jobId).filterNot { it.status.isTerminal }.forEach {
            taskDao.updateTask(it.copy(status = TaskStatus.CANCELLED, updatedAt = System.currentTimeMillis()))
            upsertTaskCardInternal(it.jobId, it.title, TaskStatus.CANCELLED, "随主任务停止", false)
            insertEventInternal(it.jobId, "TASK_CANCELLED")
        }
    }

    suspend fun finishExecution(jobId: String, success: Boolean, summary: String, skill: SkillDefinition?): Boolean =
        database.withTransaction {
            val status = if (success) TaskStatus.SUCCEEDED else TaskStatus.FAILED
            if (!transition(jobId, setOf(TaskStatus.RUNNING), status, summary)) return@withTransaction false
            if (skill == null) return@withTransaction true
            val current = skillDao.getLatest(skill.skillId)?.takeIf {
                it.version == skill.version && it.lifecycleState == SkillLifecycleState.ACTIVE
            } ?: return@withTransaction true
            val updated = SkillLifecyclePolicy.afterExecution(skill.copy(failStreak = current.failStreak), success)
            if (updated.failStreak != current.failStreak) {
                skillDao.upsert(current.copy(failStreak = updated.failStreak, lifecycleState = updated.lifecycleState,
                    updatedAt = System.currentTimeMillis()))
            }
            if (updated.lifecycleState == SkillLifecycleState.SUSPENDED) {
                closeSkillCard(current.skillId, current.version, "已暂停 · ${current.name}")
                appendAssistantMessage("技能「${current.name}」连续失败 3 次，已自动暂停。可在设置中重新启用。")
            }
            true
        }

    suspend fun transition(jobId: String, from: Set<TaskStatus>, status: TaskStatus, summary: String): Boolean =
        database.withTransaction {
            val task = taskDao.getTask(jobId) ?: return@withTransaction false
            if (task.status.isTerminal || task.status !in from) return@withTransaction false
            if (task.status == TaskStatus.WAITING_USER) clearPlanCard(jobId, status)
            if (task.parentJobId != null && taskDao.getTask(task.parentJobId)?.status != TaskStatus.RUNNING) return@withTransaction false
            if (task.parentJobId == null && (status.isTerminal || status == TaskStatus.PAUSED_BY_USER)) stopChildren(jobId)
            taskDao.updateTask(task.copy(status = status, resultSummary = summary, updatedAt = System.currentTimeMillis()))
            upsertTaskCardInternal(jobId, task.title, status, summary, status == TaskStatus.PAUSED_BY_USER)
            insertEventInternal(jobId, "TASK_" + status.name)
            true
        }

    suspend fun updateTaskStatus(
        jobId: String,
        status: TaskStatus,
        summary: String? = null,
    ): TaskEntity? {
        return database.withTransaction {
            val task = taskDao.getTask(jobId) ?: return@withTransaction null
            val updated = task.copy(
                status = status,
                resultSummary = summary ?: task.resultSummary,
                updatedAt = System.currentTimeMillis(),
            )
            taskDao.updateTask(updated)
            updated
        }
    }

    suspend fun appendEvent(jobId: String, eventType: String, payloadJson: String = "{}") {
        database.withTransaction {
            insertEventInternal(jobId, eventType, payloadJson)
        }
    }

    suspend fun deliverReminder(jobId: String, text: String) = database.withTransaction {
        val key = "reminder-$jobId"
        if (sessionDao.getItem(key) == null) {
            sessionDao.upsert(SessionItemEntity(key, AppIdentity.MAIN_SESSION_ID, nextSequence(),
                SessionItemType.INLINE_CONTROL_CARD, jobId, SessionPayloads.controlCard("REMINDER", "到时提醒", listOf(text)),
                System.currentTimeMillis()))
        }
    }

    suspend fun claimWrite(id: String, approved: String, target: String, fingerprint: String): Boolean =
        database.withTransaction {
            val raw = taskDao.latestCheckpoint(id)?.stateJson ?: return@withTransaction false
            val now = System.currentTimeMillis()
            if (!com.github.kirer.agent.orchestrator.PlanTicket.valid(approved, id, raw, now) ||
                approvalDao.getAction("mcp-$id") != null) return@withTransaction false
            if (!transition(id, setOf(TaskStatus.RUNNING), TaskStatus.NEEDS_RECONCILIATION,
                    "写入已进入派发阶段，等待回执")) return@withTransaction false
            approvalDao.upsertAction(ActionExecutionEntity(
                actionId = "mcp-$id", jobId = id, idempotencyKey = "mcp-$id",
                riskLevel = com.github.kirer.agent.policy.RiskLevel.EXTERNAL_LOW,
                actionType = "MCP_WRITE", dispatchState = DispatchState.DISPATCHED_UNKNOWN,
                packageName = target, notificationKey = null, actionIndex = null, canonicalFieldsJson = "{}",
                approvalId = approved, precheckFingerprint = fingerprint, reconcileStatus = ReconcileStatus.PENDING,
                resultDetail = IN_FLIGHT_WRITE, createdAt = now, updatedAt = now))
            true
        }

    suspend fun resolveWrite(actionId: String, applied: Boolean, receipt: String? = null): Boolean =
        database.withTransaction {
            val action = approvalDao.getAction(actionId) ?: return@withTransaction false
            if (action.actionType != "MCP_WRITE" || action.dispatchState != DispatchState.DISPATCHED_UNKNOWN)
                return@withTransaction false
            val detail = receipt ?: if (applied) "已核对写入成功" else "已核对未写入，不会重放"
            if (!transition(action.jobId, setOf(TaskStatus.NEEDS_RECONCILIATION),
                    if (applied) TaskStatus.SUCCEEDED else TaskStatus.FAILED, detail)) return@withTransaction false
            approvalDao.upsertAction(action.copy(
                dispatchState = if (applied) DispatchState.CONFIRMED else DispatchState.FAILED,
                reconcileStatus = if (applied) ReconcileStatus.CONFIRMED_SENT else ReconcileStatus.CONFIRMED_NOT_SENT,
                resultDetail = detail, updatedAt = System.currentTimeMillis()))
            sessionDao.getItem("reconcile-$actionId")?.let {
                sessionDao.upsert(it.copy(type = SessionItemType.ASSISTANT_MESSAGE, payloadJson = SessionPayloads.message(detail)))
            }
            true
        }

    suspend fun showUnknownWrite(id: String) = database.withTransaction {
        val action = approvalDao.getAction(id) ?: return@withTransaction
        if (action.dispatchState == DispatchState.DISPATCHED_UNKNOWN && action.resultDetail != IN_FLIGHT_WRITE)
            appendControlCard("MCP_RECONCILE", "核对写入结果", listOf(action.packageName.orEmpty(),
                "请在目标服务核对，不会自动重试。"), reconcileId = id)
    }

    /** Clears the in-flight marker once the write call has returned or failed. */
    suspend fun endWrite(id: String) = database.withTransaction {
        val action = approvalDao.getAction(id) ?: return@withTransaction
        if (action.resultDetail == IN_FLIGHT_WRITE)
            approvalDao.upsertAction(action.copy(resultDetail = null, updatedAt = System.currentTimeMillis()))
    }

    companion object {
        const val IN_FLIGHT_WRITE = "in-flight"
        const val IN_FLIGHT_STALE_MS = 2 * 60 * 1000L
    }

    suspend fun requestPlan(jobId: String, payload: String, token: String, lines: List<String>) =
        database.withTransaction {
            if (transition(jobId, setOf(TaskStatus.RUNNING), TaskStatus.WAITING_USER, "等待确认执行计划")) {
                saveCheckpoint(jobId, 20, payload)
                appendControlCard("PLAN", "确认本次执行", lines, approvalId = token)
            }
        }

    suspend fun consumePlan(jobId: String, payload: String, approved: Boolean): Boolean =
        database.withTransaction {
            if (taskDao.latestCheckpoint(jobId)?.stateJson != payload) return@withTransaction false
            transition(jobId, setOf(TaskStatus.WAITING_USER),
                if (approved) TaskStatus.QUEUED else TaskStatus.CANCELLED,
                if (approved) "已确认" else "已拒绝")
        }

    suspend fun saveCheckpoint(jobId: String, step: Int, stateJson: String): TaskCheckpointEntity {
        val checkpoint = TaskCheckpointEntity(
            checkpointId = UUID.randomUUID().toString(),
            jobId = jobId,
            step = step,
            stateJson = stateJson,
            createdAt = System.currentTimeMillis(),
        )
        taskDao.upsertCheckpoint(checkpoint)
        return checkpoint
    }

    suspend fun tokensSince(since: Long) = modelCallDao.tokensSince(since)

    suspend fun recordModelCall(call: ModelCallEntity) {
        modelCallDao.insert(call)
    }

    suspend fun getTask(jobId: String): TaskEntity? = taskDao.getTask(jobId)

    suspend fun getTasks(): List<TaskEntity> = taskDao.getAllTasks()

    suspend fun getActiveTask(): TaskEntity? = taskDao.getActiveTask()

    suspend fun getActiveTasks(): List<TaskEntity> = taskDao.getActiveTasks()

    suspend fun getRunningTasks(): List<TaskEntity> = taskDao.getRunningTasks()

    suspend fun countResults(event: String) = taskDao.countResults(event)
    suspend fun children(id: String) = taskDao.children(id)
    suspend fun recentTurns(jobId: String) = taskDao.recentTurns(jobId)

    suspend fun getEvents(jobId: String): List<TaskEventEntity> = taskDao.getEvents(jobId)

    suspend fun getCheckpoints(jobId: String): List<TaskCheckpointEntity> =
        taskDao.getCheckpoints(jobId)

    suspend fun latestCheckpoint(jobId: String): TaskCheckpointEntity? =
        taskDao.latestCheckpoint(jobId)

    suspend fun getModelCalls(jobId: String): List<ModelCallEntity> =
        modelCallDao.getCallsForJob(jobId)

    suspend fun claimApproval(approval: PendingApprovalEntity, action: ActionExecutionEntity, send: Boolean) =
        database.withTransaction {
            val now = System.currentTimeMillis()
            if (approval.consumedAt != null || approval.expiresAt < now || action.dispatchState != DispatchState.PREPARED ||
                approvalDao.getApproval(approval.approvalId) != approval ||
                approvalDao.getActionByApproval(approval.approvalId) != action) return@withTransaction false
            approvalDao.upsertApproval(approval.copy(consumedAt = now))
            approvalDao.upsertAction(action.clearReply().copy(
                dispatchState = if (send) DispatchState.DISPATCHED_UNKNOWN else DispatchState.FAILED,
                reconcileStatus = if (send) ReconcileStatus.PENDING else ReconcileStatus.NONE,
                resultDetail = if (send) "发送结果待核对" else "用户拒绝",
                updatedAt = now,
            ))
            true
        }

    suspend fun reconcileOnce(original: ActionExecutionEntity, updated: ActionExecutionEntity) =
        database.withTransaction {
            if (approvalDao.getAction(original.actionId) != original) return@withTransaction false
            // ABORTED means the action was definitely not dispatched; only "not sent" can be confirmed.
            if (original.dispatchState == DispatchState.ABORTED && updated.dispatchState == DispatchState.CONFIRMED)
                return@withTransaction false
            if (original.dispatchState !in setOf(DispatchState.DISPATCHED_UNKNOWN, DispatchState.ABORTED))
                return@withTransaction false
            approvalDao.upsertAction(updated)
            // Close the reconcile card so its buttons no longer look active.
            sessionDao.getItem("reconcile-${original.actionId}")?.let {
                val detail = updated.resultDetail ?: "已核对"
                sessionDao.upsert(it.copy(type = SessionItemType.ASSISTANT_MESSAGE, payloadJson = SessionPayloads.message(detail)))
            }
            true
        }

    suspend fun restoreUnconfirmed() {
        approvalDao.unknown().forEach {
            if (it.actionType == "MCP_WRITE") {
                // An in-flight marker means the write call is still running in this process.
                // If it is old (process was killed mid-write), treat it as unknown and show the card.
                if (it.resultDetail == IN_FLIGHT_WRITE &&
                    System.currentTimeMillis() - it.updatedAt < IN_FLIGHT_STALE_MS) return@forEach
                showUnknownWrite(it.actionId)
                return@forEach
            }
            appendControlCard("RECONCILE_CARD", "核对上次发送", listOf(it.packageName.orEmpty(), "发送结果未知，请核对。"), reconcileId = it.actionId)
        }
    }

    suspend fun upsertApproval(approval: PendingApprovalEntity) {
        approvalDao.upsertApproval(approval)
    }

    suspend fun getApproval(approvalId: String): PendingApprovalEntity? =
        approvalDao.getApproval(approvalId)

    suspend fun upsertAction(action: ActionExecutionEntity) {
        approvalDao.upsertAction(action)
    }

    suspend fun getAction(actionId: String): ActionExecutionEntity? =
        approvalDao.getAction(actionId)

    suspend fun getActionByApproval(approvalId: String): ActionExecutionEntity? =
        approvalDao.getActionByApproval(approvalId)

    suspend fun upsertMemory(memory: MemoryEntity) {
        memoryDao.upsert(memory)
    }

    suspend fun getMemories(): List<MemoryEntity> = memoryDao.getAll()

    suspend fun deleteMemory(memoryId: String): Int = memoryDao.delete(memoryId)

    suspend fun appendJobTrace(trace: JobTraceEntity) {
        jobTraceDao.insert(trace)
    }

    suspend fun getJobTraces(jobId: String): List<JobTraceEntity> = jobTraceDao.getForJob(jobId)

    suspend fun countJobTraces(): Int = jobTraceDao.count()

    suspend fun deleteExpiredJobTraces(now: Long): Int = jobTraceDao.deleteExpired(now)

    suspend fun closeSkillCard(id: String, version: Int, label: String) = database.withTransaction {
        sessionDao.getItem("skill-$id-$version")?.let {
            sessionDao.upsert(it.copy(type = SessionItemType.ASSISTANT_MESSAGE, payloadJson = SessionPayloads.message(label),
                updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun upsertSkill(skill: SkillEntity) {
        skillDao.upsert(skill)
    }

    suspend fun getSkill(skillId: String, version: Int): SkillEntity? = skillDao.getSkill(skillId, version)

    suspend fun getLatestSkill(skillId: String): SkillEntity? = skillDao.getLatest(skillId)

    suspend fun getSkills(): List<SkillEntity> = skillDao.getAll()

    suspend fun countSkills(): Int = skillDao.count()

    suspend fun countSessionItems(): Int = sessionDao.count(AppIdentity.MAIN_SESSION_ID)

    suspend fun countModelCalls(): Int = modelCallDao.count()

    suspend fun countActions(): Int = approvalDao.countActions()

    suspend fun getAllApprovals(): List<com.github.kirer.agent.data.local.PendingApprovalEntity> =
        approvalDao.getAllApprovals()

    suspend fun cancelTask(jobId: String): Boolean {
        return database.withTransaction {
            val task = taskDao.getTask(jobId) ?: return@withTransaction false
            if (task.status.isTerminal || task.status == TaskStatus.NEEDS_RECONCILIATION) return@withTransaction false
            val updated = task.copy(
                status = TaskStatus.CANCELLED,
                resultSummary = "已取消",
                updatedAt = System.currentTimeMillis(),
            )
            taskDao.updateTask(updated)
            stopChildren(jobId)
            if (task.status == TaskStatus.WAITING_USER) clearPlanCard(jobId, TaskStatus.CANCELLED)
            insertEventInternal(jobId, "TASK_CANCELLED")
            upsertTaskCardInternal(jobId, task.title, TaskStatus.CANCELLED, "已取消", false)
            true
        }
    }

    private suspend fun appendMessage(type: SessionItemType, text: String): SessionItemEntity {
        return database.withTransaction {
            val item = SessionItemEntity(
                itemId = UUID.randomUUID().toString(),
                sessionId = AppIdentity.MAIN_SESSION_ID,
                sequence = nextSequence(),
                type = type,
                jobId = null,
                payloadJson = SessionPayloads.message(text),
                updatedAt = System.currentTimeMillis(),
            )
            sessionDao.upsert(item)
            item
        }
    }

    private suspend fun nextSequence(): Long {
        return (sessionDao.maxSequence(AppIdentity.MAIN_SESSION_ID) ?: 0L) + 1L
    }

    private suspend fun upsertTaskCardInternal(
        jobId: String,
        title: String,
        status: TaskStatus,
        summary: String?,
        canContinue: Boolean,
    ) {
        val itemId = "task-card-$jobId"
        val existing = sessionDao.getItem(itemId)
        val item = SessionItemEntity(
            itemId = itemId,
            sessionId = AppIdentity.MAIN_SESSION_ID,
            sequence = if (status.isTerminal) nextSequence() else existing?.sequence ?: nextSequence(),
            type = SessionItemType.TASK_CARD,
            jobId = jobId,
            payloadJson = SessionPayloads.taskCard(title, status, summary, canContinue, taskDao.getTask(jobId)?.parentJobId != null),
            updatedAt = System.currentTimeMillis(),
        )
        sessionDao.upsert(item)
    }

    private suspend fun insertEventInternal(
        jobId: String,
        eventType: String,
        payloadJson: String = "{}",
    ) {
        taskDao.insertEvent(
            TaskEventEntity(
                jobId = jobId,
                eventType = eventType,
                payloadJson = payloadJson,
                createdAt = System.currentTimeMillis(),
            ),
        )
    }
}
