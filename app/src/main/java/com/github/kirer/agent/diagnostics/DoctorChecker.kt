package com.github.kirer.agent.diagnostics

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.view.accessibility.AccessibilityManager
import com.github.kirer.agent.probe.CapabilityProbeStore
import com.github.kirer.agent.probe.ProbeNotificationListenerService

data class DoctorReport(val lines: List<String>)

object DoctorChecker {
    fun check(context: Context): DoctorReport {
        val accessibilityManager = context.getSystemService(AccessibilityManager::class.java)
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        val listenerComponent = ComponentName(context, ProbeNotificationListenerService::class.java)
        val listenerEnabled = notificationManager?.isNotificationListenerAccessGranted(listenerComponent) == true
        val shizukuInstalled = runCatching {
            context.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
            true
        }.getOrDefault(false)
        val report = CapabilityProbeStore.loadReport(context)
        val capabilitySummary = report?.results?.joinToString(" ") { "${it.id}=${it.status.name}" }
        val lines = buildList {
            add("设备: ${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}) / ${Build.VERSION.INCREMENTAL}")
            add("系统无障碍: ${if (accessibilityManager?.isEnabled == true) "已开启" else "未开启"}；M2 未实现正式无障碍服务")
            add("通知监听: ${if (listenerEnabled) "已授权" else "未授权"}")
            add("Shizuku: ${if (shizukuInstalled) "已安装" else "未安装"}")
            add("最近能力探测: ${report?.generatedAt ?: "无"}")
            if (capabilitySummary != null) add("能力摘要: $capabilitySummary")
            add("VirtualDisplay: M1 仅 API 可创建，生产路线冻结")
            add("Android 15 / HyperOS 专项: 未验证")
        }
        return DoctorReport(lines)
    }
}
