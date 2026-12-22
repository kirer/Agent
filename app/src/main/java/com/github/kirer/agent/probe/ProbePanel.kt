package com.github.kirer.agent.probe

import android.Manifest
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun ProbePanel(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<CapabilityReport?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            val posted = ProbeNotifications.postRemoteInputTest(context)
            message = if (posted) "测试通知已发布，请重新运行基础探测" else "发布测试通知失败"
        } else {
            message = "未授予通知权限"
        }
    }

    LaunchedEffect(Unit) {
        report = CapabilityProbeStore.loadReport(context)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "M1 能力探针",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = "仅 Debug 构建显示。结果写入 files/capability-report.json。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    scope.launch {
                        busy = true
                        message = null
                        runCatching { CapabilityProbeRunner.run(context) }
                            .onSuccess { report = it }
                            .onFailure { message = "探测失败: ${it.message}" }
                        busy = false
                    }
                },
                enabled = !busy,
            ) {
                Text(if (busy) "探测中…" else "运行基础探测")
            }
            OutlinedButton(onClick = { openSettings(context, Settings.ACTION_ACCESSIBILITY_SETTINGS) }) {
                Text("无障碍设置")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { openSettings(context, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }) {
                Text("通知监听设置")
            }
            OutlinedButton(
                onClick = {
                    if (ProbeNotifications.hasPermission(context)) {
                        val posted = ProbeNotifications.postRemoteInputTest(context)
                        message = if (posted) "测试通知已发布，请重新运行基础探测" else "发布测试通知失败"
                    } else {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
            ) {
                Text("发布测试通知")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    ProbeNotifications.cancelTestNotification(context)
                    message = "测试通知已清除"
                },
            ) {
                Text("清除测试通知")
            }
            OutlinedButton(onClick = { openSurface(context, ProbeSurfaceActivity.MODE_SECURE) }) {
                Text("安全窗口探测")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { openSurface(context, ProbeSurfaceActivity.MODE_WEB) }) {
                Text("WebView 探测")
            }
        }
        Button(onClick = { ProbeClickTarget.hits.incrementAndGet() }) {
            Text("M1 点击目标")
        }
        message?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        report?.let { current ->
            Text(
                text = "${current.device.manufacturer} ${current.device.model} / Android " +
                    "${current.device.androidRelease} (SDK ${current.device.sdkInt}) / " +
                    current.device.buildIncremental,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            current.results.forEach { result ->
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = result.status.name,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = statusColor(result.status),
                        )
                        Text(
                            text = result.title,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    Text(
                        text = result.detail,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun statusColor(status: ProbeStatus): Color {
    return when (status) {
        ProbeStatus.PASS -> Color(0xFF1B7F3B)
        ProbeStatus.FAIL -> MaterialTheme.colorScheme.error
        ProbeStatus.BLOCKED -> Color(0xFF9A6700)
        ProbeStatus.UNVERIFIED -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}

private fun openSettings(context: Context, action: String) {
    context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private fun openSurface(context: Context, mode: String) {
    context.startActivity(
        Intent(context, ProbeSurfaceActivity::class.java)
            .putExtra(ProbeSurfaceActivity.EXTRA_MODE, mode),
    )
}
