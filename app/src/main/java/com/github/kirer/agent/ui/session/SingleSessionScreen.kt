package com.github.kirer.agent.ui.session

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.kirer.agent.data.SessionPayloads
import com.github.kirer.agent.data.local.SessionItemEntity
import com.github.kirer.agent.data.local.SessionItemType
import com.github.kirer.agent.domain.TaskStatus
import com.github.kirer.agent.ui.settings.SettingsActivity

@Composable
fun SingleSessionScreen(viewModel: SessionViewModel = viewModel()) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    val busy by viewModel.isBusy.collectAsStateWithLifecycle()
    var input by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val context = LocalContext.current

    LaunchedEffect(items.lastOrNull()?.itemId) {
        if (items.isNotEmpty()) listState.animateScrollToItem(items.lastIndex)
    }

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(
                    MaterialTheme.colorScheme.primary.copy(alpha = .12f),
                    Color.Transparent, MaterialTheme.colorScheme.secondary.copy(alpha = .06f),
                )))
                .windowInsetsPadding(WindowInsets.systemBars)
                .imePadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Agent",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "个人助理",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = {
                    context.startActivity(Intent(context, SettingsActivity::class.java))
                }) { Text("设置") }
            }
            HorizontalDivider()
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(items, key = { it.itemId }) { item ->
                    SessionItemRow(
                        item = item,
                        onContinue = viewModel::continueTask,
                        onApprove = viewModel::approve,
                        onReject = viewModel::reject,
                        onReconcile = viewModel::resolveReconciliation,
                        onSelect = viewModel::selectOption,
                        onApproveSkill = viewModel::approveSkill,
                        onRejectSkill = viewModel::rejectSkill,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(horizontal = 12.dp)) {
                listOf("任务" to "/tasks", "记忆" to "/memory", "技能" to "/skills", "体检" to "/doctor").forEach { (label, command) ->
                    TextButton(onClick = { viewModel.submit(command) }, enabled = !busy) { Text(label) }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("输入指令…") },
                    enabled = !busy,
                    shape = RoundedCornerShape(26.dp),
                    maxLines = 4,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        val text = input.trim()
                        if (text.isNotEmpty()) {
                            viewModel.submit(text)
                            input = ""
                        }
                    },
                    enabled = !busy && input.isNotBlank(),
                ) {
                    Text(if (busy) "…" else "发送")
                }
            }
        }
    }
}

@Composable
private fun SessionItemRow(
    item: SessionItemEntity,
    onContinue: (String) -> Unit,
    onApprove: (String) -> Unit,
    onReject: (String) -> Unit,
    onReconcile: (String, Boolean) -> Unit,
    onSelect: (String) -> Unit,
    onApproveSkill: (String, Int) -> Unit,
    onRejectSkill: (String, Int) -> Unit,
) {
    when (item.type) {
        SessionItemType.USER_MESSAGE -> MessageBubble(SessionPayloads.parseText(item.payloadJson), true)
        SessionItemType.ASSISTANT_MESSAGE -> MessageBubble(SessionPayloads.parseText(item.payloadJson), false)
        SessionItemType.TASK_CARD -> TaskCard(item, onContinue)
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
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (fromUser) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = if (fromUser) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            modifier = Modifier.fillMaxWidth(0.9f),
        ) {
            Text(
                text = text,
                modifier = Modifier.padding(12.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun TaskCard(item: SessionItemEntity, onContinue: (String) -> Unit) {
    val payload = SessionPayloads.parseTaskCard(item.payloadJson) ?: return
    var expanded by rememberSaveable(item.itemId) { mutableStateOf(false) }
    val compact = payload.child && payload.status == TaskStatus.SUCCEEDED
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = .18f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (payload.child) "子任务" else "任务", style = MaterialTheme.typography.labelSmall)
                Text(
                    text = when (payload.status) {
                        TaskStatus.SUCCEEDED -> "已完成"
                        TaskStatus.FAILED -> "未完成"
                        TaskStatus.RUNNING -> "处理中"
                        TaskStatus.QUEUED -> "排队中"
                        TaskStatus.CANCELLED -> "已取消"
                        TaskStatus.WAITING_USER -> "等待确认"
                        TaskStatus.PAUSED_BY_USER -> "已暂停"
                        TaskStatus.NEEDS_RECONCILIATION -> "待核对"
                        else -> "等待继续"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = taskStatusColor(payload.status),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(payload.title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (compact) TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "收起" else "详情") }
            }
            if (payload.summary.isNotBlank() && (!compact || expanded)) {
                Text(payload.summary, style = MaterialTheme.typography.bodyMedium)
            }
            if (payload.canContinue && item.jobId != null) {
                Button(onClick = { onContinue(item.jobId) }) {
                    Text("继续任务")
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
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = .18f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(payload.title, style = MaterialTheme.typography.titleSmall)
            payload.lines.forEach { line ->
                Text("· $line", style = MaterialTheme.typography.bodySmall)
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

@Composable
private fun taskStatusColor(status: TaskStatus): Color {
    return when (status) {
        TaskStatus.SUCCEEDED -> Color(0xFF1B7F3B)
        TaskStatus.FAILED -> MaterialTheme.colorScheme.error
        TaskStatus.CANCELLED -> MaterialTheme.colorScheme.onSurfaceVariant
        TaskStatus.CHECKPOINTED, TaskStatus.RUNNING, TaskStatus.QUEUED -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}
