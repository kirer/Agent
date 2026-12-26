package com.github.kirer.agent.runtime

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive

internal class ScreenOff : CancellationException("屏幕已关闭，任务已自动结束。")

internal fun isScreenOff(action: String?): Boolean = action == Intent.ACTION_SCREEN_OFF

internal fun Context.observeScreenOff(stop: () -> Unit): () -> Unit {
    val power = getSystemService(PowerManager::class.java)
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (isScreenOff(intent.action)) stop()
        }
    }
    ContextCompat.registerReceiver(
        this, receiver, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED,
    )
    // Register first so a screen-off event cannot slip past the initial check.
    if (power?.isInteractive == false) stop()
    return { unregisterReceiver(receiver) }
}

internal suspend fun <T> whileScreenOn(
    observe: (() -> Unit) -> () -> Unit,
    block: suspend () -> T,
): T = coroutineScope {
    val detach = observe { cancel(ScreenOff()) }
    try {
        ensureActive()
        block()
    } finally {
        detach()
    }
}
