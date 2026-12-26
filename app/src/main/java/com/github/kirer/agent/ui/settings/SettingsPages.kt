package com.github.kirer.agent.ui.settings

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.github.kirer.agent.AppContainer
import com.github.kirer.agent.BuildConfig
import com.github.kirer.agent.data.local.MemoryEntity
import com.github.kirer.agent.data.settings.*
import com.github.kirer.agent.memory.MemoryCrypto
import com.github.kirer.agent.runtime.McpClient
import com.github.kirer.agent.skill.*
import com.github.kirer.agent.ui.session.Orb
import com.github.kirer.agent.ui.theme.*
import com.github.kirer.agent.ui.theme.Symbol
import kotlinx.coroutines.*
import java.net.URI
import java.util.UUID

internal enum class Destination(val title: String, val icon: Symbol, val hint: String) {
    THEME("主题", Symbol.Skill, "选择会话和设置的外观，修改后即时生效。"),
    MODEL("模型服务", Symbol.Tool, "配置主 Agent 和子 Agent 使用的网关。密钥在本机加密保存。"),
    PERMISSIONS("系统权限", Symbol.Lock, "按需授权，点选项目可在系统中管理。"),
    SKILLS("Skills", Symbol.Tasks, "常用任务会沉淀成可复用的流程，已启用的技能可以停用。"),
    MCP("MCP 服务", Symbol.Tool, "连接可信工具。默认仅允许读取，写入需在会话中确认。"),
    MEMORY("记忆", Symbol.Memory, "偏好会用于回答，普通记忆只保存在本机供查询。"),
    USAGE("用量与预算", Symbol.Clock, "按模型返回的 Token 用量统计，每日零点重新计算。"),
    DISPLAY("虚拟屏", Symbol.Screen, "从运行中的任务详情查看实时画面，放大后可接管操作。"),
    TEST("调试工具", Symbol.Doctor, "仅供本地测试使用。")
}

@Composable
private fun Badge(icon: Symbol) {
    val c = MaterialTheme.colorScheme
    val tone = when (icon) {
        Symbol.Tasks, Symbol.Memory -> c.positive
        Symbol.Lock, Symbol.Clock -> c.amber
        else -> c.primary
    }
    Box(Modifier.size(36.dp).background(tone.copy(.11f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
        Glyph(icon, tint = tone, size = 19)
    }
}

@Composable
internal fun SettingsIndex(theme: ThemeMode, model: String, configured: Boolean, servers: Int,
    learn: Boolean, display: String, used: Long, open: (Destination) -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Orb(52.dp)
        Column {
            Text("个人助理", fontWeight = FontWeight.SemiBold, fontSize = 21.sp)
            Text(if (configured) model else "尚未配置模型", color = c.secondary, fontSize = 13.sp)
        }
    }
    val groups = listOf(
        "通用" to listOf(Destination.THEME, Destination.MODEL, Destination.PERMISSIONS),
        "助理能力" to listOf(Destination.SKILLS, Destination.MCP, Destination.MEMORY, Destination.DISPLAY),
        "运行管理" to listOfNotNull(Destination.USAGE, Destination.TEST.takeIf { BuildConfig.DEBUG }))
    groups.forEach { (name, list) ->
        Text(name, Modifier.padding(start = 6.dp), color = c.secondary, fontSize = 13.sp)
        Glass(Modifier.fillMaxWidth()) {
            Column {
                list.forEachIndexed { index, page ->
                    if (index != 0) HorizontalDivider(Modifier.padding(start = 62.dp), color = c.outlineVariant)
                    Row(Modifier.fillMaxWidth().clickable { open(page) }.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                        Badge(page.icon)
                        Text(page.title, Modifier.weight(1f), fontSize = 15.sp)
                        val subtitle = when (page) {
                            Destination.THEME -> theme.label()
                            Destination.MODEL -> if (configured) "已配置" else "待配置"
                            Destination.MEMORY -> if (learn) "自动提取" else "仅手动"
                            Destination.MCP -> "$servers 个启用"
                            Destination.DISPLAY -> display
                            Destination.USAGE -> "${"%,d".format(used)} Token"
                            else -> ""
                        }
                        if (subtitle.isNotBlank()) Text(subtitle, fontSize = 12.sp, color = c.secondary)
                        Glyph(Symbol.Next, tint = c.secondary, size = 15)
                    }
                }
            }
        }
    }
}

@Composable
internal fun DetailHeading(page: Destination) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
        Badge(page.icon)
        Text(page.hint, color = MaterialTheme.colorScheme.secondary, fontSize = 14.sp, lineHeight = 21.sp)
    }
}

@Composable
internal fun Panel(title: String, content: @Composable ColumnScope.() -> Unit) {
    Glass(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            content()
        }
    }
}

private fun ThemeMode.label() = when (this) {
    ThemeMode.LIGHT -> "浅色"
    ThemeMode.DARK -> "深色"
    ThemeMode.SYSTEM -> "跟随系统"
}

