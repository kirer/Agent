package com.github.kirer.agent.ui.session

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.github.kirer.agent.diagnostics.DoctorChecker
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.kirer.agent.data.SessionPayloads
import com.github.kirer.agent.data.local.SessionItemEntity
import com.github.kirer.agent.data.local.SessionItemType
import com.github.kirer.agent.domain.TaskStatus
import com.github.kirer.agent.ui.settings.SettingsActivity
import com.github.kirer.agent.ui.theme.*
import com.github.kirer.agent.ui.theme.Symbol
import kotlinx.coroutines.launch

@Composable
fun SingleSessionScreen(viewModel: SessionViewModel = viewModel()) {
    val history by viewModel.items.collectAsStateWithLifecycle()
    val children by viewModel.children.collectAsStateWithLifecycle()
    val items = remember(history) {
        val visible = history.filterNot { it.type == SessionItemType.TASK_CARD && SessionPayloads.parseTaskCard(it.payloadJson)?.child == true }
        if (history.firstOrNull()?.type == SessionItemType.ASSISTANT_MESSAGE &&
            SessionPayloads.parseText(history.first().payloadJson).startsWith("今天想让我帮你做什么？")) visible.drop(1)
        else visible
    }
    val busy by viewModel.isBusy.collectAsStateWithLifecycle()
    val list = rememberLazyListState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bottom by remember { derivedStateOf { !list.canScrollForward } }
    var follow by remember { mutableStateOf(true) }
    LaunchedEffect(list.isScrollInProgress) {
        if (!list.isScrollInProgress) follow = !list.canScrollForward
    }
    LaunchedEffect(items.lastOrNull()?.itemId, items.lastOrNull()?.updatedAt) {
        if (follow && items.isNotEmpty()) list.scrollToItem(items.lastIndex)
    }
    var draft by rememberSaveable { mutableStateOf("") }
    val fresh = history.isNotEmpty() && items.isEmpty()
    LaunchedEffect(list, items.size) {
        snapshotFlow { list.layoutInfo.viewportEndOffset }.collect {
            if (follow && items.isNotEmpty() && !list.isScrollInProgress) list.scrollToItem(items.lastIndex)
        }
    }
    val active = remember(items) {
        items.count { it.type == SessionItemType.TASK_CARD && SessionPayloads.parseTaskCard(it.payloadJson)?.let { p ->
            !p.child && !p.status.isTerminal } == true }
    }
    val colors = MaterialTheme.colorScheme
    Atmosphere {
        Column(Modifier.align(Alignment.TopCenter).widthIn(max = 680.dp).fillMaxSize()
            .windowInsetsPadding(WindowInsets.systemBars).imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(7.dp))
                Glyph(Symbol.Skill, tint = colors.primary, size = 22)
                Spacer(Modifier.width(9.dp))
                Text("Agent", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                if (active > 0) TextButton(onClick = { viewModel.submit("/tasks") }) {
                    StatusDot(colors.amber)
                    Spacer(Modifier.width(7.dp))
                    Text("$active 项待处理")
                }
                RoundAction(Symbol.Gear, "设置") { context.startActivity(Intent(context, SettingsActivity::class.java)) }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (fresh) Welcome { draft = it }
                else LazyColumn(state = list, modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(items, key = { it.itemId }) { item ->
                        SessionItemRow(item, children[item.jobId].orEmpty(), viewModel::stopTask, viewModel::continueTask, viewModel::approve, viewModel::reject,
                            viewModel::resolveReconciliation, viewModel::selectOption,
                            viewModel::approveSkill, viewModel::rejectSkill)
                    }
                }
                if (!bottom && !fresh && items.isNotEmpty()) {
                    FilledTonalIconButton(modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp),
                        onClick = { follow = true; scope.launch { list.animateScrollToItem(items.lastIndex) } }) {
                        Box(Modifier.rotate(180f)) { Glyph(Symbol.Up, "回到最新消息") }
                    }
                }
            }
            Composer(busy, draft, { draft = it }) { text ->
                follow = true
                viewModel.submit(text)
            }
        }
    }
}

