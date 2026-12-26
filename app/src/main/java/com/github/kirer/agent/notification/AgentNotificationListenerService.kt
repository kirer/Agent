package com.github.kirer.agent.notification

import android.app.Notification
import android.app.PendingIntent
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.LruCache
import java.util.UUID

class AgentNotificationListenerService : NotificationListenerService() {
    companion object {
        @Volatile
        private var instance: AgentNotificationListenerService? = null

        @Volatile
        var connected: Boolean = false
            private set

        fun currentCandidates(): List<NotificationCandidate> = instance?.snapshot().orEmpty()

        fun findStatusBarNotification(key: String): StatusBarNotification? {
            return runCatching {
                instance?.activeNotifications?.singleOrNull { it.key == key }
            }.getOrNull()
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        connected = true
    }

    override fun onListenerDisconnected() {
        connected = false
        instance = null
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        connected = false
        instance = null
        super.onDestroy()
    }

    private fun snapshot(): List<NotificationCandidate> {
        return runCatching {
            val notifications = activeNotifications ?: return emptyList()
            notifications.map { it.toCandidate() }
        }.getOrDefault(emptyList())
    }
}

// PendingIntent equality identifies the system token. Eviction or restart invalidates old approvals.
private val intentIds = object : LruCache<PendingIntent, String>(128) {
    override fun create(key: PendingIntent): String = UUID.randomUUID().toString()
}

internal fun StatusBarNotification.toCandidate(): NotificationCandidate {
    val source = notification
    val actions = source.actions?.mapIndexed { index, action ->
        val inputs = action.remoteInputs
        val input = inputs?.singleOrNull()?.takeIf { it.allowFreeFormInput }
        val intent = action.actionIntent
        NotificationActionCandidate(
            index = index,
            title = action.title?.toString().orEmpty(),
            hasRemoteInput = !inputs.isNullOrEmpty(),
            resultKey = input?.resultKey,
            intentId = if (input != null && intent != null && intent.creatorPackage == packageName) {
                intentIds.get(intent)
            } else null,
        )
    }.orEmpty()
    return NotificationCandidate(
        key = key,
        packageName = packageName,
        title = source.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
        text = source.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty(),
        actions = actions,
        postTime = postTime,
        conversationTitle = source.extras?.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString(),
        shortcutId = if (Build.VERSION.SDK_INT >= 26) source.shortcutId else null,
    )
}
