package com.github.kirer.agent.notification

import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.github.kirer.agent.data.local.ActionExecutionEntity
import com.github.kirer.agent.policy.ApprovalCanonicalizer

class NotificationDriver(private val context: Context) {
    fun listReplyable(): List<NotificationCandidate> {
        return AgentNotificationListenerService.currentCandidates()
            .filter { it.remoteInputAction != null }
    }

    fun listCandidates(): List<NotificationCandidate> {
        return AgentNotificationListenerService.currentCandidates()
            .filter { it.actions.isNotEmpty() }
    }

    fun findCandidate(key: String): NotificationCandidate? {
        return AgentNotificationListenerService.currentCandidates().firstOrNull { it.key == key }
    }

    fun fingerprint(candidate: NotificationCandidate, action: NotificationActionCandidate): String {
        return ApprovalCanonicalizer.targetFingerprint(
            notificationKey = candidate.key,
            packageName = candidate.packageName,
            actionIndex = action.index,
            actionTitle = action.title,
            resultKey = action.resultKey.orEmpty(),
        )
    }

    fun dispatchReply(action: ActionExecutionEntity, replyText: String): DispatchOutcome {
        val key = action.notificationKey ?: return DispatchOutcome.Aborted("缺少通知 key")
        val candidate = findCandidate(key) ?: return DispatchOutcome.Aborted("目标通知已不存在")
        val actionIndex = action.actionIndex ?: return DispatchOutcome.Failed("缺少动作索引")
        val candidateAction = candidate.actions.getOrNull(actionIndex)
            ?: return DispatchOutcome.Aborted("动作索引已失效")
        if (!candidateAction.hasRemoteInput) {
            return DispatchOutcome.Aborted("RemoteInput 不可用")
        }
        val currentFingerprint = fingerprint(candidate, candidateAction)
        if (currentFingerprint != action.precheckFingerprint) {
            return DispatchOutcome.Aborted("派发前指纹已变化")
        }
        val statusBarNotification = AgentNotificationListenerService.findStatusBarNotification(key)
            ?: return DispatchOutcome.Aborted("目标通知已不存在")
        val realAction = statusBarNotification.notification.actions?.getOrNull(actionIndex)
            ?: return DispatchOutcome.Aborted("通知动作已不存在")
        val remoteInputs = realAction.remoteInputs
            ?: return DispatchOutcome.Aborted("RemoteInput 不可用")
        val resultKey = candidateAction.resultKey
            ?: remoteInputs.firstOrNull()?.resultKey
            ?: return DispatchOutcome.Aborted("缺少 RemoteInput resultKey")
        val intent = Intent()
        val results = Bundle().apply { putCharSequence(resultKey, replyText) }
        RemoteInput.addResultsToIntent(remoteInputs, intent, results)
        return runCatching {
            realAction.actionIntent.send(context, 0, intent)
            DispatchOutcome.Dispatched("RemoteInput 回复已提交，等待核对")
        }.getOrElse { error ->
            DispatchOutcome.Failed("${error.javaClass.simpleName}: ${error.message}")
        }
    }
}
