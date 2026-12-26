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
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val goals = remember(tasks) { tasks.filter { it.parentJobId == null }.associate { it.jobId to it.goal } }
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
    var draft by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    var searching by rememberSaveable { mutableStateOf(false) }
    val editor = remember { FocusRequester() }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    fun fill(text: String) {
        draft = TextFieldValue(text, TextRange(text.length))
        searching = false
        follow = false
        scope.launch {
            withFrameNanos { }
            editor.requestFocus()
            keyboard?.show()
        }
    }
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
            if (searching) HistorySearch(items, { i ->
                follow = false
                scope.launch { list.scrollToItem(i) }
            }, { searching = false }) else Row(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!fresh) Orb(30.dp, active > 0)
                Spacer(Modifier.width(6.dp))
                Text("Agent", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                if (active > 0) TextButton(onClick = {
                    val target = items.indexOfLast { card -> card.type == SessionItemType.TASK_CARD &&
                        SessionPayloads.parseTaskCard(card.payloadJson)?.status?.isTerminal == false }
                    if (target >= 0) scope.launch { list.animateScrollToItem(target) }
                }) {
                    StatusDot(colors.amber)
                    Spacer(Modifier.width(7.dp))
                    Text("$active 项进行中")
                }
                if (!fresh) IconButton(onClick = { searching = true }) { Glyph(Symbol.Search, "搜索对话", size = 20) }
                RoundAction(Symbol.Gear, "设置") { context.startActivity(Intent(context, SettingsActivity::class.java)) }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (fresh) StartPanel(::fill)
                else LazyColumn(state = list, modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(items, key = { it.itemId }) { item ->
                        SessionItemRow(item, children[item.jobId].orEmpty(), viewModel::stopTask,
                            { goals[item.jobId]?.let(::fill) }, viewModel::submit, viewModel::continueTask, viewModel::approve, viewModel::reject,
                            viewModel::resolveReconciliation, viewModel::selectOption,
                            viewModel::approveSkill, viewModel::rejectSkill)
                    }
                }
                if (!bottom && !fresh && items.isNotEmpty()) {
                    FilledTonalIconButton(modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = colors.primaryContainer,
                            contentColor = colors.primary),
                        onClick = { follow = true; scope.launch { list.animateScrollToItem(items.lastIndex) } }) {
                        Box(Modifier.rotate(180f)) { Glyph(Symbol.Up, "回到最新消息") }
                    }
                }
            }
            if (!searching) Composer(busy, draft, editor, { draft = it }) { text ->
                follow = true
                viewModel.submit(text)
            }
        }
    }
}

@Composable
private fun Composer(busy: Boolean, value: TextFieldValue, editor: FocusRequester, change: (TextFieldValue) -> Unit, send: (String) -> Unit) {
    val text = value.text
    var menu by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    fun submit() {
        if (busy || text.isBlank()) return
        send(text.trim())
        change(TextFieldValue())
        menu = false
        focus.clearFocus()
    }
    androidx.activity.compose.BackHandler(menu) { menu = false }
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        it.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { words -> change(TextFieldValue(text + words, TextRange(text.length + words.length))) }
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
                            val tone = when (icon) {
                                Symbol.Lock -> colors.amber
                                Symbol.Skill -> colors.positive
                                else -> colors.primary
                            }
                            Box(Modifier.size(34.dp).background(tone.copy(.1f), androidx.compose.foundation.shape.CircleShape),
                                contentAlignment = Alignment.Center) { Glyph(icon, tint = tone, size = 17) }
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
                BasicTextField(value, { change(it); menu = false }, Modifier.weight(1f).focusRequester(editor).padding(vertical = 9.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submit() }),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                    cursorBrush = SolidColor(colors.primary), maxLines = 5,
                    decorationBox = { inner ->
                        Box {
                            if (text.isEmpty()) Text("问我，或交给我去做…", color = colors.onSurfaceVariant)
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
                    FilledIconButton(enabled = !busy, onClick = ::submit) { Glyph(Symbol.Up, "发送", size = 21) }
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
    edit: () -> Unit,
    submit: (String) -> Unit,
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
                else -> if (text.startsWith("/skills disable ")) "停用快捷技能" else text
            }, true)
        }
        SessionItemType.ASSISTANT_MESSAGE -> MessageBubble(SessionPayloads.parseText(item.payloadJson), false)
        SessionItemType.TASK_CARD -> TaskCard(item, onContinue, steps, stop, edit)
        SessionItemType.INLINE_CONTROL_CARD -> ControlCard(
            item,
            submit,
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
            Text(text, Modifier.widthIn(max = 480.dp).then(if (fromUser) Modifier.widthIn(max = 390.dp)
                    .background(colors.primary.copy(alpha = .105f), androidx.compose.foundation.shape.RoundedCornerShape(19.dp,19.dp,5.dp,19.dp))
                    .padding(horizontal = 15.dp, vertical = 10.dp) else Modifier),
                color = if (fromUser) colors.onSurface else colors.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Start,
                fontSize = if (fromUser) 16.sp else 14.sp, lineHeight = 23.sp)
        }
    }
}

