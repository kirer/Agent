package com.github.kirer.agent.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.github.kirer.agent.probe.ProbeNotifications

class TestNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_POST -> ProbeNotifications.postRemoteInputTest(context)
            ACTION_CANCEL -> ProbeNotifications.cancelTestNotification(context)
            ACTION_POST_PLAIN -> ProbeNotifications.postPlainActionTest(context)
            ACTION_CANCEL_PLAIN -> ProbeNotifications.cancelPlainTestNotification(context)
        }
    }

    companion object {
        const val ACTION_POST = "com.github.kirer.agent.action.M3_POST_TEST_NOTIFICATION"
        const val ACTION_CANCEL = "com.github.kirer.agent.action.M3_CANCEL_TEST_NOTIFICATION"
        const val ACTION_POST_PLAIN = "com.github.kirer.agent.action.M3_POST_PLAIN_TEST_NOTIFICATION"
        const val ACTION_CANCEL_PLAIN = "com.github.kirer.agent.action.M3_CANCEL_PLAIN_TEST_NOTIFICATION"
    }
}
