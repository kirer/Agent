package com.github.kirer.agent.ui.settings

import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.github.kirer.agent.AgentApplication
import com.github.kirer.agent.execution.ShizukuBridge
import rikka.shizuku.Shizuku

private const val MANAGER = "moe.shizuku.privileged.api"
private const val REQUEST = 1001

@Composable
internal fun ScreenPermissions(context: Context, refresh: Int, manage: () -> Unit) {
    val settings = (context.applicationContext as AgentApplication).container.settings
    var version by remember { mutableIntStateOf(0) }
    val selected = settings.allowedApps
    fun notice(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    DisposableEffect(context) {
        val listener = Shizuku.OnRequestPermissionResultListener { code, result ->
            if (code == REQUEST) {
                version++
                notice(if (result == PackageManager.PERMISSION_GRANTED) "已授权 Shizuku" else "未授权，请在 Shizuku 中管理")
            }
        }
        val connected = Shizuku.OnBinderReceivedListener { version++ }
        val disconnected = Shizuku.OnBinderDeadListener { version++ }
        Shizuku.addRequestPermissionResultListener(listener)
        Shizuku.addBinderReceivedListener(connected)
        Shizuku.addBinderDeadListener(disconnected)
        onDispose {
            Shizuku.removeRequestPermissionResultListener(listener)
            Shizuku.removeBinderReceivedListener(connected)
            Shizuku.removeBinderDeadListener(disconnected)
        }
    }
    val online = remember(refresh, version) { ShizukuBridge.ping() }
    val granted = remember(refresh, version) { ShizukuBridge.hasPermission() }
    val request = online && !granted && !runCatching { Shizuku.shouldShowRequestPermissionRationale() }.getOrDefault(true)
    PermissionLink("Shizuku", when {
        granted -> "已授权，可在虚拟屏启动第三方应用"
        !online -> "未连接，请先启动 Shizuku 服务"
        else -> "需要授权才能在虚拟屏启动第三方应用"
    }, granted, when {
        granted -> "管理"
        !online -> "去启动"
        request -> "去授权"
        else -> "去管理"
    }) {
        if (request) {
            runCatching { ShizukuBridge.requestPermission(REQUEST) }
                .onFailure { notice("无法发起授权，请在 Shizuku 中允许 Agent") }
        } else {
            runCatching { context.startActivity(requireNotNull(context.packageManager.getLaunchIntentForPackage(MANAGER))) }
                .onFailure { notice("无法打开 Shizuku，请检查是否已安装") }
        }
    }
    PermissionLink("应用访问权限", "选择允许助理在虚拟屏中操作的应用", false,
        "已允许 ${selected.size} 个", manage)
}
