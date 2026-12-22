package com.github.kirer.agent.probe

import android.service.notification.NotificationListenerService

class ProbeNotificationListenerService : NotificationListenerService() {
    companion object {
        @Volatile
        private var instance: ProbeNotificationListenerService? = null

        @Volatile
        var connected: Boolean = false
            private set

        fun summarizeActiveNotifications(): NotificationSummary {
            val service = instance
                ?: return NotificationSummary(
                    listenerConnected = connected,
                    error = "Notification listener is not connected",
                )
            return service.summarize()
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

    private fun summarize(): NotificationSummary {
        return runCatching {
            val notifications = activeNotifications ?: emptyArray()
            var actionCount = 0
            var remoteInputActions = 0
            notifications.forEach { statusBarNotification ->
                val actions = statusBarNotification.notification?.actions ?: return@forEach
                actionCount += actions.size
                actions.forEach { action ->
                    if (!action.remoteInputs.isNullOrEmpty()) {
                        remoteInputActions++
                    }
                }
            }
            NotificationSummary(
                listenerConnected = connected,
                totalNotifications = notifications.size,
                totalActions = actionCount,
                remoteInputActions = remoteInputActions,
            )
        }.getOrElse { error ->
            NotificationSummary(
                listenerConnected = connected,
                error = "${error.javaClass.simpleName}: ${error.message}",
            )
        }
    }
}
