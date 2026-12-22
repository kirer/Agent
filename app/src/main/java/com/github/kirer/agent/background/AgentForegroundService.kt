package com.github.kirer.agent.background

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder

// Manifest declares foregroundServiceType="dataSync"; lint's manifest lookup misses it in this module layout.
@SuppressLint("ForegroundServiceType")
class AgentForegroundService : Service() {
    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Agent 运行状态", NotificationManager.IMPORTANCE_LOW),
            )
            startForeground(NOTIFICATION_ID, buildNotification(this))
        } else {
            startForeground(NOTIFICATION_ID, buildNotification(this))
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_NOT_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "agent_task_foreground"
        private const val NOTIFICATION_ID = 9001

        fun start(context: Context) {
            runCatching {
                val intent = Intent(context, AgentForegroundService::class.java)
                if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent) else context.startService(intent)
            }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, AgentForegroundService::class.java)) }
        }

        @Suppress("DEPRECATION")
        private fun buildNotification(context: Context): Notification {
            val builder = if (Build.VERSION.SDK_INT >= 26) {
                Notification.Builder(context, CHANNEL_ID)
            } else {
                Notification.Builder(context).setPriority(Notification.PRIORITY_LOW)
            }
            return builder
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle("Agent 正在执行任务")
                .setContentText("点击返回本次会话")
                .setOngoing(true)
                .build()
        }
    }
}
