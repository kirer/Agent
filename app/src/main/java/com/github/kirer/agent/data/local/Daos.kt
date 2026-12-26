package com.github.kirer.agent.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Query("SELECT * FROM session_items WHERE session_id = :sessionId ORDER BY sequence ASC")
    fun observeSession(sessionId: String): Flow<List<SessionItemEntity>>

    @Query("SELECT * FROM session_items WHERE item_id = :itemId LIMIT 1")
    suspend fun getItem(itemId: String): SessionItemEntity?

    @Query("SELECT MAX(sequence) FROM session_items WHERE session_id = :sessionId")
    suspend fun maxSequence(sessionId: String): Long?

    @Query("SELECT COUNT(*) FROM session_items WHERE session_id = :sessionId")
    suspend fun count(sessionId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: SessionItemEntity)
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY created_at ASC")
    fun observeTasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks ORDER BY created_at ASC")
    suspend fun getAllTasks(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE job_id = :jobId LIMIT 1")
    suspend fun getTask(jobId: String): TaskEntity?

    @Query(
        "SELECT * FROM tasks WHERE parent_job_id IS NULL AND status IN " +
            "('QUEUED','RUNNING','WAITING_RESOURCE','WAITING_USER','PAUSED_BY_USER'," +
            "'CHECKPOINTED','RECOVERING','NEEDS_RECONCILIATION') " +
            "ORDER BY created_at ASC LIMIT 1",
    )
    suspend fun getActiveTask(): TaskEntity?

    @Query(
        "SELECT * FROM tasks WHERE parent_job_id IS NULL AND status IN " +
            "('QUEUED','RUNNING','WAITING_RESOURCE','WAITING_USER','PAUSED_BY_USER'," +
            "'CHECKPOINTED','RECOVERING','NEEDS_RECONCILIATION') " +
            "ORDER BY created_at ASC",
    )
    suspend fun getActiveTasks(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE parent_job_id IS NULL AND status IN ('RUNNING','RECOVERING') ORDER BY created_at ASC")
    suspend fun getRunningTasks(): List<TaskEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTask(task: TaskEntity)

    @Update
    suspend fun updateTask(task: TaskEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEvent(event: TaskEventEntity)

    @Query("SELECT COUNT(DISTINCT job_id) FROM task_events WHERE event_type = :event")
    suspend fun countResults(event: String): Int

    @Query("SELECT * FROM tasks WHERE parent_job_id = :id")
    suspend fun children(id: String): List<TaskEntity>

    @Query("""SELECT t.* FROM tasks t JOIN tasks anchorTask ON anchorTask.job_id = :jobId
        WHERE t.parent_job_id IS NULL AND (t.created_at < anchorTask.created_at OR
        (t.created_at = anchorTask.created_at AND t.rowid < anchorTask.rowid))
        ORDER BY t.created_at DESC, t.rowid DESC LIMIT 5""")
    suspend fun recentTurns(jobId: String): List<TaskEntity>

    @Query("SELECT * FROM task_events WHERE job_id = :jobId ORDER BY sequence ASC")
    suspend fun getEvents(jobId: String): List<TaskEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCheckpoint(checkpoint: TaskCheckpointEntity)

    @Query("SELECT * FROM task_checkpoints WHERE job_id = :jobId ORDER BY step DESC LIMIT 1")
    suspend fun latestCheckpoint(jobId: String): TaskCheckpointEntity?

    @Query("SELECT * FROM task_checkpoints WHERE job_id = :jobId ORDER BY step ASC")
    suspend fun getCheckpoints(jobId: String): List<TaskCheckpointEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertApproval(approval: PendingApprovalEntity)

    @Query("SELECT * FROM pending_approvals ORDER BY expires_at ASC")
    fun observeApprovals(): Flow<List<PendingApprovalEntity>>
}

@Dao
interface ModelCallDao {
    @Query("SELECT COALESCE(SUM(input_tokens + output_tokens),0) FROM model_calls WHERE created_at >= :since")
    suspend fun tokensSince(since: Long): Long

    @Insert
    suspend fun insert(call: ModelCallEntity)

    @Query("SELECT * FROM model_calls ORDER BY created_at ASC")
    fun observeCalls(): Flow<List<ModelCallEntity>>

    @Query("SELECT * FROM model_calls WHERE job_id = :jobId ORDER BY created_at ASC")
    suspend fun getCallsForJob(jobId: String): List<ModelCallEntity>

    @Query("SELECT COUNT(*) FROM model_calls")
    suspend fun count(): Int
}

data class PendingReply(val ciphertext: String, val expiresAt: Long)

@Dao
interface ApprovalDao {
    @Query("""SELECT a.canonical_fields_json AS ciphertext, p.expires_at AS expiresAt
        FROM pending_approvals p JOIN action_executions a ON a.action_id = p.action_id
        WHERE p.approval_id = :id AND a.approval_id = :id AND p.consumed_at IS NULL
        AND a.action_type = 'NOTIFICATION_REPLY' AND a.dispatch_state = 'PREPARED'""")
    fun observeReply(id: String): Flow<PendingReply?>


    @Query("SELECT * FROM action_executions WHERE dispatch_state = 'DISPATCHED_UNKNOWN'")
    suspend fun unknown(): List<ActionExecutionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertApproval(approval: PendingApprovalEntity)

    @Query("SELECT * FROM pending_approvals WHERE approval_id = :approvalId LIMIT 1")
    suspend fun getApproval(approvalId: String): PendingApprovalEntity?

    @Query("SELECT * FROM pending_approvals ORDER BY expires_at ASC")
    fun observeApprovals(): Flow<List<PendingApprovalEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAction(action: ActionExecutionEntity)

    @Query("SELECT * FROM action_executions WHERE action_id = :actionId LIMIT 1")
    suspend fun getAction(actionId: String): ActionExecutionEntity?

    @Query("SELECT * FROM action_executions WHERE approval_id = :approvalId LIMIT 1")
    suspend fun getActionByApproval(approvalId: String): ActionExecutionEntity?

    @Query("SELECT * FROM action_executions ORDER BY created_at ASC")
    fun observeActions(): Flow<List<ActionExecutionEntity>>

    @Query("SELECT COUNT(*) FROM action_executions")
    suspend fun countActions(): Int

    @Query("SELECT * FROM pending_approvals ORDER BY expires_at ASC")
    suspend fun getAllApprovals(): List<PendingApprovalEntity>
}

@Dao
interface MemoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(memory: MemoryEntity)

    @Query("SELECT * FROM memories ORDER BY layer ASC, created_at ASC")
    fun observeMemories(): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM memories ORDER BY created_at DESC")
    suspend fun getAll(): List<MemoryEntity>

    @Query("DELETE FROM memories WHERE memory_id = :memoryId")
    suspend fun delete(memoryId: String): Int
}

@Dao
interface JobTraceDao {
    @Insert
    suspend fun insert(trace: JobTraceEntity)

    @Query("SELECT * FROM job_traces WHERE job_id = :jobId ORDER BY step ASC, created_at ASC")
    suspend fun getForJob(jobId: String): List<JobTraceEntity>

    @Query("SELECT COUNT(*) FROM job_traces")
    suspend fun count(): Int

    @Query("DELETE FROM job_traces WHERE expires_at IS NOT NULL AND expires_at < :now")
    suspend fun deleteExpired(now: Long): Int
}

@Dao
interface SkillDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(skill: SkillEntity)

    @Query("SELECT * FROM skills WHERE skill_id = :skillId AND version = :version LIMIT 1")
    suspend fun getSkill(skillId: String, version: Int): SkillEntity?

    @Query("SELECT * FROM skills WHERE skill_id = :skillId ORDER BY version DESC LIMIT 1")
    suspend fun getLatest(skillId: String): SkillEntity?

    @Query("SELECT * FROM skills ORDER BY skill_id ASC, version DESC")
    suspend fun getAll(): List<SkillEntity>

    @Query("SELECT COUNT(*) FROM skills")
    suspend fun count(): Int
}
