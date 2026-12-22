package com.github.kirer.agent.probe

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.os.Build
import android.view.accessibility.AccessibilityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.time.Instant

object CapabilityProbeRunner {
    private const val CLICK_TARGET_TEXT = "M1 点击目标"
    private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"

    suspend fun run(context: Context): CapabilityReport {
        val results = mutableListOf<CapabilityProbeResult>()
        val accessibilityEnabled = isAccessibilityServiceEnabled(context)
        val accessibilityConnected = ProbeAccessibilityService.connected
        val accessibilitySnapshot = if (accessibilityEnabled && accessibilityConnected) {
            withContext(Dispatchers.Main.immediate) {
                ProbeAccessibilityService.snapshotActiveWindow(CLICK_TARGET_TEXT)
            }
        } else {
            null
        }
        results += if (accessibilityEnabled && accessibilityConnected && accessibilitySnapshot != null) {
            if (accessibilitySnapshot.rootAvailable) {
                CapabilityProbeResult(
                    id = "accessibility_read",
                    title = "无障碍读取节点树",
                    status = ProbeStatus.PASS,
                    detail = "nodes=${accessibilitySnapshot.nodeCount}, clickable=${accessibilitySnapshot.clickableCount}, " +
                        "package=${accessibilitySnapshot.packageName}, targetVisible=${accessibilitySnapshot.expectedTextFound}",
                    evidence = "ProbeAccessibilityService.snapshotActiveWindow",
                )
            } else {
                CapabilityProbeResult(
                    id = "accessibility_read",
                    title = "无障碍读取节点树",
                    status = ProbeStatus.FAIL,
                    detail = accessibilitySnapshot.error ?: "rootInActiveWindow unavailable",
                    evidence = "ProbeAccessibilityService.snapshotActiveWindow",
                )
            }
        } else {
            CapabilityProbeResult(
                id = "accessibility_read",
                title = "无障碍读取节点树",
                status = ProbeStatus.BLOCKED,
                detail = "enabled=$accessibilityEnabled, connected=$accessibilityConnected",
                evidence = "AccessibilityManager",
            )
        }

        val clickResult = if (accessibilityEnabled && accessibilityConnected) {
            val before = ProbeClickTarget.hits.get()
            val actionAccepted = withContext(Dispatchers.Main.immediate) {
                ProbeAccessibilityService.clickNodeByText(CLICK_TARGET_TEXT)
            }
            delay(350)
            val after = ProbeClickTarget.hits.get()
            if (actionAccepted && after > before) {
                CapabilityProbeResult(
                    id = "accessibility_click",
                    title = "无障碍点击",
                    status = ProbeStatus.PASS,
                    detail = "actionAccepted=$actionAccepted, targetHits=$before->$after",
                    evidence = "ProbeAccessibilityService.clickNodeByText",
                )
            } else {
                CapabilityProbeResult(
                    id = "accessibility_click",
                    title = "无障碍点击",
                    status = ProbeStatus.FAIL,
                    detail = "actionAccepted=$actionAccepted, targetHits=$before->$after",
                    evidence = "ProbeAccessibilityService.clickNodeByText",
                )
            }
        } else {
            CapabilityProbeResult(
                id = "accessibility_click",
                title = "无障碍点击",
                status = ProbeStatus.BLOCKED,
                detail = "无障碍服务未启用或未连接",
                evidence = "AccessibilityManager",
            )
        }
        results += clickResult

        val notificationManager = context.getSystemService(NotificationManager::class.java)
        val listenerComponent = ComponentName(context, ProbeNotificationListenerService::class.java)
        val listenerEnabled = notificationManager
            ?.isNotificationListenerAccessGranted(listenerComponent) == true
        val notificationSummary = ProbeNotificationListenerService.summarizeActiveNotifications()
        results += if (listenerEnabled && notificationSummary.listenerConnected) {
            CapabilityProbeResult(
                id = "notification_listener",
                title = "通知监听",
                status = ProbeStatus.PASS,
                detail = "notifications=${notificationSummary.totalNotifications}, " +
                    "actions=${notificationSummary.totalActions}, remoteInputActions=${notificationSummary.remoteInputActions}",
                evidence = "ProbeNotificationListenerService.summarizeActiveNotifications",
            )
        } else {
            CapabilityProbeResult(
                id = "notification_listener",
                title = "通知监听",
                status = ProbeStatus.BLOCKED,
                detail = "enabled=$listenerEnabled, connected=${notificationSummary.listenerConnected}, " +
                    "error=${notificationSummary.error ?: "none"}",
                evidence = "NotificationManager.isNotificationListenerAccessGranted",
            )
        }
        results += when {
            !notificationSummary.listenerConnected -> CapabilityProbeResult(
                id = "remote_input_metadata",
                title = "RemoteInput 元数据",
                status = ProbeStatus.BLOCKED,
                detail = "通知监听未连接",
                evidence = "ProbeNotificationListenerService",
            )
            notificationSummary.remoteInputActions > 0 -> CapabilityProbeResult(
                id = "remote_input_metadata",
                title = "RemoteInput 元数据",
                status = ProbeStatus.PASS,
                detail = "remoteInputActions=${notificationSummary.remoteInputActions}",
                evidence = "Notification.Action.remoteInputs",
            )
            else -> CapabilityProbeResult(
                id = "remote_input_metadata",
                title = "RemoteInput 元数据",
                status = ProbeStatus.UNVERIFIED,
                detail = "监听已连接，但当前活动通知没有 RemoteInput 动作。可发布本地测试通知后重跑。",
                evidence = "Notification.Action.remoteInputs",
            )
        }

        results += probeShizuku(context)
        results += withContext(Dispatchers.IO) { probeVirtualDisplay(context) }

        val report = CapabilityReport(
            generatedAt = Instant.now().toString(),
            device = DeviceInfo(
                manufacturer = Build.MANUFACTURER,
                model = Build.MODEL,
                device = Build.DEVICE,
                androidRelease = Build.VERSION.RELEASE,
                sdkInt = Build.VERSION.SDK_INT,
                buildIncremental = Build.VERSION.INCREMENTAL,
            ),
            results = results,
        )
        CapabilityProbeStore.saveReport(context, report)
        return report
    }

