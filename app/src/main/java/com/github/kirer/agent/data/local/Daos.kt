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
        "SELECT * FROM tasks WHERE status IN " +
            "('QUEUED','RUNNING','WAITING_RESOURCE','WAITING_USER','PAUSED_BY_USER'," +
            "'CHECKPOINTED','RECOVERING','NEEDS_RECONCILIATION') " +
            "ORDER BY created_at ASC LIMIT 1",
    )
    suspend fun getActiveTask(): TaskEntity?

    @Query("SELECT * FROM tasks WHERE status IN ('RUNNING','RECOVERING') ORDER BY created_at ASC")
    suspend fun getRunningTasks(): List<TaskEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTask(task: TaskEntity)

    @Update
    suspend fun updateTask(task: TaskEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEvent(event: TaskEventEntity)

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
    @Insert
    suspend fun insert(call: ModelCallEntity)

    @Query("SELECT * FROM model_calls ORDER BY created_at ASC")
    fun observeCalls(): Flow<List<ModelCallEntity>>

    @Query("SELECT * FROM model_calls WHERE job_id = :jobId ORDER BY created_at ASC")
    suspend fun getCallsForJob(jobId: String): List<ModelCallEntity>
}

@Dao
interface ApprovalDao {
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
}