@Composable
private fun TaskCard(item: SessionItemEntity, onContinue: (String) -> Unit,
    steps: List<SessionItemEntity>, stop: (String) -> Unit, edit: () -> Unit) {
    val p = remember(item.payloadJson) { SessionPayloads.parseTaskCard(item.payloadJson) } ?: return
    val job = item.jobId ?: return
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    var expanded by rememberSaveable(job) { mutableStateOf(false) }
    val parts = remember(steps) { steps.mapNotNull { SessionPayloads.parseTaskCard(it.payloadJson) }.sortedBy { it.title } }
    val finished = parts.count { it.status.isTerminal }
    val succeeded = parts.count { it.status == TaskStatus.SUCCEEDED }
    val running = p.status == TaskStatus.RUNNING
    val plain = p.status == TaskStatus.SUCCEEDED && parts.isEmpty()
    val canExpand = parts.isNotEmpty() || running
    val tint = when (p.status) {
        TaskStatus.SUCCEEDED -> colors.positive
        TaskStatus.FAILED -> if (succeeded > 0) colors.amber else colors.error
        TaskStatus.RUNNING, TaskStatus.QUEUED -> colors.primary
        else -> colors.amber
    }
    val status = when (p.status) {
        TaskStatus.SUCCEEDED -> if (parts.any { it.title.contains("技能 ·") }) "已复用技能" else "已完成"
        TaskStatus.FAILED -> if (succeeded > 0) "部分完成" else "未完成"
        TaskStatus.RUNNING -> when {
            parts.isEmpty() -> "正在处理"
            finished == parts.size -> "正在整理结论"
            else -> "正在执行"
        }
        TaskStatus.QUEUED -> "排队中"
        TaskStatus.CANCELLED -> "已取消"
        TaskStatus.PAUSED_BY_USER -> "已暂停"
        TaskStatus.WAITING_USER -> "待确认"
        TaskStatus.NEEDS_RECONCILIATION -> "待核对"
        else -> "等待继续"
    }
    Column(Modifier.fillMaxWidth()) {
        if (!plain) Glass(Modifier.fillMaxWidth(), 19) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp)
                    .clickable(enabled = canExpand) { expanded = !expanded },
                    verticalAlignment = Alignment.CenterVertically) {
                    if (running) CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                    else StatusDot(tint)
                    Spacer(Modifier.width(9.dp))
                    Text(status, Modifier.weight(1f), color = tint, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    if (running) {
                        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
                        LaunchedEffect(job) { while (true) { kotlinx.coroutines.delay(1000); now = System.currentTimeMillis() } }
                        val seconds = ((now - item.updatedAt) / 1000).coerceAtLeast(0)
                        if (seconds >= 3) Text("${seconds}s", color = colors.secondary, fontSize = 12.sp, modifier = Modifier.padding(end = 8.dp))
                    }
                    if (parts.isNotEmpty()) Text("子任务 $succeeded/${parts.size}", fontSize = 12.sp, color = colors.onSurfaceVariant)
                    if (canExpand) Box(Modifier.padding(start = 8.dp).rotate(if (expanded) 90f else 0f)) {
                        Glyph(Symbol.Next, if (expanded) "收起过程" else "查看过程", colors.secondary, 15)
                    }
                }
                if (running) {
                    if (parts.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            parts.forEach { part ->
                                val color = when (part.status) {
                                    TaskStatus.SUCCEEDED -> colors.positive
                                    TaskStatus.FAILED -> colors.error
                                    TaskStatus.RUNNING -> colors.primary
                                    else -> colors.outlineVariant
                                }
                                Box(Modifier.weight(1f).height(3.dp).background(color, androidx.compose.foundation.shape.CircleShape))
                            }
                        }
                        parts.firstOrNull { it.status == TaskStatus.RUNNING }?.let {
                            Text(it.title, fontSize = 13.sp, color = colors.onSurfaceVariant)
                        }
                    }
                    ScreenControls(job, stop)
                }
                AnimatedVisibility(expanded && canExpand) {
                    Column {
                        if (parts.isEmpty()) Text("主 Agent 正在分析请求", fontSize = 13.sp)
                        parts.forEachIndexed { index, part ->
                            key(index) {
                                var details by rememberSaveable { mutableStateOf(false) }
                                HorizontalDivider(color = colors.outlineVariant)
                                Row(Modifier.fillMaxWidth().clickable { details = !details }.padding(vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Text(part.title, Modifier.weight(1f), fontSize = 14.sp)
                                    Text(when (part.status) {
                                        TaskStatus.SUCCEEDED -> "完成"
                                        TaskStatus.FAILED -> "失败"
                                        TaskStatus.CANCELLED -> "取消"
                                        TaskStatus.RUNNING -> "执行中"
                                        else -> "等待"
                                    }, color = if (part.status == TaskStatus.FAILED) colors.error else colors.primary, fontSize = 12.sp)
                                    Box(Modifier.padding(start = 6.dp).rotate(if (details) 90f else 0f)) {
                                        Glyph(Symbol.Next, "步骤详情", colors.secondary, 13)
                                    }
                                }
                                if (details) SelectionContainer { Text(part.summary, Modifier.padding(bottom = 10.dp),
                                    fontSize = 13.sp, lineHeight = 21.sp, color = colors.onSurfaceVariant) }
                            }
                        }
                        if (running) TextButton(onClick = { stop(job) }) { Text("停止任务", color = colors.error) }
                    }
                }
                if (!p.status.isTerminal && !running) {
                    Text(p.summary, fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
                    if (p.canContinue) Button(onClick = { onContinue(job) }) { Text("继续任务") }
                }
            }
        }
        if (p.status.isTerminal && p.summary.isNotBlank()) {
            if (!plain) Spacer(Modifier.height(5.dp))
            ResultBody(p.summary, job)
            if (p.status == TaskStatus.FAILED && p.summary.contains("配置真实模型"))
                TextButton(onClick = { context.startActivity(Intent(context, SettingsActivity::class.java)) }) { Text("配置模型") }
            ResultActions(p.summary, edit)
        }
    }
}

@Composable
private fun ControlCard(
    item: SessionItemEntity,
    submit: (String) -> Unit,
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
                    "AUTO_SKILL", "SKILL_CARD", "SKILLS" -> Symbol.Skill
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
                "AUTO_SKILL" -> payload.skillId?.let { id ->
                    TextButton(onClick = { submit("/skills disable $id") }) { Text("停用自动复用") }
                }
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
