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
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalLifecycleOwner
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
import com.github.kirer.agent.execution.VirtualDisplayProbe
import com.github.kirer.agent.execution.ShizukuBridge
import com.github.kirer.agent.runtime.TaobaoPriceSubagent
import com.github.kirer.agent.skill.SkillDemo
import com.github.kirer.agent.skill.SkillDefinition
import com.github.kirer.agent.skill.SkillLifecycleState
import com.github.kirer.agent.skill.SkillRunner
import com.github.kirer.agent.skill.SkillValidator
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
    val model = settings.modelConfig()
    var baseUrl by remember { mutableStateOf(model.baseUrl) }
    var apiKey by remember { mutableStateOf(model.apiKey) }
    var modelName by remember { mutableStateOf(model.model) }
    var visionEnabled by remember { mutableStateOf(model.visionEnabled) }
    var useRealProvider by remember { mutableStateOf(model.useRealProvider) }
    var providerStatus by remember { mutableStateOf("") }
    var smsStatus by remember { mutableStateOf("") }
    var vprobeStatus by remember { mutableStateOf("") }
    var mcpServers by remember { mutableStateOf(settings.mcpServers()) }
    var mcpName by remember { mutableStateOf("") }
    var mcpUrl by remember { mutableStateOf("") }
    var skills by remember { mutableStateOf<List<SkillDefinition>>(emptyList()) }

    LaunchedEffect(Unit) {
        skills = container.skillStore.list()
    }

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("设置", style = MaterialTheme.typography.headlineSmall)
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = onBack) { Text("返回") }
            }

            SectionTitle("VirtualDisplay 探针")
            Text("Shizuku: ping=${ShizukuBridge.ping()} permission=${ShizukuBridge.hasPermission()}")
            OutlinedButton(onClick = { ShizukuBridge.requestPermission(1001) }) { Text("请求 Shizuku 权限") }
            OutlinedButton(onClick = {
                scope.launch { vprobeStatus = VirtualDisplayProbe.run(context).joinToString(" | ") }
            }) { Text("运行 VirtualDisplay 探针") }
            OutlinedButton(onClick = {
                vprobeStatus = VirtualDisplayProbe.captureCurrent(context).joinToString(" | ")
            }) { Text("截取当前虚拟屏") }
            OutlinedButton(onClick = {
                scope.launch { vprobeStatus = TaobaoPriceSubagent.run(context) }
            }) { Text("运行淘宝搜索子任务") }
            if (vprobeStatus.isNotBlank()) Text(vprobeStatus, style = MaterialTheme.typography.bodySmall)

            SectionTitle("权限")
            PermissionSection(context)
            SectionTitle("短信 RemoteInput 验证（不会真实发送）")
            Text("模拟短信通知只写入本地文件，不申请短信权限、不调用短信发送。", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
            HorizontalDivider()

            SectionTitle("模型提供商")
            OutlinedTextField(baseUrl, { baseUrl = it }, label = { Text("基础地址") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                apiKey,
                { apiKey = it },
                label = { Text("API 密钥") },
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(modelName, { modelName = it }, label = { Text("模型") }, modifier = Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = visionEnabled, onCheckedChange = { visionEnabled = it })
                Text("支持视觉输入")
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = useRealProvider, onCheckedChange = { useRealProvider = it })
                Text("使用真实模型提供商")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    settings.saveModelConfig(
                        ModelProviderConfig(baseUrl.trim(), apiKey, modelName.trim(), visionEnabled, useRealProvider),
                    )
                    providerStatus = "已保存"
                }) { Text("保存") }
                OutlinedButton(onClick = {
                    scope.launch {
                        providerStatus = runProviderTest(
                            ModelProviderConfig(baseUrl.trim(), apiKey, modelName.trim(), visionEnabled, true),
                            withImage = false,
                        )
                    }
                }) { Text("测试文本") }
                OutlinedButton(onClick = {
                    scope.launch {
                        providerStatus = runProviderTest(
                            ModelProviderConfig(baseUrl.trim(), apiKey, modelName.trim(), visionEnabled, true),
                            withImage = true,
                        )
                    }
                }) { Text("测试视觉") }
            }
            if (providerStatus.isNotBlank()) Text(providerStatus, style = MaterialTheme.typography.bodySmall)
            HorizontalDivider()

            SectionTitle("主题")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeButton("跟随系统", themeMode == ThemeMode.SYSTEM) { settings.setThemeMode(ThemeMode.SYSTEM) }
                ThemeButton("浅色", themeMode == ThemeMode.LIGHT) { settings.setThemeMode(ThemeMode.LIGHT) }
                ThemeButton("深色", themeMode == ThemeMode.DARK) { settings.setThemeMode(ThemeMode.DARK) }
            }
            HorizontalDivider()

            SectionTitle("MCP 配置")
            if (mcpServers.isEmpty()) {
                Text("暂无 MCP 服务器", style = MaterialTheme.typography.bodySmall)
            }
            mcpServers.forEach { server ->
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = server.enabled,
                        onCheckedChange = { enabled ->
                            mcpServers = mcpServers.map { if (it.id == server.id) it.copy(enabled = enabled) else it }
                            settings.saveMcpServers(mcpServers)
                        },
                    )
                    Text("${server.name} · ${server.url}", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = {
                        mcpServers = mcpServers.filterNot { it.id == server.id }
                        settings.saveMcpServers(mcpServers)
                    }) { Text("删除") }
                }
            }
            OutlinedTextField(mcpName, { mcpName = it }, label = { Text("MCP 名称") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(mcpUrl, { mcpUrl = it }, label = { Text("MCP 地址") }, modifier = Modifier.fillMaxWidth())
            Button(onClick = {
                if (mcpName.isNotBlank() && mcpUrl.isNotBlank()) {
                    val added = McpServerConfig(UUID.randomUUID().toString(), mcpName.trim(), mcpUrl.trim(), true)
                    mcpServers = mcpServers + added
                    settings.saveMcpServers(mcpServers)
                    mcpName = ""
                    mcpUrl = ""
                }
            }) { Text("添加 MCP 服务器") }
            HorizontalDivider()

            SectionTitle("Skills 管理")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val base = SkillDemo.messageReply()
                    val validation = SkillValidator.validate(base)
                    if (validation.valid && SkillRunner.runDryRun(base, mapOf("message" to "hello m6")).passed) {
                        val waiting = base.copy(lifecycleState = SkillLifecycleState.USER_APPROVAL, dryRunPassed = true)
                        scope.launch { container.skillStore.save(waiting); skills = container.skillStore.list() }
                    }
                }) { Text("创建演示 Skill") }
                OutlinedButton(onClick = { scope.launch { skills = container.skillStore.list() } }) { Text("刷新") }
            }
            skills.forEach { skill ->
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${skill.skillId} v${skill.version} · ${skill.lifecycleState} · dryRun=${skill.dryRunPassed}",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (skill.lifecycleState == SkillLifecycleState.USER_APPROVAL) {
                        TextButton(onClick = {
                            scope.launch { container.skillStore.approve(skill.skillId, skill.version); skills = container.skillStore.list() }
                        }) { Text("批准") }
                        TextButton(onClick = {
                            scope.launch { container.skillStore.reject(skill.skillId, skill.version); skills = container.skillStore.list() }
                        }) { Text("拒绝") }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun ThemeButton(label: String, selected: Boolean, onClick: () -> Unit) {
    if (selected) Button(onClick = onClick) { Text(label) } else OutlinedButton(onClick = onClick) { Text(label) }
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
    Text("通知权限: ${if (notificationPermission) "已授权" else "未授权"}")
    Text("通知监听: ${if (listener) "已授权" else "未授权"}")
    Text("无障碍服务: ${if (accessibility) "已开启" else "未开启"}")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = {
            if (Build.VERSION.SDK_INT >= 33) permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }) { Text("通知权限") }
        OutlinedButton(onClick = { openSettings(context, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }) { Text("通知监听") }
        OutlinedButton(onClick = { openSettings(context, Settings.ACTION_ACCESSIBILITY_SETTINGS) }) { Text("无障碍") }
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
