package com.github.kirer.agent.execution

import android.app.KeyguardManager
import android.view.accessibility.AccessibilityNodeInfo as Node
import com.github.kirer.agent.accessibility.AgentAccessibilityService
import android.content.Context
import android.content.Intent
import android.content.ComponentName
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.Build
import com.github.kirer.agent.data.settings.AppRules
import com.github.kirer.agent.policy.PolicyDecision
import com.github.kirer.agent.policy.PolicyEngine
import com.github.kirer.agent.runtime.ScreenRoute
import com.github.kirer.agent.runtime.TaskIdleTimeout
import com.github.kirer.agent.runtime.recordTaskActivity
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicReference

internal enum class DisplayPurpose {
    TASK, MAINTENANCE, PROBE;

    fun platformFlags(sdk: Int, canAddTrustedDisplay: Boolean, resolve: (String) -> Int): Int {
        if (sdk >= 35 && canAddTrustedDisplay) return flags(resolve)

        // Older systems lack focus isolation. Ordinary apps cannot request TRUSTED even on newer systems.
        val common = DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC or DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
        val destroyOnRemoval = 1 shl 8 // Hidden flag verified on API 31 and 37.
        return when (this) {
            TASK -> common
            MAINTENANCE -> common or destroyOnRemoval
            PROBE -> common or destroyOnRemoval or DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION
        }
    }

    fun flags(resolve: (String) -> Int): Int {
        fun flag(name: String) = resolve("VIRTUAL_DISPLAY_FLAG_$name")
        return try {
            val common = flag("PUBLIC") or flag("OWN_CONTENT_ONLY") or flag("SUPPORTS_TOUCH") or
                flag("TRUSTED") or flag("OWN_FOCUS") or flag("STEAL_TOP_FOCUS_DISABLED")
            when (this) {
                TASK -> common
                MAINTENANCE -> common or flag("DESTROY_CONTENT_ON_REMOVAL")
                PROBE -> common or flag("DESTROY_CONTENT_ON_REMOVAL") or flag("PRESENTATION")
            }
        } catch (cause: Exception) {
            throw IllegalStateException("displayUnsupported", cause)
        }
    }
}

