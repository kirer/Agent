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
import android.os.Build
import android.os.Bundle
import androidx.core.content.ContextCompat
import com.github.kirer.agent.MainActivity
import com.github.kirer.agent.notification.TestReplyReceiver

object ProbeNotifications {
    const val CHANNEL_ID = "m1_probe"
    const val TEST_NOTIFICATION_ID = 1001
    const val PLAIN_TEST_NOTIFICATION_ID = 1002
    const val SMS_TEST_NOTIFICATION_ID = 1003
    const val SMS_REPLY_KEY = "m1_reply"

    fun hasPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 33) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun postRemoteInputTest(context: Context): Boolean {
        if (!hasPermission(context)) return false
        return runCatching {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return false
            ensureChannel(manager)
            val remoteInput = RemoteInput.Builder("m1_reply")
                .setLabel("回复")
                .build()
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                0,
                Intent(context, TestReplyReceiver::class.java).setAction("com.github.kirer.agent.action.M3_REPLY"),
                PendingIntent.FLAG_UPDATE_CURRENT or mutableFlag(),
            )
            val replyAction = Notification.Action.Builder(
                Icon.createWithResource(context, android.R.drawable.ic_menu_send),
                "回复",
                pendingIntent,
            ).addRemoteInput(remoteInput).build()
            val notification = notificationBuilder(context)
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

    fun postPlainActionTest(context: Context): Boolean {
        if (!hasPermission(context)) return false
        return runCatching {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return false
            ensureChannel(manager)
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val action = Notification.Action.Builder(
                Icon.createWithResource(context, android.R.drawable.ic_menu_info_details),
                "查看",
                pendingIntent,
            ).build()
            val notification = notificationBuilder(context)
                .setSmallIcon(android.R.drawable.stat_notify_chat)
                .setContentTitle("Agent M1 纯文本测试通知")
                .setContentText("无 RemoteInput 的降级测试")
                .addAction(action)
                .build()
            manager.notify(PLAIN_TEST_NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }

    fun cancelPlainTestNotification(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(PLAIN_TEST_NOTIFICATION_ID)
    }

    fun postSmsRemoteInputTest(context: Context): Boolean {
        if (!hasPermission(context)) return false
        return runCatching {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return false
            ensureChannel(manager)
            val remoteInput = RemoteInput.Builder(SMS_REPLY_KEY).setLabel("回复").build()
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                1,
                Intent(context, TestReplyReceiver::class.java).setAction(TestReplyReceiver.ACTION_SMS_REPLY),
                PendingIntent.FLAG_UPDATE_CURRENT or mutableFlag(),
            )
            val replyAction = Notification.Action.Builder(
                Icon.createWithResource(context, android.R.drawable.ic_menu_send),
                "回复",
                pendingIntent,
            ).addRemoteInput(remoteInput).build()
            val notification = notificationBuilder(context)
                .setSmallIcon(android.R.drawable.stat_notify_chat)
                .setContentTitle("模拟短信 · 验证码 123456")
                .setContentText("仅本地测试，不会真实发送")
                .setAutoCancel(true)
                .addAction(replyAction)
                .build()
            manager.notify(SMS_TEST_NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }

    fun sendSmsRemoteInputReply(context: Context, text: String): Boolean {
        return runCatching {
            val remoteInput = RemoteInput.Builder(SMS_REPLY_KEY).setLabel("回复").build()
            val intent = Intent(context, TestReplyReceiver::class.java).setAction(TestReplyReceiver.ACTION_SMS_REPLY)
            val results = Bundle().apply { putCharSequence(SMS_REPLY_KEY, text) }
            RemoteInput.addResultsToIntent(arrayOf(remoteInput), intent, results)
            context.sendBroadcast(intent)
            true
        }.getOrDefault(false)
    }

    fun cancelSmsTestNotification(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(SMS_TEST_NOTIFICATION_ID)
    }

    private fun ensureChannel(manager: NotificationManager) {
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Agent M1 探针",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply { description = "仅用于 RemoteInput 能力探测" },
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun notificationBuilder(context: Context): Notification.Builder {
        return if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(context, CHANNEL_ID)
        } else {
            Notification.Builder(context).setPriority(Notification.PRIORITY_DEFAULT)
        }
    }

    private fun mutableFlag(): Int = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
}
