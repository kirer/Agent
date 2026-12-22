package com.github.kirer.agent.execution

import com.github.kirer.agent.runtime.BrowserSearch
import android.app.ActivityOptions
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

    @Synchronized
    fun preview(surface: android.view.Surface?) {
        val current = display ?: return
        if (active.value === this) current.surface = surface ?: reader?.surface
    }

    private var display: VirtualDisplay? = null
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
        val destroyOnRemoval = if (owner != null) 1 shl 8 else 0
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
        if (owner != null) active.value = this
        virtualDisplay.display.displayId
    }

    fun launchBaidu(query: String): Result<Unit> = runCatching {
        val id = requireNotNull(display).display.displayId
        check(id > 0 && ShizukuBridge.hasPermission())
        val result = ShizukuBridge.runShellCommand(listOf("am", "start", "-W", "--display", id.toString(),
            "-f", (Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK).toString(), "-a", Intent.ACTION_VIEW, "-d", BrowserSearch.url(query), "-p", BrowserSearch.pkg))
        check(result.startsWith("exit=0 ") && result.contains("Status: ok"))
    }

    fun launchPackage(packageName: String): Result<Unit> = runCatching {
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
        if (ShizukuBridge.hasPermission()) {
            val result = ShizukuBridge.runShellCommand(
                listOf("am", "start", "--display", displayId.toString(),
                    "-f", (Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK).toString(), "-n", component),
            )
            check(result.startsWith("exit=0 ") && (result.contains("Starting:") || result.contains("Status: ok")))
            return@runCatching Unit
        }
        if (Build.VERSION.SDK_INT >= 26) {
            val options = ActivityOptions.makeBasic().setLaunchDisplayId(displayId).toBundle()
            context.startActivity(intent, options)
        } else {
            error("Android 8.0+ is required for launchDisplayId fallback")
        }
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
