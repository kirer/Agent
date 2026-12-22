package com.github.kirer.agent.notification

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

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
                instance?.activeNotifications?.firstOrNull { it.key == key }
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
            notifications.map { statusBarNotification ->
                val notification = statusBarNotification.notification
                val actions = notification.actions?.mapIndexed { index, action ->
                    val inputs = action.remoteInputs
                    NotificationActionCandidate(
                        index = index,
                        title = action.title?.toString().orEmpty(),
                        hasRemoteInput = !inputs.isNullOrEmpty(),
                        resultKey = inputs?.firstOrNull()?.resultKey,
                    )
                }.orEmpty()
                NotificationCandidate(
                    key = statusBarNotification.key,
                    packageName = statusBarNotification.packageName,
                    title = notification.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
                    text = notification.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty(),
                    actions = actions,
                )
            }
        }.getOrDefault(emptyList())
    }
}