class VirtualDisplaySession(
    private val context: Context,
    private val width: Int = 1080,
    private val height: Int = 2400,
    private val captureFrames: Boolean = true,
    private val accessibleDisplay: Boolean = false,
    val owner: String? = null,
    val control: ScreenControl = ScreenControl(),
) {
    companion object {
        internal suspend fun forTask(context: Context, jobId: String) = VirtualDisplaySession(
            context, captureFrames = false, accessibleDisplay = true, owner = jobId,
            control = currentCoroutineContext().let { ScreenControl(it[TaskIdleTimeout], it.job) },
        )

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

    @Volatile private var target: String? = null
    private val settings get() = (context.applicationContext as com.github.kirer.agent.AgentApplication).container.settings

    private fun interactive() = context.getSystemService(PowerManager::class.java)?.isInteractive == true

    private fun locked(): Boolean {
        val keyguard = context.getSystemService(KeyguardManager::class.java) ?: return true
        return keyguard.isKeyguardLocked || keyguard.isDeviceLocked
    }

    private val access = VirtualDisplayAccess(
        allowedApps = { settings.allowedApps },
        locked = ::locked,
        rules = { settings.appRules },
    )

    private fun eligible(): Boolean {
        val pkg = target ?: return false
        return if (pkg == context.packageName) com.github.kirer.agent.BuildConfig.DEBUG && !locked()
        else access.permitted(pkg) in setOf(PolicyDecision.ALLOW, PolicyDecision.REQUIRE_APPROVAL)
    }

    suspend fun permitRead(): Boolean {
        val pkg = target ?: return false
        if (pkg == context.packageName) return eligible()
        val id = displayId
        return access.authorize(pkg) {
            approveStep(pkg, id, "仅读取当前虚拟屏", "read")
        } && id > 0 && displayId == id && target == pkg
    }

    internal suspend fun perform(
        root: Node, node: Node, action: Int, input: String? = null, anchor: Node = node, field: Node? = null,
    ): Boolean {
        val pkg = target ?: throw StepInvalid()
        val id = displayId
        val nodes = listOfNotNull(node, anchor, field).distinct()
        fun valid() = nodes.all {
            it.windowId == root.windowId && it.packageName?.toString() == pkg &&
                it.isEnabled && it.isVisibleToUser && !it.isPassword
        }
        val supported = when (action) {
            Node.ACTION_CLICK -> node.isClickable
            Node.ACTION_SET_TEXT -> node.isEditable && input != null
            Node.ACTION_SCROLL_FORWARD, Node.ACTION_SCROLL_BACKWARD -> node.isScrollable
            else -> false
        }
        if (!supported || !valid()) throw StepInvalid()
        val step = node.snapshotStep(action, input, anchor, field)
        var approved = false
        return step.dispatch(authorize = { pending ->
            if (pkg == context.packageName) eligible()
            else access.authorize(pkg) {
                approved = approveStep(pkg, id, pending.label, pending.detail)
                approved
            }
        }, awaitTakeover = {
            approved && recheckPage(id, pkg)
        }, current = {
            if (!nodes.all { it.refresh() } || !valid() ||
                AgentAccessibilityService.displayRoot(id, pkg) != root ||
                (anchor != node && generateSequence(anchor) { it.parent }.take(4).none { it == node })
            ) null else node.snapshotStep(action, input, anchor, field)
        }, authorizedNow = {
            displayId == id && target == pkg && active.value === this &&
                if (pkg == context.packageName || approved) eligible()
                else access.permitted(pkg) == PolicyDecision.ALLOW
        }, interactive = ::interactive, perform = node::executeStep)
    }

    // A prompt can appear outside the approved node without changing its fingerprint.
    private suspend fun recheckPage(id: Int, pkg: String): Boolean {
        if (displayId != id || target != pkg || active.value !== this) throw StepInvalid()
        if (SecureWindow.onDisplay(id)) return control.awaitTakeover(emptyList(), secureWindow = true)
        val root = AgentAccessibilityService.displayRoot(id, pkg) ?: throw StepInvalid()
        if (!root.refresh()) throw StepInvalid()
        val texts = mutableListOf<String>()
        var password = false
        var incomplete = false
        var remaining = 900
        fun visit(node: Node, depth: Int) {
            if (depth > 42 || remaining-- <= 0) {
                incomplete = true
                return
            }
            if (node.isVisibleToUser) {
                if (node.isPassword) {
                    password = true
                    return
                }
                node.text?.let { texts.add(it.toString()) }
                node.contentDescription?.let { texts.add(it.toString()) }
            }
            for (i in 0 until node.childCount) {
                if (remaining <= 0) {
                    incomplete = true
                    break
                }
                val child = node.getChild(i)
                if (child == null) incomplete = true else visit(child, depth + 1)
            }
        }
        visit(root, 0)
        if (control.awaitTakeover(texts, sensitiveForm = password || !ScreenRoute.safe(texts))) return true
        if (incomplete) throw StepInvalid()
        return false
    }

    internal val waitingForStep = kotlinx.coroutines.flow.MutableStateFlow(false)

    private suspend fun approveStep(pkg: String, id: Int, label: String, detail: String): Boolean {
        val container = (context.applicationContext as com.github.kirer.agent.AgentApplication).container
        waitingForStep.value = true
        return try {
            container.approvalManager.requestDisplayStep(container.database, owner, pkg, id, label, detail)
                .also { if (it) recordTaskActivity() }
        } finally {
            waitingForStep.value = false
        }
    }

    @Synchronized
    fun ready() {
        if (owner != null) active.value = this
        if (!eligible()) {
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
                val pkg = target ?: return@withContext false
                if (id <= 0 || active.value !== this@VirtualDisplaySession || !ShizukuBridge.hasPermission())
                    return@withContext false
                val start = listOf(x.coerceIn(0, width - 1).toString(), y.coerceIn(0, height - 1).toString())
                val action = if (duration < 450 && kotlin.math.abs(x-endX) + kotlin.math.abs(y-endY) < 20)
                    listOf("tap") + start
                else listOf("swipe") + start + listOf(endX.coerceIn(0, width - 1).toString(),
                    endY.coerceIn(0, height - 1).toString(), duration.coerceIn(80, 2500).toString())
                runCatching {
                    val command = action.joinToString(" ")
                    access.dispatch(pkg, { approveStep(pkg, id, "手势 $command", command) }) {
                        check(displayId == id && target == pkg && active.value === this@VirtualDisplaySession)
                        control.dispatchGesture(::interactive) {
                            ShizukuBridge.runShellCommand(listOf("input", "touchscreen", "-d", id.toString()) + action)
                                .startsWith("exit=0 ")
                        }
                    }
                }.getOrDefault(false)
            }
        }

    @Volatile private var display: VirtualDisplay? = null
    private var fixture: android.app.Presentation? = null
    private var reader: ImageReader? = null
    private val lastFrame = AtomicReference<Bitmap?>(null)

    val displayId: Int get() = display?.display?.displayId ?: -1

    // Existing public searches are disposable. Their windows must not migrate to the main display.
    fun start(): Result<Int> = start(if (accessibleDisplay) DisplayPurpose.MAINTENANCE else DisplayPurpose.PROBE)

    internal fun start(purpose: DisplayPurpose): Result<Int> = runCatching {
        val flags = purpose.platformFlags(
            Build.VERSION.SDK_INT,
            context.checkSelfPermission("android.permission.ADD_TRUSTED_DISPLAY") == PackageManager.PERMISSION_GRANTED,
        ) { DisplayManager::class.java.getDeclaredField(it).getInt(null) }
        val manager = context.getSystemService(DisplayManager::class.java)
            ?: error("DisplayManager unavailable")
        val imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)
        imageReader.setOnImageAvailableListener({ ir ->
            runCatching {
                val image = ir.acquireLatestImage() ?: return@runCatching
                image.use { if (captureFrames) lastFrame.set(imageToBitmap(it)) }
            }
        }, Handler(Looper.getMainLooper()))
        val density = context.resources.displayMetrics.densityDpi
        val virtualDisplay = try {
            @android.annotation.SuppressLint("WrongConstant")
            val created = manager.createVirtualDisplay(
                "AgentVirtualScreen", width, height, density, imageReader.surface, flags,
            ) ?: error("displayUnsupported")
            if (created.display.displayId <= 0) {
                created.release()
                error("displayUnsupported")
            }
            created
        } catch (cause: Exception) {
            imageReader.close()
            throw IllegalStateException("displayUnsupported", cause)
        }
        val id = virtualDisplay.display.displayId
        reader = imageReader
        display = virtualDisplay
        runCatching { setImePolicyHide(id) }
        id
    }

    private fun setImePolicyHide(displayId: Int) {
        val service = Class.forName("android.view.WindowManagerGlobal")
            .getMethod("getWindowManagerService").invoke(null)
        Class.forName("android.view.IWindowManager")
            .getMethod("setDisplayImePolicy", Integer.TYPE, Integer.TYPE)
            .invoke(service, displayId, 2) // DISPLAY_IME_POLICY_HIDE
    }

    suspend fun launchWeb(target: String, browser: String): Result<Unit> = runCatching {
        val id = requireNotNull(display).display.displayId
        check(id > 0 && ShizukuBridge.hasPermission())
        this.target = browser
        check(eligible())
        DisplayGuard.checkPlacement(browser, id, false)
        val result = access.dispatch(browser, {
            approveStep(browser, id, "打开网页（${android.net.Uri.parse(target).host}）", target).also { approved ->
                if (approved) DisplayGuard.checkPlacement(browser, id, false)
            }
        }) {
            check(displayId == id && this.target == browser)
            ShizukuBridge.runShellCommand(listOf("am", "start", "-W", "--display", id.toString(),
                "-f", (Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK).toString(), "-a", Intent.ACTION_VIEW, "-d", target, "-p", browser))
        }
        check(result.startsWith("exit=0 ") && result.contains("Status: ok"))
        DisplayGuard.checkPlacement(browser, id, true)
    }

    suspend fun launchPackage(packageName: String): Result<Unit> = runCatching {
        target = packageName
        check(eligible())
        if (com.github.kirer.agent.BuildConfig.DEBUG && packageName == context.packageName && Build.VERSION.SDK_INT >= 26) {
            val screen = requireNotNull(display).display
            Handler(Looper.getMainLooper()).post {
                if (screen.isValid && eligible()) {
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
        val result = access.dispatch(packageName, {
            approveStep(packageName, id, "启动应用 $component", component).also { approved ->
                if (approved) DisplayGuard.checkPlacement(packageName, id, false)
            }
        }) {
            check(displayId == id && this.target == packageName)
            ShizukuBridge.runShellCommand(
                listOf("am", "start", "-W", "--display", id.toString(),
                    "-f", (Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK).toString(), "-n", component),
            )
        }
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

internal class VirtualDisplayAccess(
    private val allowedApps: () -> Set<String>,
    private val locked: () -> Boolean,
    private val rules: () -> AppRules = { AppRules() },
) {
    fun permitted(pkg: String): PolicyDecision {
        val current = rules()
        val denied = if (pkg in allowedApps()) current.customDenied else current.customDenied + pkg
        return SafetyGuard(confirmEach = current.confirmEach).evaluate(
            PolicyEngine.ACTION_VIRTUAL_DISPLAY_CONTROL,
            isLocked = locked(),
            packageName = pkg,
            customDenied = denied,
            allowProtected = pkg in current.allowProtected,
        ).decision
    }

    suspend fun authorize(pkg: String, approve: suspend () -> Boolean): Boolean =
        when (permitted(pkg)) {
            PolicyDecision.ALLOW -> true
            PolicyDecision.REQUIRE_APPROVAL -> approve() && permitted(pkg) == PolicyDecision.REQUIRE_APPROVAL
            else -> false
        }

    suspend fun <T> dispatch(pkg: String, approve: suspend () -> Boolean = { false }, action: () -> T): T {
        check(authorize(pkg, approve))
        return action()
    }
}