@Composable
private fun Welcome(fill: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 26.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Glyph(Symbol.Skill, tint = colors.primary, size = 42)
        Text("今天想做什么？", fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
        Text("告诉我目标，或从一个例子开始。", color = colors.onSurfaceVariant, fontSize = 14.sp)
        Spacer(Modifier.height(4.dp))
        Glass(Modifier.fillMaxWidth()) {
            Column {
                listOf(Triple(Symbol.Tasks, "规划周末", "帮我安排一个轻松的周末，再列一份出门清单。"),
                    Triple(Symbol.Clock, "设置提醒", "明天下午三点提醒我整理本周笔记。"),
                    Triple(Symbol.Memory, "记下偏好", "记住偏好：先给结论，回答尽量简短。")).forEachIndexed { i, (icon, title, example) ->
                    if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colors.outlineVariant)
                    Row(Modifier.fillMaxWidth().clickable { fill(example) }.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Glyph(icon, tint = colors.primary)
                        Text(title, Modifier.weight(1f), fontSize = 15.sp)
                        Glyph(Symbol.Next, "填入示例", colors.secondary, 15)
                    }
                }
            }
        }
    }
}

@Composable
private fun Composer(busy: Boolean, text: String, change: (String) -> Unit, send: (String) -> Unit) {
    var menu by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        it.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { words -> change(text + words) }
    }
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 12.dp)) {
        AnimatedVisibility(menu) {
            Glass(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                Row(Modifier.fillMaxWidth().padding(8.dp)) {
                    listOf(Triple(Symbol.Tasks, "任务", "/tasks"), Triple(Symbol.Lock, "审批", "/approvals"),
                        Triple(Symbol.Memory, "记忆", "/memory"), Triple(Symbol.Skill, "技能", "/skills"),
                        Triple(Symbol.Doctor, "体检", "/doctor")).forEach { (icon, title, cmd) ->
                        Column(Modifier.weight(1f).clickable(enabled = !busy) { menu = false; send(cmd) }
                            .padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Glyph(icon, tint = colors.primary)
                            Spacer(Modifier.height(5.dp))
                            Text(title, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
        Glass(Modifier.fillMaxWidth(), 29) {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { menu = !menu; focus.clearFocus() }) {
                    Box(Modifier.rotate(if (menu) 45f else 0f)) { Glyph(Symbol.Plus, if (menu) "收起" else "快捷操作", size = 23) }
                }
                BasicTextField(text, { change(it); menu = false }, Modifier.weight(1f).padding(vertical = 9.dp),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                    cursorBrush = SolidColor(colors.primary), maxLines = 5,
                    decorationBox = { inner ->
                        Box {
                            if (text.isEmpty()) Text("输入指令…", color = colors.onSurfaceVariant)
                            inner()
                        }
                    })
                if (text.isBlank()) {
                    IconButton(onClick = {
                        try {
                            voice.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM))
                        } catch (_: ActivityNotFoundException) {
                            Toast.makeText(context, "设备没有可用的语音识别服务", Toast.LENGTH_SHORT).show()
                        }
                    }) { Glyph(Symbol.Mic, "语音输入", colors.onSurfaceVariant, 21) }
                } else {
                    FilledIconButton(enabled = !busy, onClick = {
                        send(text.trim()); change(""); menu = false; focus.clearFocus()
                    }) { Glyph(Symbol.Up, "发送", size = 21) }
                }
            }
        }
    }
}

@Composable
private fun SessionItemRow(
    item: SessionItemEntity,
    steps: List<SessionItemEntity>,
    stop: (String) -> Unit,
    onContinue: (String) -> Unit,
    onApprove: (String) -> Unit,
    onReject: (String) -> Unit,
    onReconcile: (String, Boolean) -> Unit,
    onSelect: (String) -> Unit,
    onApproveSkill: (String, Int) -> Unit,
    onRejectSkill: (String, Int) -> Unit,
) {
    when (item.type) {
        SessionItemType.USER_MESSAGE -> {
            val text = SessionPayloads.parseText(item.payloadJson)
            MessageBubble(when (text) {
                "/tasks" -> "查看任务"
                "/doctor" -> "检查设备状态"
                "/memory" -> "查看记忆"
                "/skills" -> "查看技能"
                "/approvals" -> "查看待审批事项"
                else -> text
            }, true)
        }
        SessionItemType.ASSISTANT_MESSAGE -> MessageBubble(SessionPayloads.parseText(item.payloadJson), false)
        SessionItemType.TASK_CARD -> TaskCard(item, onContinue, steps, stop)
        SessionItemType.INLINE_CONTROL_CARD -> ControlCard(
            item,
            onApprove,
            onReject,
            onReconcile,
            onSelect,
            onApproveSkill,
            onRejectSkill,
        )
    }
}

@Composable
private fun MessageBubble(text: String, fromUser: Boolean) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = 3.dp, vertical = 4.dp),
        horizontalArrangement = if (fromUser) Arrangement.End else Arrangement.Start) {
        if (!fromUser) {
            Box(Modifier.padding(top = 3.dp, end = 9.dp)) { Glyph(Symbol.Skill, tint = colors.primary, size = 16) }
        }
        SelectionContainer {
            Text(text, Modifier.widthIn(max = 480.dp).then(if (fromUser) Modifier.fillMaxWidth(.87f) else Modifier),
                color = if (fromUser) colors.onSurface else colors.onSurfaceVariant,
                textAlign = if (fromUser) androidx.compose.ui.text.style.TextAlign.End else androidx.compose.ui.text.style.TextAlign.Start,
                fontSize = if (fromUser) 16.sp else 14.sp, lineHeight = 23.sp)
        }
    }
}

