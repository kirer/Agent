package com.github.kirer.agent.notification

import android.app.Notification
import android.app.PendingIntent
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.LruCache
import com.github.kirer.agent.policy.ApprovalCanonicalizer
import java.util.UUID

class AgentNotificationListenerService : NotificationListenerService() {
    companion object {
        @Volatile
        private var instance: AgentNotificationListenerService? = null

        @Volatile
        var connected: Boolean = false
            private set

        internal fun <T : Any> snapshot(
            packages: Set<String>,
            key: String? = null,
            parse: (StatusBarNotification) -> T,
        ): NotificationSnapshot<T> {
            val read = instance?.let { listener -> { listener.activeNotifications } }
            return readNotifications(read) { item ->
                if (key != null && item.key != key) return@readNotifications null
                val accepted = acceptsNotification(item.packageName, packages) {
                    !item.notification.actions.isNullOrEmpty()
                }
                if (accepted) parse(item) else null
            }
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
}

internal inline fun acceptsNotification(pkg: String, packages: Set<String>, hasActions: () -> Boolean) =
    pkg in packages && hasActions()

// PendingIntent equality identifies the system token. Eviction or restart invalidates old approvals.
private val intentIds = object : LruCache<PendingIntent, String>(128) {
    override fun create(key: PendingIntent): String = UUID.randomUUID().toString()
}

internal fun StatusBarNotification.toCandidate(includeBodyHash: Boolean = true): NotificationCandidate {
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
    val reply = actions.firstTextReply()
    // Manual drafts and unusable reply actions need no conversation identity.
    val extras = if (reply != null) {
        source.extras
    } else null
    return NotificationCandidate(
        key = key,
        packageName = packageName,
        title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
        bodyHash = if (!includeBodyHash) null else extras?.let {
            ApprovalCanonicalizer.sha256(it.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty())
        },
        actions = actions,
        postTime = postTime,
        conversationTitle = extras?.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString(),
        shortcutId = if (extras != null && Build.VERSION.SDK_INT >= 26) source.shortcutId else null,
    )
}
