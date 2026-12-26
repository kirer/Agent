@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.github.kirer.agent.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Base64
import android.view.accessibility.AccessibilityManager
import android.accessibilityservice.AccessibilityServiceInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.sp
import android.widget.Toast
import com.github.kirer.agent.ui.theme.*
import com.github.kirer.agent.ui.theme.Symbol
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.kirer.agent.AgentApplication
import com.github.kirer.agent.data.settings.McpServerConfig
import com.github.kirer.agent.data.settings.ModelProviderConfig
import com.github.kirer.agent.data.settings.ThemeMode
import com.github.kirer.agent.model.ModelGateway
import com.github.kirer.agent.model.ModelRequest
import com.github.kirer.agent.model.ModelTier
import com.github.kirer.agent.model.OpenAiCompatibleModelGateway
import com.github.kirer.agent.model.PiiRedactionPolicy
import com.github.kirer.agent.model.TokenBudget
import com.github.kirer.agent.probe.ProbeNotifications
import com.github.kirer.agent.execution.ShizukuBridge
import com.github.kirer.agent.ui.theme.AgentTheme
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.util.UUID

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val settings = (application as AgentApplication).container.settings
        setContent {
            val themeMode by settings.themeMode.collectAsStateWithLifecycle()
            AgentTheme(themeMode = themeMode) {
                SettingsScreen(onBack = { finish() })
            }
        }
    }
}

