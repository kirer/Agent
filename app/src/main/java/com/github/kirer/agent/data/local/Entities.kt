package com.github.kirer.agent.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.github.kirer.agent.domain.TaskStatus
import com.github.kirer.agent.domain.MemoryLayer
import com.github.kirer.agent.model.ModelTier
import com.github.kirer.agent.policy.DispatchState
import com.github.kirer.agent.policy.ReconcileStatus
import com.github.kirer.agent.policy.RiskLevel
import com.github.kirer.agent.skill.SkillLifecycleState

enum class SessionItemType {
    USER_MESSAGE,
    ASSISTANT_MESSAGE,
    TASK_CARD,
    INLINE_CONTROL_CARD,
}

@Entity(
    tableName = "session_items",
    indices = [Index(value = ["session_id", "sequence"], unique = true)],
)
data class SessionItemEntity(
    @PrimaryKey
    @ColumnInfo(name = "item_id")
    val itemId: String,
    @ColumnInfo(name = "session_id")
    val sessionId: String,
    val sequence: Long,
    val type: SessionItemType,
    @ColumnInfo(name = "job_id")
    val jobId: String?,
    @ColumnInfo(name = "card_payload_json")
    val payloadJson: String,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
)

@Entity(
    tableName = "tasks",
    indices = [
        Index(value = ["idempotency_key"], unique = true),
        Index(value = ["status"]),
    ],
)
data class TaskEntity(
    @PrimaryKey
    @ColumnInfo(name = "job_id")
    val jobId: String,
    val title: String,
    val goal: String,
    val status: TaskStatus,
    val priority: Int = 0,
    @ColumnInfo(name = "parent_job_id")
    val parentJobId: String? = null,
    @ColumnInfo(name = "depends_on_job_id")
    val dependsOnJobId: String? = null,
    @ColumnInfo(name = "profile_id")
    val profileId: String? = null,
    @ColumnInfo(name = "idempotency_key")
    val idempotencyKey: String,
    @ColumnInfo(name = "budget_json")
    val budgetJson: String,
    @ColumnInfo(name = "result_summary")
    val resultSummary: String? = null,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
)

@Entity(
    tableName = "task_events",
    indices = [Index(value = ["job_id"])],
)
data class TaskEventEntity(
    @PrimaryKey(autoGenerate = true)
    val sequence: Long = 0,
    @ColumnInfo(name = "job_id")
    val jobId: String,
    @ColumnInfo(name = "event_type")
    val eventType: String,
    @ColumnInfo(name = "payload_json")
    val payloadJson: String = "{}",
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
)

@Entity(
    tableName = "task_checkpoints",
    indices = [Index(value = ["job_id", "step"], unique = true)],
)
data class TaskCheckpointEntity(
    @PrimaryKey
    @ColumnInfo(name = "checkpoint_id")
    val checkpointId: String,
    @ColumnInfo(name = "job_id")
    val jobId: String,
    val step: Int,
    @ColumnInfo(name = "state_json")
    val stateJson: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
)

@Entity(tableName = "pending_approvals")
data class PendingApprovalEntity(
    @PrimaryKey
    @ColumnInfo(name = "approval_id")
    val approvalId: String,
    @ColumnInfo(name = "job_id")
    val jobId: String,
    @ColumnInfo(name = "action_id")
    val actionId: String,
    @ColumnInfo(name = "package_name")
    val packageName: String?,
    @ColumnInfo(name = "action_type")
    val actionType: String,
    @ColumnInfo(name = "target_fingerprint")
    val targetFingerprint: String?,
    @ColumnInfo(name = "canonical_payload_hash")
    val canonicalPayloadHash: String,
    @ColumnInfo(name = "attachment_hashes_json")
    val attachmentHashesJson: String = "[]",
    @ColumnInfo(name = "policy_version")
    val policyVersion: Int,
    @ColumnInfo(name = "expires_at")
    val expiresAt: Long,
    @ColumnInfo(name = "consumed_at")
    val consumedAt: Long? = null,
)

