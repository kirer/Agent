package com.github.kirer.agent.policy

import androidx.room.withTransaction
import com.github.kirer.agent.data.local.AgentDatabase
import com.github.kirer.agent.data.AgentRepository
import com.github.kirer.agent.data.local.ActionExecutionEntity
import com.github.kirer.agent.data.local.PendingApprovalEntity
import com.github.kirer.agent.notification.DispatchOutcome
import com.github.kirer.agent.notification.NotificationCandidate
import com.github.kirer.agent.notification.NotificationDriver
import com.github.kirer.agent.runtime.TaskIdleTimeout
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

sealed interface ApprovalRequestOutcome {
    data class Created(
        val approvalId: String,
        val actionId: String,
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
    private val displayClicks = DisplayClicks()

    internal fun decideDisplayStep(token: String, approved: Boolean, source: ApprovalSource) =
        displayClicks.decide(token, approved, source)

    internal suspend fun requestDisplayStep(
        database: AgentDatabase, owner: String?, pkg: String, displayId: Int, label: String, detail: String,
    ): Boolean {
        val now = System.currentTimeMillis()
        val actionId = UUID.randomUUID().toString()
        val jobId = owner ?: "probe-$actionId"
        val fingerprint = ApprovalCanonicalizer.sha256("$jobId\n$displayId\n$actionId\n$detail")
        val fields = mapOf("display" to displayId.toString(), "step" to label)
        val type = PolicyEngine.ACTION_VIRTUAL_DISPLAY_CONTROL
        val hash = ApprovalCanonicalizer.hash(CanonicalApprovalPayload(
            pkg, type, fingerprint, fields, policyVersion = POLICY_VERSION,
        ))
        val approvalId = "step:${UUID.randomUUID()}:$hash"
        val action = ActionExecutionEntity(
            actionId = actionId, jobId = jobId, idempotencyKey = "step-$actionId",
            riskLevel = RiskLevel.LOCAL_WRITE, actionType = type, dispatchState = DispatchState.PREPARED,
            packageName = pkg, notificationKey = null, actionIndex = null,
            canonicalFieldsJson = JSONObject(fields).toString(), approvalId = approvalId,
            precheckFingerprint = fingerprint, reconcileStatus = ReconcileStatus.NONE,
            resultDetail = null, createdAt = now, updatedAt = now,
        )
        val approval = PendingApprovalEntity(
            approvalId = approvalId, jobId = jobId, actionId = actionId, packageName = pkg,
            actionType = type, targetFingerprint = fingerprint, canonicalPayloadHash = hash,
            policyVersion = POLICY_VERSION, expiresAt = now + APPROVAL_TTL_MILLIS,
        )
        repository.upsertAction(action)
        repository.upsertApproval(approval)
        val approved = displayClicks.await(approvalId, approval.expiresAt) {
            repository.appendControlCard("APPROVAL_CARD", "每步确认", listOf(
                pkg, "虚拟屏 $displayId", label, "仅本次有效，5 分钟后过期",
            ), approvalId = approvalId, packageName = pkg)
        }
        // Claim and record the permission atomically so recovery never treats it as an unknown send.
        return database.withTransaction {
            if (!repository.claimApproval(approval, action, approved) || !approved) return@withTransaction false
            repository.upsertAction(action.copy(
                dispatchState = DispatchState.CONFIRMED, resultDetail = "已批准本次虚拟屏操作",
                updatedAt = System.currentTimeMillis(),
            ))
            true
        }
    }

    suspend fun requestNotificationReply(
        candidate: NotificationCandidate,
        replyText: String,
    ): ApprovalRequestOutcome {
        val action = candidate.remoteInputAction
            ?: return ApprovalRequestOutcome.DraftRequired("该通知没有 RemoteInput")
        val evaluation = PolicyEngine.evaluate(PolicyEngine.ACTION_NOTIFICATION_REPLY)
        if (evaluation.decision != PolicyDecision.REQUIRE_APPROVAL) {
            return ApprovalRequestOutcome.Rejected("策略不允许通知回复")
        }
        val now = System.currentTimeMillis()
        val actionId = UUID.randomUUID().toString()
        val approvalId = UUID.randomUUID().toString()
        val jobId = "notification-$actionId"
        val fingerprint = ApprovalCanonicalizer.targetFingerprint(candidate, action.index)
            ?: return ApprovalRequestOutcome.Rejected("无法确认通知会话或回复动作")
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
            notificationKey = null,
            actionIndex = action.index,
            canonicalFieldsJson = encodeReply(fields)
                ?: return ApprovalRequestOutcome.Rejected("无法加密回复内容"),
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
        if (approval.actionType != PolicyEngine.ACTION_NOTIFICATION_REPLY) return ApprovalOutcome.Rejected("审批类型无效")
        val now = System.currentTimeMillis()
        if (approval.consumedAt != null) return ApprovalOutcome.Rejected("审批已使用")
        if (now > approval.expiresAt) return ApprovalOutcome.Rejected("审批已过期")
        val execution = repository.getActionByApproval(approvalId)
            ?: return ApprovalOutcome.Rejected("动作不存在")
        if (execution.dispatchState != DispatchState.PREPARED) {
            return ApprovalOutcome.Rejected("动作状态不允许批准")
        }
        val fields = decodeReply(execution.canonicalFieldsJson)
            ?: return ApprovalOutcome.Rejected("审批内容不可用，请重新申请")
        val payload = CanonicalApprovalPayload(
            execution.packageName, execution.actionType, execution.precheckFingerprint, fields,
            readAttachments(execution.attachmentHashesJson), POLICY_VERSION,
        )
        if (ApprovalCanonicalizer.hash(payload) != approval.canonicalPayloadHash) {
            return ApprovalOutcome.Rejected("审批内容已变化，旧审批失效")
        }
        if (!repository.claimApproval(approval, execution, true)) return ApprovalOutcome.Rejected("审批已失效")
        val cleared = execution.clearReply()
        val target = cleared.copy(notificationKey = fields.getValue("notificationKey"))
        return when (val result = notificationDriver.dispatchReply(target, fields.getValue("replyText"))) {
            is DispatchOutcome.Dispatched -> {
                repository.upsertAction(
                    cleared.copy(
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
                    cleared.copy(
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
                    cleared.copy(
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
        if (!repository.claimApproval(approval, execution, false)) return ApprovalOutcome.Rejected("审批已失效")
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
        if (!repository.reconcileOnce(execution, updated)) return ApprovalOutcome.Failed("核对已结束")
        return ApprovalOutcome.Dispatched(actionId, updated.resultDetail.orEmpty())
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

// Only the coroutine that prepared this exact card can resume. Process death drops the waiter.
internal class DisplayClicks {
    private val waiting = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()

    suspend fun await(token: String, expiresAt: Long, show: suspend () -> Unit): Boolean {
        val click = CompletableDeferred<Boolean>()
        check(waiting.putIfAbsent(token, click) == null)
        val idle = currentCoroutineContext()[TaskIdleTimeout]
        idle?.beginHumanWait()
        return try {
            show()
            withTimeoutOrNull(expiresAt - System.currentTimeMillis()) { click.await() } == true
        } finally {
            idle?.endHumanWait()
            waiting.remove(token)
        }
    }

    fun decide(token: String, approved: Boolean, source: ApprovalSource): Boolean =
        source == ApprovalSource.UI_CARD && waiting[token]?.complete(approved) == true
}
