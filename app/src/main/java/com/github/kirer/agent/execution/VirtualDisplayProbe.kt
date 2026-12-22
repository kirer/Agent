package com.github.kirer.agent.execution

import android.content.Context
import kotlinx.coroutines.delay
import java.io.File

object VirtualDisplayProbe {
    private var active: VirtualDisplaySession? = null

    fun activeDisplayId(): Int? = active?.displayId

    suspend fun run(context: Context): List<String> {
        val session = VirtualDisplaySession(context.applicationContext)
        val started = session.start()
        if (started.isFailure) {
            return listOf("startFailed=${started.exceptionOrNull()?.message}")
        }
        val displayId = started.getOrThrow()
        active?.stop()
        active = session
        val launched = session.launchPackage("com.taobao.taobao")
        delay(3_000)
        val screenshot = File(context.filesDir, "vdisplay/vprobe.png")
        val saved = session.saveCapture(screenshot)
        val bitmap = session.capture()
        val lines = listOf(
            "displayId=$displayId",
            "launchTaobao=${launched.isSuccess} ${launched.exceptionOrNull()?.message ?: ""}",
            "capture=$saved ${bitmap?.width ?: 0}x${bitmap?.height ?: 0}",
            "path=${screenshot.absolutePath}",
        )
        return lines
    }

    fun captureCurrent(context: Context): List<String> {
        val session = active ?: return listOf("no active VirtualDisplay; run probe first")
        val screenshot = File(context.filesDir, "vdisplay/vprobe-current.png")
        val saved = session.saveCapture(screenshot)
        val bitmap = session.capture()
        return listOf("capture=$saved ${bitmap?.width ?: 0}x${bitmap?.height ?: 0}", "path=${screenshot.absolutePath}")
    }

    fun stop() {
        active?.stop()
        active = null
    }
}
