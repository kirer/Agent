package com.github.kirer.agent.notification

import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class TestReplyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val results = RemoteInput.getResultsFromIntent(intent)
        val text = results?.getCharSequence("m1_reply")?.toString().orEmpty()
        context.openFileOutput(REPLY_FILE, Context.MODE_PRIVATE).use { output ->
            output.write(text.toByteArray(Charsets.UTF_8))
        }
    }

    companion object {
        const val REPLY_FILE = "m3-reply-received.txt"
    }
}
