package com.github.kirer.agent.probe

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import androidx.core.content.ContextCompat
import com.github.kirer.agent.MainActivity

object ProbeNotifications {
    const val CHANNEL_ID = "m1_probe"
    const val TEST_NOTIFICATION_ID = 1001

    fun hasPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun postRemoteInputTest(context: Context): Boolean {
        if (!hasPermission(context)) return false
        return runCatching {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return false
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Agent M1 探针",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = "仅用于 RemoteInput 能力探测"
                },
            )
            val remoteInput = RemoteInput.Builder("m1_reply")
                .setLabel("回复")
                .build()
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            val replyAction = Notification.Action.Builder(
                Icon.createWithResource(context, android.R.drawable.ic_menu_send),
                "回复",
                pendingIntent,
            ).addRemoteInput(remoteInput).build()
            val notification = Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_notify_chat)
                .setContentTitle("Agent M1 测试通知")
                .setContentText("仅用于 RemoteInput 能力探测")
                .setAutoCancel(true)
                .addAction(replyAction)
                .build()
            manager.notify(TEST_NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }

    fun cancelTestNotification(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(TEST_NOTIFICATION_ID)
    }
}
