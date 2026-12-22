package com.github.kirer.agent.diagnostics

import android.content.Context
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import com.github.kirer.agent.accessibility.AgentAccessibilityService
import com.github.kirer.agent.execution.ShizukuBridge

data class DoctorReport(val lines: List<String>)

object DoctorChecker {
    fun check(context: Context): DoctorReport {
        val listener = context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)
        val connected = AgentAccessibilityService.connected
        val granted = ShizukuBridge.hasPermission()
        val bridge = when {
            granted -> "已授权"
            ShizukuBridge.ping() -> "等待授权"
            else -> "未连接"
        }
        val display = when {
            Build.VERSION.SDK_INT < 30 -> "需要 Android 11 或更高版本"
            !connected -> "需要开启 Agent 无障碍服务"
            !granted -> "跨应用操作需要 Shizuku 授权"
            else -> "已具备基础权限，兼容性取决于目标应用"
        }
        return DoctorReport(listOf(
            "${Build.MODEL}  ·  Android ${Build.VERSION.RELEASE}",
            "Agent 无障碍  ·  ${if (connected) "已连接" else "未连接"}",
            "通知监听  ·  ${if (listener) "已授权" else "未授权"}",
            "Shizuku  ·  $bridge",
            "虚拟屏  ·  $display",
        ))
    }
}
