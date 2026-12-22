package com.github.kirer.agent.probe

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.github.kirer.agent.ui.theme.AgentTheme
import kotlinx.coroutines.delay
import java.time.Instant

class ProbeSurfaceActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_SECURE
        if (mode == MODE_SECURE) {
            window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE,
            )
        }
        enableEdgeToEdge()
        setContent {
            AgentTheme {
                ProbeSurfaceContent(mode)
            }
        }
    }

    companion object {
        const val EXTRA_MODE = "mode"
        const val MODE_SECURE = "secure"
        const val MODE_WEB = "web"
        private const val WEBVIEW_EXPECTED_TEXT = "Agent WebView 节点"
        private const val SECURE_EXPECTED_TEXT = "Agent FLAG_SECURE 测试窗口"
    }

    @Composable
    private fun ProbeSurfaceContent(mode: String) {
        var result by remember { mutableStateOf<SurfaceProbeResult?>(null) }
        LaunchedEffect(mode) {
            delay(900)
            val expected = if (mode == MODE_WEB) WEBVIEW_EXPECTED_TEXT else SECURE_EXPECTED_TEXT
            val snapshot = ProbeAccessibilityService.snapshotActiveWindow(expected)
            val evaluated = evaluate(mode, snapshot)
            result = evaluated
            CapabilityProbeStore.saveSurface(applicationContext, evaluated)
        }
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = if (mode == MODE_WEB) "M1 WebView 节点探针" else "M1 FLAG_SECURE 探针",
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    text = "这是调试构建专用窗口，不进入 Release。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(4.dp))
                if (mode == MODE_WEB) {
                    AndroidView(
                        factory = { context ->
                            WebView(context).apply {
                                settings.javaScriptEnabled = false
                                webViewClient = WebViewClient()
                                loadDataWithBaseURL(
                                    null,
                                    "<html><body><h1>Agent WebView 节点</h1><button>M1 WebView 按钮</button></body></html>",
                                    "text/html",
                                    "utf-8",
                                    null,
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                    )
                } else {
                    Text(
                        text = SECURE_EXPECTED_TEXT,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = "窗口已设置 FLAG_SECURE，用于观察无障碍节点读取和截图限制。",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                result?.let { current ->
                    Text(
                        text = "${current.status.name}: ${current.detail}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } ?: Text(
                    text = "等待无障碍快照…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    private fun evaluate(mode: String, snapshot: AccessibilitySnapshot): SurfaceProbeResult {
        val timestamp = Instant.now().toString()
        if (!snapshot.serviceConnected) {
            return SurfaceProbeResult(
                mode = mode,
                status = ProbeStatus.BLOCKED,
                detail = "无障碍服务未连接，无法读取测试窗口",
                timestamp = timestamp,
            )
        }
        if (mode == MODE_WEB) {
            return when {
                !snapshot.rootAvailable -> SurfaceProbeResult(
                    mode = mode,
                    status = ProbeStatus.FAIL,
                    detail = "rootInActiveWindow 不可用: ${snapshot.error}",
                    timestamp = timestamp,
                )
                snapshot.expectedTextFound == true -> SurfaceProbeResult(
                    mode = mode,
                    status = ProbeStatus.PASS,
                    detail = "无障碍可读 WebView 测试文本，nodes=${snapshot.nodeCount}, clickable=${snapshot.clickableCount}",
                    timestamp = timestamp,
                )
                else -> SurfaceProbeResult(
                    mode = mode,
                    status = ProbeStatus.FAIL,
                    detail = "节点树可读，但未发现 WebView 测试文本，nodes=${snapshot.nodeCount}",
                    timestamp = timestamp,
                )
            }
        }
        val detail = if (snapshot.rootAvailable) {
            "FLAG_SECURE 已设置；Android ${Build.VERSION.SDK_INT} 下无障碍仍可读取节点树，" +
                "nodes=${snapshot.nodeCount}, expectedTextFound=${snapshot.expectedTextFound}"
        } else {
            "FLAG_SECURE 已设置；无障碍 root 不可用: ${snapshot.error}"
        }
        return SurfaceProbeResult(
            mode = mode,
            status = ProbeStatus.UNVERIFIED,
            detail = "$detail。当前 Android 13 缺少截图安全错误码，FLAG_SECURE 自动识别保持未验证。",
            timestamp = timestamp,
        )
    }
}