    private fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val manager = context.getSystemService(AccessibilityManager::class.java) ?: return false
        return manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { info ->
                val serviceInfo = info.resolveInfo.serviceInfo
                serviceInfo.packageName == context.packageName &&
                    serviceInfo.name == ProbeAccessibilityService::class.java.name
            }
    }

    private fun probeShizuku(context: Context): CapabilityProbeResult {
        val installed = runCatching {
            context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            true
        }.getOrDefault(false)
        if (!installed) {
            return CapabilityProbeResult(
                id = "shizuku",
                title = "Shizuku",
                status = ProbeStatus.BLOCKED,
                detail = "Shizuku 应用未安装（$SHIZUKU_PACKAGE）",
                evidence = "PackageManager",
            )
        }
        val binderAlive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!binderAlive) {
            return CapabilityProbeResult(
                id = "shizuku",
                title = "Shizuku",
                status = ProbeStatus.BLOCKED,
                detail = "Shizuku 已安装，但 Binder 未运行",
                evidence = "Shizuku.pingBinder",
            )
        }
        val version = runCatching { Shizuku.getVersion().toString() }.getOrDefault("unknown")
        val permission = runCatching {
            if (Shizuku.checkSelfPermission() == 0) "GRANTED" else "DENIED"
        }.getOrDefault("UNKNOWN")
        return CapabilityProbeResult(
            id = "shizuku",
            title = "Shizuku",
            status = ProbeStatus.PASS,
            detail = "binder=alive, version=$version, permission=$permission",
            evidence = "Shizuku.pingBinder",
        )
    }

    private fun probeVirtualDisplay(context: Context): CapabilityProbeResult {
        val displayManager = context.getSystemService(DisplayManager::class.java)
        if (displayManager == null) {
            return CapabilityProbeResult(
                id = "virtual_display",
                title = "VirtualDisplay",
                status = ProbeStatus.BLOCKED,
                detail = "DisplayManager unavailable",
                evidence = "DisplayManager.createVirtualDisplay",
            )
        }
        var reader: ImageReader? = null
        var display: android.hardware.display.VirtualDisplay? = null
        return try {
            reader = ImageReader.newInstance(320, 240, PixelFormat.RGBA_8888, 2)
            display = displayManager.createVirtualDisplay(
                "AgentM1Probe",
                320,
                240,
                160,
                reader.surface,
                0,
            )
            if (display != null) {
                CapabilityProbeResult(
                    id = "virtual_display",
                    title = "VirtualDisplay",
                    status = ProbeStatus.PASS,
                    detail = "displayId=${display.display.displayId}, 320x240, density=160",
                    evidence = "DisplayManager.createVirtualDisplay",
                )
            } else {
                CapabilityProbeResult(
                    id = "virtual_display",
                    title = "VirtualDisplay",
                    status = ProbeStatus.FAIL,
                    detail = "createVirtualDisplay returned null",
                    evidence = "DisplayManager.createVirtualDisplay",
                )
            }
        } catch (error: Throwable) {
            CapabilityProbeResult(
                id = "virtual_display",
                title = "VirtualDisplay",
                status = ProbeStatus.FAIL,
                detail = "${error.javaClass.simpleName}: ${error.message}",
                evidence = "DisplayManager.createVirtualDisplay",
            )
        } finally {
            display?.release()
            reader?.close()
        }
    }
}