@Composable
internal fun ThemeOptions(theme: ThemeMode, select: (ThemeMode) -> Unit) {
    ThemeMode.entries.forEach { mode ->
        Glass(Modifier.fillMaxWidth().clickable { select(mode) }) {
            Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(Modifier.size(74.dp, 62.dp).then(Modifier.background(Color.Transparent))) {
                    val dark = Color(0xFF172234)
                    val light = Color(0xFFE1ECFC)
                    val colors = when (mode) {
                        ThemeMode.SYSTEM -> listOf(light, dark)
                        ThemeMode.LIGHT -> listOf(light)
                        ThemeMode.DARK -> listOf(dark)
                    }
                    colors.forEachIndexed { index, bg ->
                        Column(Modifier.weight(1f).fillMaxHeight().background(bg, RoundedCornerShape(
                            if (index == 0) 12.dp else 0.dp, if (index == colors.lastIndex) 12.dp else 0.dp,
                            if (index == colors.lastIndex) 12.dp else 0.dp, if (index == 0) 12.dp else 0.dp)).padding(8.dp),
                            verticalArrangement = Arrangement.SpaceEvenly) {
                            val tint = if (bg == dark) Color(0xFFAAC7FF) else Color(0xFF5175B6)
                            Box(Modifier.size(9.dp).background(tint, CircleShape))
                            Box(Modifier.fillMaxWidth().height(4.dp).background(tint.copy(.55f), CircleShape))
                            Box(Modifier.fillMaxWidth(.66f).height(4.dp).background(tint.copy(.35f), CircleShape))
                        }
                    }
                }
                Text(mode.label(), Modifier.weight(1f))
                RadioButton(theme == mode, onClick = null)
            }
        }
    }
}

@Composable
internal fun Toggle(title: String, note: String, on: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp)
            Text(note, fontSize = 12.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.secondary)
        }
        Switch(on, change)
    }
}

@Composable
internal fun PermissionLink(title: String, note: String, enabled: Boolean, open: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Glass(Modifier.fillMaxWidth().clickable { open() }) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Medium)
                Text(note, fontSize = 12.sp, lineHeight = 19.sp, color = c.secondary)
            }
            Text(if (enabled) "已开启" else "去开启", color = if (enabled) c.positive else c.primary, fontSize = 13.sp)
            Glyph(Symbol.Next, tint = c.secondary, size = 15)
        }
    }
}

@Composable
private fun Remove(label: String, action: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    TextButton(onClick = { confirm = true }) { Text("移除", color = MaterialTheme.colorScheme.error) }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("移除$label？") },
        text = { Text("移除后无法撤销。") },
        confirmButton = { TextButton(onClick = { confirm = false; action() }) { Text("确认移除") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("取消") } })
}