@Entity(
    tableName = "action_executions",
    indices = [
        Index(value = ["job_id"]),
        Index(value = ["approval_id"]),
    ],
)
data class ActionExecutionEntity(
    @PrimaryKey
    @ColumnInfo(name = "action_id")
    val actionId: String,
    @ColumnInfo(name = "job_id")
    val jobId: String,
    @ColumnInfo(name = "idempotency_key")
    val idempotencyKey: String,
    @ColumnInfo(name = "risk_level")
    val riskLevel: RiskLevel,
    @ColumnInfo(name = "action_type")
    val actionType: String,
    @ColumnInfo(name = "dispatch_state")
    val dispatchState: DispatchState,
    @ColumnInfo(name = "package_name")
    val packageName: String?,
    @ColumnInfo(name = "notification_key")
    val notificationKey: String?,
    @ColumnInfo(name = "action_index")
    val actionIndex: Int?,
    @ColumnInfo(name = "canonical_fields_json")
    val canonicalFieldsJson: String,
    @ColumnInfo(name = "attachment_hashes_json")
    val attachmentHashesJson: String = "[]",
    @ColumnInfo(name = "approval_id")
    val approvalId: String?,
    @ColumnInfo(name = "precheck_fingerprint")
    val precheckFingerprint: String?,
    @ColumnInfo(name = "reconcile_status")
    val reconcileStatus: ReconcileStatus,
    @ColumnInfo(name = "result_detail")
    val resultDetail: String?,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
)

@Entity(
    tableName = "model_calls",
    indices = [Index(value = ["job_id"])],
)
data class ModelCallEntity(
    @PrimaryKey
    @ColumnInfo(name = "call_id")
    val callId: String,
    @ColumnInfo(name = "job_id")
    val jobId: String?,
    val tier: ModelTier,
    @ColumnInfo(name = "model_id")
    val modelId: String,
    @ColumnInfo(name = "input_tokens")
    val inputTokens: Int,
    @ColumnInfo(name = "output_tokens")
    val outputTokens: Int,
    @ColumnInfo(name = "latency_ms")
    val latencyMs: Long,
    @ColumnInfo(name = "estimated_cost")
    val estimatedCost: Double,
    val redacted: Boolean,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
)

@Entity(
    tableName = "memories",
    indices = [Index(value = ["layer"]), Index(value = ["domain"])],
)
data class MemoryEntity(
    @PrimaryKey
    @ColumnInfo(name = "memory_id")
    val memoryId: String,
    val layer: MemoryLayer,
    val domain: String,
    val source: String,
    val content: String,
    val confidence: Double,
    @ColumnInfo(name = "evidence_count")
    val evidenceCount: Int,
    @ColumnInfo(name = "expires_at")
    val expiresAt: Long? = null,
    val sensitive: Boolean = false,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
)

@Entity(
    tableName = "job_traces",
    indices = [Index(value = ["job_id"])],
)
data class JobTraceEntity(
    @PrimaryKey
    @ColumnInfo(name = "trace_id")
    val traceId: String,
    @ColumnInfo(name = "job_id")
    val jobId: String,
    val step: Int,
    val kind: String,
    @ColumnInfo(name = "input_summary")
    val inputSummary: String,
    @ColumnInfo(name = "output_summary")
    val outputSummary: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "expires_at")
    val expiresAt: Long? = null,
)

@Entity(
    tableName = "skills",
    primaryKeys = ["skill_id", "version"],
    indices = [Index(value = ["lifecycle_state"])],
)
data class SkillEntity(
    @ColumnInfo(name = "skill_id")
    val skillId: String,
    val version: Int,
    val name: String,
    @ColumnInfo(name = "lifecycle_state")
    val lifecycleState: SkillLifecycleState,
    @ColumnInfo(name = "app_version_range")
    val appVersionRange: String,
    @ColumnInfo(name = "input_schema_json")
    val inputSchemaJson: String,
    @ColumnInfo(name = "output_bindings_json")
    val outputBindingsJson: String,
    @ColumnInfo(name = "steps_json")
    val stepsJson: String,
    @ColumnInfo(name = "dry_run_passed")
    val dryRunPassed: Boolean,
    @ColumnInfo(name = "fail_streak")
    val failStreak: Int,
    @ColumnInfo(name = "dry_run_stop_step")
    val dryRunStopStep: Int,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
)
