package com.github.kirer.agent.notification

import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class TestReplyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val results = RemoteInput.getResultsFromIntent(intent)
        val text = results?.getCharSequence("m1_reply")?.toString().orEmpty()
        val file = if (intent.action == ACTION_SMS_REPLY) SMS_REPLY_FILE else REPLY_FILE
        context.openFileOutput(file, Context.MODE_PRIVATE).use { output ->
            output.write(text.toByteArray(Charsets.UTF_8))
        }
    }

    companion object {
        const val REPLY_FILE = "m3-reply-received.txt"
        const val SMS_REPLY_FILE = "m6-sms-reply-received.txt"
        const val ACTION_SMS_REPLY = "com.github.kirer.agent.action.M6_SMS_REPLY"
    }
}
