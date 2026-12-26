package com.github.kirer.agent.execution

import android.content.Context
import android.content.Intent
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.Looper
import android.os.Build
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicReference

class VirtualDisplaySession(
    private val context: Context,
    private val width: Int = 1080,
    private val height: Int = 2400,
    private val captureFrames: Boolean = true,
    private val accessibleDisplay: Boolean = false,
    val owner: String? = null,
) {
    companion object {
        val active = kotlinx.coroutines.flow.MutableStateFlow<VirtualDisplaySession?>(null)
    }

    private var attached: android.view.Surface? = null

    @Synchronized
    fun preview(surface: android.view.Surface) {
        val current = display ?: return
        if (active.value !== this || !surface.isValid) return
        current.surface = surface
        attached = surface
    }

    @Synchronized
    fun detach(surface: android.view.Surface) {
        if (attached !== surface) return
        attached = null
        display?.surface = reader?.surface
    }

    val control = ScreenControl()
    @Volatile private var target: String? = null
    private val settings get() = (context.applicationContext as com.github.kirer.agent.AgentApplication).container.settings

    fun permitted(): Boolean {
        val pkg = target ?: return false
        return if (pkg == context.packageName) com.github.kirer.agent.BuildConfig.DEBUG
        else com.github.kirer.agent.runtime.AppAccess.eligible(pkg) && pkg in settings.allowedApps
    }

    @Synchronized
    fun ready() {
        if (owner != null) active.value = this
        if (!permitted()) {
            stop()
            error("App permission revoked")
        }
    }

    fun revoke(pkg: String) {
        if (target == pkg) stop()
    }

    suspend fun gesture(x: Int, y: Int, endX: Int, endY: Int, duration: Long): Boolean =
        control.send {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val id = displayId
                if (!permitted() || id <= 0 || active.value !== this@VirtualDisplaySession || !ShizukuBridge.hasPermission())
                    return@withContext false
                val start = listOf(x.coerceIn(0, width - 1).toString(), y.coerceIn(0, height - 1).toString())
                val action = if (duration < 450 && kotlin.math.abs(x-endX) + kotlin.math.abs(y-endY) < 20)
                    listOf("tap") + start
                else listOf("swipe") + start + listOf(endX.coerceIn(0, width - 1).toString(),
                    endY.coerceIn(0, height - 1).toString(), duration.coerceIn(80, 2500).toString())
                runCatching { ShizukuBridge.runShellCommand(listOf("input", "touchscreen", "-d", id.toString()) + action)
                    .startsWith("exit=0 ") }.getOrDefault(false)
            }
        }

    @Volatile private var display: VirtualDisplay? = null
    private var fixture: android.app.Presentation? = null
    private var reader: ImageReader? = null
    private val lastFrame = AtomicReference<Bitmap?>(null)

    val displayId: Int get() = display?.display?.displayId ?: -1

    fun start(): Result<Int> = runCatching {
        val manager = context.getSystemService(DisplayManager::class.java)
            ?: error("DisplayManager unavailable")
        val imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)
        reader = imageReader
        imageReader.setOnImageAvailableListener({ ir ->
            runCatching {
                val image = ir.acquireLatestImage() ?: return@runCatching
                image.use { if (captureFrames) lastFrame.set(imageToBitmap(it)) }
            }
        }, Handler(Looper.getMainLooper()))
        val density = context.resources.displayMetrics.densityDpi
        // Android's hidden VIRTUAL_DISPLAY_FLAG_DESTROY_CONTENT_ON_REMOVAL.
        // Without it public display tasks migrate to the user's main display on release.
        val destroyOnRemoval = 1 shl 8
        @android.annotation.SuppressLint("WrongConstant")
        val virtualDisplay = manager.createVirtualDisplay(
            "AgentVirtualScreen",
            width,
            height,
            density,
            imageReader.surface,
            if (accessibleDisplay)
                DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC or DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY or
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION or destroyOnRemoval
            else 0,
        ) ?: error("createVirtualDisplay returned null")
        display = virtualDisplay
        virtualDisplay.display.displayId
    }

    fun launchWeb(target: String, browser: String): Result<Unit> = runCatching {
        val id = requireNotNull(display).display.displayId
        check(id > 0 && ShizukuBridge.hasPermission())
        this.target = browser
        check(permitted())
        DisplayGuard.checkPlacement(browser, id, false)
        check(permitted())
        val result = ShizukuBridge.runShellCommand(listOf("am", "start", "-W", "--display", id.toString(),
            "-f", (Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK).toString(), "-a", Intent.ACTION_VIEW, "-d", target, "-p", browser))
        check(result.startsWith("exit=0 ") && result.contains("Status: ok"))
        DisplayGuard.checkPlacement(browser, id, true)
    }

    fun launchPackage(packageName: String): Result<Unit> = runCatching {
        target = packageName
        check(permitted())
        if (com.github.kirer.agent.BuildConfig.DEBUG && packageName == context.packageName && Build.VERSION.SDK_INT >= 26) {
            val screen = requireNotNull(display).display
            Handler(Looper.getMainLooper()).post {
                if (screen.isValid) {
                    val type = Class.forName(context.packageName + ".ScreenFixture")
                    val constructor = type.getConstructor(Context::class.java, android.view.Display::class.java)
                    fixture = (constructor.newInstance(context, screen) as android.app.Presentation).apply { show() }
                }
            }
            return@runCatching Unit
        }
        val pm = context.packageManager
        val intent = pm.getLaunchIntentForPackage(packageName)
            ?: pm.queryIntentActivities(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(packageName),
                0,
            ).firstOrNull()?.activityInfo?.let { info ->
                Intent().setComponent(ComponentName(info.packageName, info.name))
            }
            ?: error("no launcher for $packageName")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val component = intent.component?.flattenToShortString()
            ?: error("no launch component for $packageName")
        val id = displayId
        check(id > 0 && ShizukuBridge.hasPermission())
        DisplayGuard.checkPlacement(packageName, id, false)
        check(permitted())
        val result = ShizukuBridge.runShellCommand(
            listOf("am", "start", "-W", "--display", id.toString(),
                "-f", (Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK).toString(), "-n", component),
        )
        check(result.startsWith("exit=0 ") && result.contains("Status: ok"))
        DisplayGuard.checkPlacement(packageName, id, true)
    }

    fun capture(): Bitmap? = lastFrame.get()

    fun saveCapture(path: File): Boolean {
        val bitmap = capture() ?: return false
        path.parentFile?.mkdirs()
        FileOutputStream(path).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return true
    }

    @Synchronized
    fun stop() {
        active.compareAndSet(this, null)
        control.close()
        attached = null
        Handler(Looper.getMainLooper()).post { fixture?.dismiss(); fixture = null }
        display?.release()
        display = null
        reader?.close()
        reader = null
        lastFrame.set(null)
    }

    private fun imageToBitmap(image: Image): Bitmap {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val rowStride = plane.rowStride
        val rowBytes = image.width * 4
        val bytes = ByteArray(rowBytes * image.height)
        for (row in 0 until image.height) {
            buffer.position(row * rowStride)
            val count = minOf(rowBytes, buffer.remaining())
            buffer.get(bytes, row * rowBytes, count)
        }
        val bitmap = Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888)
        bitmap.copyPixelsFromBuffer(ByteBuffer.wrap(bytes))
        return bitmap
    }
}
