package com.github.kirer.agent.data

import androidx.room.withTransaction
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
            appendAssistantMessage("今天想让我帮你做什么？\n试试「帮我查咖啡机价格」或「记住我喜欢浅烘咖啡」。")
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
                itemId = UUID.randomUUID().toString(),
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
    ): TaskEntity {
        return database.withTransaction {
            val now = System.currentTimeMillis()
            val task = TaskEntity(
                jobId = jobId,
                title = title,
                goal = goal,
                status = TaskStatus.QUEUED,
                priority = 0,
                idempotencyKey = idempotencyKey,
                budgetJson = budget.toJson(),
                resultSummary = null,
                createdAt = now,
                updatedAt = now,
            )
            taskDao.insertTask(task)
            insertEventInternal(jobId, "TASK_CREATED", JSONObject().put("title", title).toString())
            upsertTaskCardInternal(jobId, title, TaskStatus.QUEUED, null, false)
            task
        }
    }

    suspend fun transition(jobId: String, from: Set<TaskStatus>, status: TaskStatus, summary: String): Boolean =
        database.withTransaction {
            val task = taskDao.getTask(jobId) ?: return@withTransaction false
            if (task.status.isTerminal || task.status !in from) return@withTransaction false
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

    suspend fun recordModelCall(call: ModelCallEntity) {
        modelCallDao.insert(call)
    }

    suspend fun getTask(jobId: String): TaskEntity? = taskDao.getTask(jobId)

    suspend fun getTasks(): List<TaskEntity> = taskDao.getAllTasks()

    suspend fun getActiveTask(): TaskEntity? = taskDao.getActiveTask()

    suspend fun getActiveTasks(): List<TaskEntity> = taskDao.getActiveTasks()

    suspend fun getRunningTasks(): List<TaskEntity> = taskDao.getRunningTasks()

    suspend fun productResults(): Int = taskDao.productResults()

    suspend fun getEvents(jobId: String): List<TaskEventEntity> = taskDao.getEvents(jobId)

    suspend fun getCheckpoints(jobId: String): List<TaskCheckpointEntity> =
        taskDao.getCheckpoints(jobId)

    suspend fun latestCheckpoint(jobId: String): TaskCheckpointEntity? =
        taskDao.latestCheckpoint(jobId)

    suspend fun getModelCalls(jobId: String): List<ModelCallEntity> =
        modelCallDao.getCallsForJob(jobId)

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
            if (task.status.isTerminal) return@withTransaction false
            val updated = task.copy(
                status = TaskStatus.CANCELLED,
                resultSummary = "已取消",
                updatedAt = System.currentTimeMillis(),
            )
            taskDao.updateTask(updated)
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
            sequence = existing?.sequence ?: nextSequence(),
            type = SessionItemType.TASK_CARD,
            jobId = jobId,
            payloadJson = SessionPayloads.taskCard(title, status, summary, canContinue),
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
