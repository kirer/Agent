package com.github.kirer.agent.policy

import com.github.kirer.agent.data.AgentRepository
import com.github.kirer.agent.data.local.ActionExecutionEntity
import com.github.kirer.agent.data.local.PendingApprovalEntity
import com.github.kirer.agent.notification.DispatchOutcome
import com.github.kirer.agent.notification.NotificationCandidate
import com.github.kirer.agent.notification.NotificationDriver
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

sealed interface ApprovalRequestOutcome {
    data class Created(
        val approvalId: String,
        val actionId: String,
        val title: String,
        val replyText: String,
        val riskLevel: RiskLevel,
        val expiresAt: Long,
    ) : ApprovalRequestOutcome

    data class DraftRequired(val reason: String) : ApprovalRequestOutcome
    data class Rejected(val reason: String) : ApprovalRequestOutcome
}

sealed interface ApprovalOutcome {
    data class Dispatched(val actionId: String, val detail: String) : ApprovalOutcome
    data class NeedsReconciliation(val actionId: String, val reason: String) : ApprovalOutcome
    data class Rejected(val reason: String) : ApprovalOutcome
    data class Failed(val reason: String) : ApprovalOutcome
}

class ApprovalManager(
    private val repository: AgentRepository,
    private val notificationDriver: NotificationDriver,
) {
    suspend fun requestNotificationReply(
        candidate: NotificationCandidate,
        replyText: String,
    ): ApprovalRequestOutcome {
        val action = candidate.remoteInputAction
            ?: return ApprovalRequestOutcome.DraftRequired("该通知没有 RemoteInput，已生成草稿")
        val evaluation = PolicyEngine.evaluate(PolicyEngine.ACTION_NOTIFICATION_REPLY)
        if (evaluation.decision != PolicyDecision.REQUIRE_APPROVAL) {
            return ApprovalRequestOutcome.Rejected("策略不允许通知回复")
        }
        val now = System.currentTimeMillis()
        val actionId = UUID.randomUUID().toString()
        val approvalId = UUID.randomUUID().toString()
        val jobId = "notification-$actionId"
        val fingerprint = notificationDriver.fingerprint(candidate, action)
        val fields = linkedMapOf(
            "notificationKey" to candidate.key,
            "notificationTitle" to candidate.title,
            "actionTitle" to action.title,
            "resultKey" to action.resultKey.orEmpty(),
            "replyText" to replyText,
        )
        val payload = CanonicalApprovalPayload(
            packageName = candidate.packageName,
            actionType = PolicyEngine.ACTION_NOTIFICATION_REPLY,
            targetFingerprint = fingerprint,
            fields = fields,
            attachmentHashes = emptyList(),
            policyVersion = POLICY_VERSION,
        )
        val payloadHash = ApprovalCanonicalizer.hash(payload)
        val expiresAt = now + APPROVAL_TTL_MILLIS
        val execution = ActionExecutionEntity(
            actionId = actionId,
            jobId = jobId,
            idempotencyKey = "notification-reply-$actionId",
            riskLevel = evaluation.riskLevel,
            actionType = PolicyEngine.ACTION_NOTIFICATION_REPLY,
            dispatchState = DispatchState.PREPARED,
            packageName = candidate.packageName,
            notificationKey = candidate.key,
            actionIndex = action.index,
            canonicalFieldsJson = JSONObject(fields).toString(),
            attachmentHashesJson = "[]",
            approvalId = approvalId,
            precheckFingerprint = fingerprint,
            reconcileStatus = ReconcileStatus.NONE,
            resultDetail = null,
            createdAt = now,
            updatedAt = now,
        )
        val approval = PendingApprovalEntity(
            approvalId = approvalId,
            jobId = jobId,
            actionId = actionId,
            packageName = candidate.packageName,
            actionType = PolicyEngine.ACTION_NOTIFICATION_REPLY,
            targetFingerprint = fingerprint,
            canonicalPayloadHash = payloadHash,
            attachmentHashesJson = "[]",
            policyVersion = POLICY_VERSION,
            expiresAt = expiresAt,
            consumedAt = null,
        )
        repository.upsertAction(execution)
        repository.upsertApproval(approval)
        return ApprovalRequestOutcome.Created(
            approvalId = approvalId,
            actionId = actionId,
            title = candidate.title,
            replyText = replyText,
            riskLevel = evaluation.riskLevel,
            expiresAt = expiresAt,
        )
    }

    suspend fun approve(approvalId: String, source: ApprovalSource): ApprovalOutcome {
        if (source != ApprovalSource.UI_CARD) {
            return ApprovalOutcome.Rejected("批准来源无效")
        }
        val approval = repository.getApproval(approvalId)
            ?: return ApprovalOutcome.Rejected("审批不存在")
        val now = System.currentTimeMillis()
        if (approval.consumedAt != null) return ApprovalOutcome.Rejected("审批已使用")
        if (now > approval.expiresAt) return ApprovalOutcome.Rejected("审批已过期")
        val execution = repository.getActionByApproval(approvalId)
            ?: return ApprovalOutcome.Rejected("动作不存在")
        if (execution.dispatchState != DispatchState.PREPARED) {
            return ApprovalOutcome.Rejected("动作状态不允许批准")
        }
        val currentHash = ApprovalCanonicalizer.hash(payloadFrom(execution, approval.policyVersion))
        if (currentHash != approval.canonicalPayloadHash) {
            repository.upsertAction(
                execution.copy(
                    dispatchState = DispatchState.FAILED,
                    resultDetail = "审批哈希失效",
                    updatedAt = now,
                ),
            )
            return ApprovalOutcome.Rejected("审批内容已变化，旧审批失效")
        }
        repository.upsertApproval(approval.copy(consumedAt = now))
        val fields = readFields(execution.canonicalFieldsJson)
        val replyText = fields["replyText"].orEmpty()
        return when (val result = notificationDriver.dispatchReply(execution, replyText)) {
            is DispatchOutcome.Dispatched -> {
                repository.upsertAction(
                    execution.copy(
                        dispatchState = DispatchState.DISPATCHED_UNKNOWN,
                        reconcileStatus = ReconcileStatus.PENDING,
                        resultDetail = result.detail,
                        updatedAt = now,
                    ),
                )
                ApprovalOutcome.Dispatched(execution.actionId, result.detail)
            }

            is DispatchOutcome.Aborted -> {
                repository.upsertAction(
                    execution.copy(
                        dispatchState = DispatchState.ABORTED,
                        reconcileStatus = ReconcileStatus.NEEDS_RECONCILIATION,
                        resultDetail = result.reason,
                        updatedAt = now,
                    ),
                )
                ApprovalOutcome.NeedsReconciliation(execution.actionId, result.reason)
            }

            is DispatchOutcome.Failed -> {
                repository.upsertAction(
                    execution.copy(
                        dispatchState = DispatchState.FAILED,
                        resultDetail = result.reason,
                        updatedAt = now,
                    ),
                )
                ApprovalOutcome.Failed(result.reason)
            }
        }
    }

    suspend fun reject(approvalId: String, source: ApprovalSource): ApprovalOutcome {
        if (source != ApprovalSource.UI_CARD) return ApprovalOutcome.Rejected("拒绝来源无效")
        val approval = repository.getApproval(approvalId)
            ?: return ApprovalOutcome.Rejected("审批不存在")
        val execution = repository.getActionByApproval(approvalId)
            ?: return ApprovalOutcome.Rejected("动作不存在")
        val now = System.currentTimeMillis()
        if (approval.consumedAt == null) {
            repository.upsertApproval(approval.copy(consumedAt = now))
        }
        repository.upsertAction(
            execution.copy(
                dispatchState = DispatchState.FAILED,
                resultDetail = "用户拒绝",
                updatedAt = now,
            ),
        )
        return ApprovalOutcome.Rejected("已拒绝")
    }

    suspend fun resolveReconciliation(actionId: String, sent: Boolean): ApprovalOutcome {
        val execution = repository.getAction(actionId)
            ?: return ApprovalOutcome.Failed("动作不存在")
        val now = System.currentTimeMillis()
        val updated = if (sent) {
            execution.copy(
                dispatchState = DispatchState.CONFIRMED,
                reconcileStatus = ReconcileStatus.CONFIRMED_SENT,
                resultDetail = "用户确认已发送",
                updatedAt = now,
            )
        } else {
            execution.copy(
                dispatchState = DispatchState.FAILED,
                reconcileStatus = ReconcileStatus.CONFIRMED_NOT_SENT,
                resultDetail = "用户确认未发送",
                updatedAt = now,
            )
        }
        repository.upsertAction(updated)
        return ApprovalOutcome.Dispatched(actionId, updated.resultDetail.orEmpty())
    }

    private fun payloadFrom(
        action: ActionExecutionEntity,
        policyVersion: Int,
    ): CanonicalApprovalPayload {
        return CanonicalApprovalPayload(
            packageName = action.packageName,
            actionType = action.actionType,
            targetFingerprint = action.precheckFingerprint,
            fields = readFields(action.canonicalFieldsJson),
            attachmentHashes = readAttachments(action.attachmentHashesJson),
            policyVersion = policyVersion,
        )
    }

    private fun readFields(raw: String): Map<String, String> {
        return runCatching {
            val json = JSONObject(raw)
            val keys = json.keys()
            val result = linkedMapOf<String, String>()
            while (keys.hasNext()) {
                val key = keys.next()
                result[key] = json.optString(key)
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun readAttachments(raw: String): List<String> {
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) add(array.getString(index))
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        const val POLICY_VERSION = 1
        const val APPROVAL_TTL_MILLIS = 5 * 60 * 1000L
    }
}