@Composable
private fun TaskCard(item: SessionItemEntity, onContinue: (String) -> Unit,
    steps: List<SessionItemEntity> = emptyList(), stop: (String) -> Unit = {}) {
    val p = SessionPayloads.parseTaskCard(item.payloadJson) ?: return
    val context = LocalContext.current
    var expanded by rememberSaveable(item.itemId) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val status = when (p.status) {
        TaskStatus.SUCCEEDED -> "已完成"
        TaskStatus.FAILED -> "未完成"
        TaskStatus.RUNNING -> if (p.child) "执行中" else "正在处理"
        TaskStatus.QUEUED -> "排队中"
        TaskStatus.CANCELLED -> "已取消"
        TaskStatus.PAUSED_BY_USER -> "已暂停"
        TaskStatus.WAITING_USER -> "待确认"
        TaskStatus.NEEDS_RECONCILIATION -> "待核对"
        TaskStatus.RECOVERING -> "恢复中"
        else -> "等待继续"
    }
    val collapsible = if (p.child) p.status.isTerminal else steps.isNotEmpty() || p.status == TaskStatus.RUNNING
    val tint = when (p.status) {
        TaskStatus.SUCCEEDED -> colors.positive
        TaskStatus.FAILED -> colors.error
        TaskStatus.CANCELLED -> colors.secondary
        TaskStatus.RUNNING, TaskStatus.QUEUED -> colors.primary
        else -> colors.amber
    }
    Glass(Modifier.fillMaxWidth(), if (p.child) 17 else 22) {
        Column(Modifier.fillMaxWidth()
            .then(if (collapsible) Modifier.clickable { expanded = !expanded } else Modifier)
            .padding(horizontal = 16.dp, vertical = if (p.child) 11.dp else 15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 26.dp)) {
                if (p.status == TaskStatus.RUNNING) CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 2.dp)
                else StatusDot(tint)
                Spacer(Modifier.width(9.dp))
                Text(if (p.child) p.title else status, Modifier.weight(1f),
                    color = if (p.child) colors.onSurface else tint, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                if (!p.child && steps.isNotEmpty()) {
                    val done = steps.count { SessionPayloads.parseTaskCard(it.payloadJson)?.status?.isTerminal == true }
                    Text("子任务 $done/${steps.size}", fontSize = 12.sp, color = colors.onSurfaceVariant)
                }
                if (p.child) Text(status, color = tint, fontSize = 12.sp)
                if (collapsible) Box(Modifier.padding(start = 8.dp).rotate(if (expanded) 90f else 0f)) {
                    Glyph(Symbol.Next, if (expanded) "收起" else "查看", colors.secondary, 14)
                }
            }
            if (!p.child && p.status.isTerminal) ResultBody(p.summary)
            if (!p.child && p.status == TaskStatus.RUNNING && item.jobId != null) {
                ScreenControls(item.jobId, stop)
            }
            AnimatedVisibility(visible = !collapsible || expanded) {
                Column {
                if (!p.child && !p.status.isTerminal) Text(p.title, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                if (!p.child) {
                    if (p.status == TaskStatus.RUNNING && steps.isEmpty()) Text("主 Agent 正在分析请求", fontSize = 13.sp)
                    for (step in steps) key(step.itemId) {
                        Spacer(Modifier.height(8.dp))
                        TaskCard(step, onContinue)
                    }
                    if (p.status == TaskStatus.RUNNING && steps.isNotEmpty() &&
                        steps.all { SessionPayloads.parseTaskCard(it.payloadJson)?.status?.isTerminal == true })
                        Text("主 Agent 正在汇总结论", fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                }
                if (p.summary.isNotBlank() && (p.child || (!p.status.isTerminal && p.status != TaskStatus.RUNNING))) {
                    SelectionContainer {
                        Text(p.summary, Modifier.padding(top = 6.dp), fontSize = if (p.child) 14.sp else 15.sp,
                            lineHeight = 23.sp, color = if (p.child) colors.onSurfaceVariant else colors.onSurface)
                    }
                }
                if (p.status == TaskStatus.FAILED && p.summary.contains("配置真实模型")) {
                    TextButton(onClick = { context.startActivity(Intent(context, SettingsActivity::class.java)) }) { Text("配置模型") }
                }
                if (p.canContinue && item.jobId != null) Button(onClick = { onContinue(item.jobId) }) { Text("继续任务") }
                }
            }
        }
    }
}

@Composable
private fun ControlCard(
    item: SessionItemEntity,
    onApprove: (String) -> Unit,
    onReject: (String) -> Unit,
    onReconcile: (String, Boolean) -> Unit,
    onSelect: (String) -> Unit,
    onApproveSkill: (String, Int) -> Unit,
    onRejectSkill: (String, Int) -> Unit,
) {
    val context = LocalContext.current
    val payload = SessionPayloads.parseControlCard(item.payloadJson) ?: return
    val palette = MaterialTheme.colorScheme
    var lines by remember(item.payloadJson) { mutableStateOf(payload.lines) }
    if (payload.kind == "DOCTOR") {
        LifecycleResumeEffect(item.itemId) {
            lines = DoctorChecker.check(context).lines
            onPauseOrDispose { }
        }
    }
    Glass(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val icon = when (payload.kind) {
                    "MEMORY" -> Symbol.Memory
                    "SKILL_CARD", "SKILLS" -> Symbol.Skill
                    "DOCTOR" -> Symbol.Doctor
                    "PLAN", "APPROVAL_CARD", "RECONCILE_CARD", "MCP_RECONCILE" -> Symbol.Lock
                    else -> Symbol.Tasks
                }
                Glyph(icon, tint = if (icon == Symbol.Lock) palette.amber else palette.primary)
                Spacer(Modifier.width(9.dp))
                Text(payload.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            lines.forEachIndexed { index, line ->
                if (index > 0) HorizontalDivider(color = palette.outlineVariant)
                SelectionContainer { Text(line, style = MaterialTheme.typography.bodyMedium, color = palette.onSurfaceVariant) }
            }
            when (payload.kind) {
                "PLAN", "APPROVAL_CARD" -> payload.approvalId?.let { approvalId ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onApprove(approvalId) }) { Text(if (payload.kind == "PLAN") "确认执行" else "批准并发送") }
                        OutlinedButton(onClick = { onReject(approvalId) }) { Text("拒绝") }
                    }
                }

                "MCP_RECONCILE", "RECONCILE_CARD" -> payload.reconcileId?.let { actionId ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onReconcile(actionId, true) }) { Text(if (payload.kind == "MCP_RECONCILE") "已写入" else "已发送") }
                        OutlinedButton(onClick = { onReconcile(actionId, false) }) { Text(if (payload.kind == "MCP_RECONCILE") "未写入" else "未发送") }
                    }
                }

                "DRAFT_CARD" -> payload.packageName?.let { packageName ->
                    OutlinedButton(
                        onClick = {
                            context.packageManager.getLaunchIntentForPackage(packageName)?.let { intent ->
                                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        },
                    ) {
                        Text("打开目标 App")
                    }
                }

                "SELECTION_CARD" -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    payload.options.forEach { option ->
                        OutlinedButton(onClick = { onSelect(option.jobId) }) {
                            Text(option.label)
                        }
                    }
                }

                "SKILL_CARD" -> payload.skillId?.let { skillId ->
                    val version = payload.skillVersion ?: 0
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onApproveSkill(skillId, version) }) { Text("批准 Skill") }
                        OutlinedButton(onClick = { onRejectSkill(skillId, version) }) { Text("拒绝 Skill") }
                    }
                }

                "DOCTOR" -> OutlinedButton(onClick = {
                    context.startActivity(Intent(context, SettingsActivity::class.java))
                }) { Text("打开设置") }
            }
        }
    }
}
