package com.github.kirer.agent.notification

import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.github.kirer.agent.data.local.ActionExecutionEntity
import com.github.kirer.agent.data.settings.AppSettings
import com.github.kirer.agent.execution.SafetyGuard
import com.github.kirer.agent.policy.ApprovalCanonicalizer
import com.github.kirer.agent.runtime.AppAccess

class NotificationDriver(private val context: Context, private val settings: AppSettings) {
    private fun allowedPackages(): Set<String> {
        val rules = settings.appRules
        return AppAccess.targets(settings.allowedApps).values.toSet() - rules.customDenied -
            (SafetyGuard.DEFAULT_PROTECTED - rules.allowProtected)
    }

    private val selection = NotificationSelection(android.os.SystemClock::elapsedRealtime)

    internal fun listCandidates(): NotificationSnapshot<NotificationSummary> {
        val snapshot = AgentNotificationListenerService.snapshot(allowedPackages()) {
            it.toCandidate(includeBodyHash = false)
        }
        return NotificationSnapshot(selection.publish(snapshot.items), snapshot.status)
    }

    fun candidateById(id: String): NotificationCandidate? = selection.resolve(id) { key ->
        val item = AgentNotificationListenerService.snapshot(allowedPackages(), key) { it }.items.singleOrNull()
        runCatching { item?.toCandidate() }.getOrNull()
    }

    fun dispatchReply(action: ActionExecutionEntity, replyText: String): DispatchOutcome {
        val key = action.notificationKey ?: return DispatchOutcome.Aborted("缺少通知 key")
        val actionIndex = action.actionIndex ?: return DispatchOutcome.Aborted("缺少动作索引")
        val pkg = action.packageName?.takeIf { it in allowedPackages() }
            ?: return DispatchOutcome.Aborted("目标应用未授权")
        val snapshot = AgentNotificationListenerService.snapshot(setOf(pkg), key) { it }.items.singleOrNull()
            ?: return DispatchOutcome.Aborted("目标通知已不存在或无法确认")
        val candidate = runCatching { snapshot.toCandidate() }.getOrNull()
            ?: return DispatchOutcome.Aborted("无法读取通知身份")
        val fingerprint = ApprovalCanonicalizer.targetFingerprint(candidate, actionIndex)
            ?: return DispatchOutcome.Aborted("无法确认通知会话或回复动作")
        if (fingerprint != action.precheckFingerprint) {
            return DispatchOutcome.Aborted("派发前指纹已变化")
        }
        val realAction = snapshot.notification.actions?.getOrNull(actionIndex)
            ?: return DispatchOutcome.Aborted("通知动作已不存在")
        val pendingIntent = realAction.actionIntent ?: return DispatchOutcome.Aborted("缺少回复目标")
        val remoteInputs = realAction.remoteInputs ?: return DispatchOutcome.Aborted("RemoteInput 不可用")
        val resultKey = remoteInputs.singleOrNull()?.takeIf { it.allowFreeFormInput }?.resultKey
            ?: return DispatchOutcome.Aborted("无法确认 RemoteInput resultKey")
        val intent = Intent()
        val results = Bundle().apply { putCharSequence(resultKey, replyText) }
        RemoteInput.addResultsToIntent(remoteInputs, intent, results)
        return runCatching {
            pendingIntent.send(context, 0, intent)
            DispatchOutcome.Dispatched("RemoteInput 回复已提交，等待核对")
        }.getOrElse { error ->
            DispatchOutcome.Failed("${error.javaClass.simpleName}")
        }
    }
}