@Composable
internal fun ServerPage(servers: List<McpServerConfig>, save: (List<McpServerConfig>) -> Unit) {
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    servers.forEach { server -> key(server.id) {
        var report by remember { mutableStateOf("") }
        var testing by remember { mutableStateOf(false) }
        Panel(server.name) {
            Text(server.url, color = MaterialTheme.colorScheme.secondary, fontSize = 13.sp)
            Toggle("启用服务", "允许发现并使用工具", server.enabled) { enabled ->
                save(servers.map { if (it.id == server.id) it.copy(enabled = enabled) else it })
            }
            Toggle("允许写入", "仅限笔记、任务和日程，每次都需确认", server.writable) { writable ->
                save(servers.map { if (it.id == server.id) it.copy(writable = writable) else it })
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                OutlinedButton(enabled = !testing, onClick = {
                    testing = true
                    scope.launch {
                        try {
                            val tools = withContext(Dispatchers.IO) { McpClient(server.url, server.writable).discover() }
                            report = "可用工具 ${tools.size} 个\n" + tools.joinToString(" · ") { it.name }
                        } catch (e: CancellationException) { throw e }
                        catch (_: Exception) { report = "服务连接失败，请检查地址和网络。" }
                        finally { testing = false }
                    }
                }) { Text(if (testing) "检测中…" else "检测工具") }
                Remove("服务") { save(servers.filterNot { it.id == server.id }) }
            }
            if (report.isNotBlank()) Text(report, fontSize = 13.sp)
        }
    } }
    Panel("添加服务") {
        OutlinedTextField(name, { name = it }, label = { Text("名称") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(url, { url = it }, label = { Text("HTTPS 地址") }, placeholder = { Text("https://example.com/mcp") },
            singleLine = true, modifier = Modifier.fillMaxWidth())
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        Button(enabled = name.isNotBlank() && url.isNotBlank(), modifier = Modifier.fillMaxWidth(), onClick = {
            val endpoint = url.trim()
            val uri = runCatching { URI(endpoint) }.getOrNull()
            error = when {
                uri?.host == null || uri.userInfo != null || uri.query != null || uri.fragment != null ||
                    !(uri.scheme == "https" || uri.scheme == "http" && uri.host in setOf("localhost", "127.0.0.1")) ->
                    "请填写 HTTPS 地址，勿包含凭据或查询参数。"
                servers.any { it.url == endpoint } -> "此地址已添加。"
                else -> {
                    save(servers + McpServerConfig(UUID.randomUUID().toString(), name.trim(), endpoint, true))
                    name = ""; url = ""; ""
                }
            }
        }) { Text("添加 MCP 服务") }
    }
}

@Composable
internal fun MemoryPage(container: AppContainer) {
    var data by remember { mutableStateOf<List<MemoryEntity>?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(refresh) {
        data = container.repository.getMemories().filter { (it.expiresAt ?: Long.MAX_VALUE) > System.currentTimeMillis() }
            .sortedByDescending { it.updatedAt }
    }
    val records = data ?: return
    Panel("已保存 · ${records.size}") {
        if (records.isEmpty()) Text("还没有记忆。试试在会话里说「记住偏好：回答简短一些」。", fontSize = 14.sp)
        records.forEachIndexed { i, entry -> key(entry.memoryId) {
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            var reveal by remember { mutableStateOf(false) }
            var value by remember { mutableStateOf("") }
            LaunchedEffect(reveal, entry.content) {
                value = if (reveal || !entry.sensitive) withContext(Dispatchers.IO) { MemoryCrypto.decrypt(entry.content) } else ""
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (entry.sensitive) "本机记忆" else if (entry.source == "auto") "自动提取" else "个人偏好",
                    Modifier.weight(1f), color = MaterialTheme.colorScheme.secondary, fontSize = 13.sp)
                if (entry.sensitive) TextButton(onClick = { reveal = !reveal }) { Text(if (reveal) "隐藏" else "查看") }
                Remove("这条记忆") { scope.launch { container.repository.deleteMemory(entry.memoryId); refresh++ } }
            }
            if (value.isNotBlank()) Text(value, fontSize = 15.sp, lineHeight = 22.sp)
        } }
    }
}

@Composable
internal fun SkillPage(container: AppContainer) {
    val store = container.skillStore
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    var data by remember { mutableStateOf<List<SkillDefinition>?>(null) }
    LaunchedEffect(refresh) {
        data = store.list().groupBy { it.skillId }.values.map { versions -> versions.maxBy { it.version } }
    }
    val skills = data ?: return
    if (skills.isEmpty()) Panel("等待学习") {
        Text("两次成功完成相似的低风险查询后，助理可以保存查询流程。下次只需换个关键词。", fontSize = 14.sp, lineHeight = 22.sp)
    }
    skills.forEach { skill -> key(skill.skillId, skill.version) {
        val active = skill.lifecycleState == SkillLifecycleState.ACTIVE
        val pending = skill.lifecycleState == SkillLifecycleState.USER_APPROVAL
        var expanded by rememberSaveable { mutableStateOf(false) }
        Panel(skill.name) {
            Text("v${skill.version}   ·   ${skill.steps.size} 步   ·   ${skill.inputs.size} 个参数",
                color = MaterialTheme.colorScheme.secondary, fontSize = 13.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(if (active) MaterialTheme.colorScheme.positive else MaterialTheme.colorScheme.amber)
                Spacer(Modifier.width(8.dp))
                Text(when {
                    active -> "已启用"
                    pending -> "待审核"
                    skill.lifecycleState == SkillLifecycleState.NEEDS_HEAL -> "需要修复"
                    else -> "未启用"
                }, Modifier.weight(1f), fontSize = 14.sp)
                TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "收起" else "查看步骤") }
            }
            if (expanded) {
                skill.steps.forEachIndexed { i, step ->
                    Text("${i + 1}   " + when (step.action) {
                        "LOOKUP" -> "查询资料"
                        "THINK" -> "分析整理"
                        "SCREEN" -> "虚拟屏操作"
                        else -> step.action
                    }, fontSize = 14.sp)
                }
                if (skill.skillId.startsWith("flow-")) Text("运行 ${skill.skillId} " +
                    skill.inputs.joinToString(" | ") { it.name }, fontSize = 13.sp)
            }
            if (pending) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { scope.launch { store.approve(skill.skillId, skill.version); refresh++ } }) { Text("启用技能") }
                OutlinedButton(onClick = { scope.launch { store.reject(skill.skillId, skill.version); refresh++ } }) { Text("拒绝") }
            }
            if (active || skill.lifecycleState == SkillLifecycleState.SUSPENDED && skill.dryRunPassed &&
                SkillLifecyclePolicy.stateAfterUpgrade(skill.copy(lifecycleState = SkillLifecycleState.ACTIVE),
                    BuildConfig.VERSION_CODE) == SkillLifecycleState.ACTIVE) {
                OutlinedButton(onClick = { scope.launch {
                    if (store.getLatest(skill.skillId) == skill) {
                        store.save(skill.copy(lifecycleState = if (active) SkillLifecycleState.SUSPENDED else SkillLifecycleState.ACTIVE))
                        if (active) container.repository.closeSkillCard(skill.skillId, skill.version, "已停用 · ${skill.name}")
                    }
                    refresh++
                } }) { Text(if (active) "停用技能" else "重新启用") }
            }
        }
    } }
}