@Composable
private fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val container = (context.applicationContext as AgentApplication).container
    val settings = container.settings
    val themeMode by settings.themeMode.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val model = remember { settings.modelConfig() }
    var baseUrl by remember { mutableStateOf(model.baseUrl) }
    var apiKey by remember { mutableStateOf(model.apiKey) }
    var modelName by remember { mutableStateOf(model.model) }
    var visionEnabled by remember { mutableStateOf(model.visionEnabled) }
    var useRealProvider by remember { mutableStateOf(model.useRealProvider) }
    var providerStatus by remember { mutableStateOf("") }
    var smsStatus by remember { mutableStateOf("") }
    var mcpServers by remember { mutableStateOf(settings.mcpServers()) }
    var learn by remember { mutableStateOf(settings.autoRecall) }
    var daily by remember { mutableStateOf(settings.dailyTokens.toString()) }
    var apps by remember { mutableStateOf(settings.allowedApps.joinToString(", ")) }
    var used by remember { mutableStateOf(0L) }
    val palette = MaterialTheme.colorScheme
    LaunchedEffect(Unit) {
        val midnight = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        used = container.repository.tokensSince(midnight.timeInMillis)
    }
    var page by rememberSaveable { mutableStateOf<Destination?>(null) }
    val states = rememberSaveableStateHolder()
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    fun go(next: Destination?) {
        focus.clearFocus()
        page = next
    }
    BackHandler(page != null) { go(null) }
    var screenState by remember { mutableStateOf("") }
    androidx.lifecycle.compose.LifecycleResumeEffect(page) {
        screenState = when {
            !ShizukuBridge.ping() -> "未连接"
            !ShizukuBridge.hasPermission() -> "未授权"
            !com.github.kirer.agent.accessibility.AgentAccessibilityService.connected -> "需开启无障碍"
            else -> "已就绪"
        }
        onPauseOrDispose { }
    }
    Atmosphere {
        Column(Modifier.align(Alignment.TopCenter).widthIn(max = 680.dp).fillMaxSize().systemBarsPadding().imePadding()) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                RoundAction(Symbol.Back, if (page == null) "返回会话" else "返回设置") {
                    if (page == null) onBack() else go(null)
                }
                Text(page?.title ?: "设置", Modifier.align(Alignment.Center), fontWeight = FontWeight.SemiBold)
            }
            states.SaveableStateProvider(page?.name ?: "index") {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    val selected = page
                    if (selected != null) DetailHeading(selected)
                    when (selected) {
                        null -> SettingsIndex(themeMode, modelName, apiKey.isNotBlank(), mcpServers.count { it.enabled },
                            learn, screenState, used, ::go)
                        Destination.THEME -> ThemeOptions(themeMode, settings::setThemeMode)
                        Destination.MODEL -> Panel("连接配置") {
                            OutlinedTextField(baseUrl, { baseUrl = it }, label = { Text("基础地址") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(
                                apiKey,
                                { apiKey = it },
                                label = { Text("API 密钥") },
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(modelName, { modelName = it }, label = { Text("模型") }, modifier = Modifier.fillMaxWidth())
                            Toggle("视觉输入", "仅在模型支持图片时开启", visionEnabled) { visionEnabled = it }
                            Toggle("启用模型服务", "关闭后不发送模型请求", useRealProvider) { useRealProvider = it }
                            Button(modifier = Modifier.fillMaxWidth(), onClick = {
                                    settings.saveModelConfig(
                                        ModelProviderConfig(baseUrl.trim(), apiKey, modelName.trim(), visionEnabled, useRealProvider),
                                    )
                                    providerStatus = "已保存"
                            }) { Text("保存配置") }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(modifier = Modifier.weight(1f), onClick = {
                                    scope.launch {
                                        providerStatus = runProviderTest(
                                            ModelProviderConfig(baseUrl.trim(), apiKey, modelName.trim(), visionEnabled, true),
                                            withImage = false,
                                        )
                                    }
                                }) { Text("文本测试") }
                                OutlinedButton(modifier = Modifier.weight(1f), onClick = {
                                    scope.launch {
                                        providerStatus = runProviderTest(
                                            ModelProviderConfig(baseUrl.trim(), apiKey, modelName.trim(), visionEnabled, true),
                                            withImage = true,
                                        )
                                    }
                        }) { Text("视觉测试") }
                    }
                    if (providerStatus.isNotBlank()) Text(providerStatus, style = MaterialTheme.typography.bodySmall)
                        }
                        Destination.MCP -> ServerPage(mcpServers) {
                            mcpServers = it
                            settings.saveMcpServers(it)
                        }
                        Destination.MEMORY -> {
                            Panel("自动记忆") {
                                Toggle("提取偏好", "从对话中识别偏好，回答时参考相关内容", learn) {
                                    learn = it
                                    settings.autoRecall = it
                                }
                            }
                            MemoryPage(container)
                        }
                        Destination.SKILLS -> SkillPage(container)
                        Destination.USAGE -> Panel("今日已用 ${"%,d".format(used)} Token") {
                            val limit = daily.toIntOrNull()?.coerceAtLeast(1) ?: settings.dailyTokens
                            LinearProgressIndicator(progress = { (used.toFloat() / limit).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape))
                            OutlinedTextField(daily, { daily = it.filter(Char::isDigit).take(8) },
                                label = { Text("每日 Token 预算") }, modifier = Modifier.fillMaxWidth())
                            Button(onClick = {
                                daily.toIntOrNull()?.let { settings.dailyTokens = it }
                                daily = settings.dailyTokens.toString()
                                Toast.makeText(context, "预算已保存", Toast.LENGTH_SHORT).show()
                            }) { Text("保存预算") }
                        }
                        Destination.DISPLAY -> Panel("Shizuku · $screenState") {
                            Text("控制第三方应用需要开启无障碍服务，并启动和授权 Shizuku。", style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = {
                                if (ShizukuBridge.ping()) ShizukuBridge.requestPermission(1001)
                                else Toast.makeText(context, "请先启动 Shizuku", Toast.LENGTH_SHORT).show()
                            }) { Text("请求 Shizuku 权限") }
                            OutlinedTextField(apps, { apps = it }, label = { Text("额外应用包名，用逗号分隔") })
                            TextButton(onClick = {
                                settings.allowedApps = apps.split(',', '，').map { it.trim() }.filter { it.matches(Regex("[a-zA-Z0-9_.]+")) }.take(16).toSet()
                                apps = settings.allowedApps.joinToString(", ")
                            }) { Text("保存应用范围") }
                        }
                        Destination.PERMISSIONS -> PermissionSection(context)
                        Destination.TEST -> if (com.github.kirer.agent.BuildConfig.DEBUG) Panel("模拟通知") {
                            Text("模拟短信通知只写入本地文件，不申请短信权限、不调用短信发送。", style = MaterialTheme.typography.bodySmall)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = {
                                    val ok = ProbeNotifications.postSmsRemoteInputTest(context)
                                    smsStatus = if (ok) "已发布模拟短信通知" else "发布失败（需通知权限）"
                                }) { Text("发布模拟短信") }
                                OutlinedButton(onClick = {
                                    val ok = ProbeNotifications.sendSmsRemoteInputReply(context, "sms-remote-test")
                                    smsStatus = if (ok) "已写入 RemoteInput 回复" else "RemoteInput 写入失败"
                                }) { Text("写入 RemoteInput 回复") }
                                OutlinedButton(onClick = {
                                    ProbeNotifications.cancelSmsTestNotification(context)
                                    smsStatus = "已取消模拟短信通知"
                                }) { Text("取消") }
                            }
                            if (smsStatus.isNotBlank()) Text(smsStatus, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun PermissionSection(context: Context) {
    var refresh by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }
    val notificationPermission = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
    val listener = NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    val accessibility = context.getSystemService(AccessibilityManager::class.java)
        ?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        ?.any { it.resolveInfo.serviceInfo.packageName == context.packageName } == true
    androidx.compose.runtime.key(refresh) {
        PermissionLink("无障碍服务", "读取界面并在虚拟屏中操作", accessibility) {
            openSettings(context, Settings.ACTION_ACCESSIBILITY_SETTINGS)
        }
        PermissionLink("通知监听", "识别可处理的通知和回复入口", listener) {
            openSettings(context, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        }
        PermissionLink("发送通知", "显示任务状态和提醒", notificationPermission) {
            if (!notificationPermission && Build.VERSION.SDK_INT >= 33)
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            else context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.parse("package:${context.packageName}")))
        }
    }
}

private fun openSettings(context: Context, action: String) {
    context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private suspend fun runProviderTest(config: ModelProviderConfig, withImage: Boolean): String {
    val gateway: ModelGateway = OpenAiCompatibleModelGateway({ config })
    val image = if (withImage) {
        val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.RED)
        val output = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        listOf("data:image/png;base64," + Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP))
    } else emptyList()
    return runCatching {
        val response = gateway.complete(
            ModelRequest(
                jobId = null,
                tier = ModelTier.PLANNER,
                systemPrompt = if (withImage) "Answer the question about this image. Reply with one word." else "Reply with exactly OK",
                trustedUserContext = if (withImage) "What color is this image? Answer one word." else "Reply with exactly: OK",
                untrustedObservations = emptyList(),
                toolSchemas = emptyList(),
                responseSchema = null,
                budget = TokenBudget(2000, 200, 1),
                piiPolicy = PiiRedactionPolicy(true),
                imageDataUrls = image,
            ),
        )
        (if (withImage) "视觉测试: " else "文本测试: ") + response.content.take(80) + " (${response.modelId})"
    }.getOrElse { "测试失败: ${it.message}" }
}
