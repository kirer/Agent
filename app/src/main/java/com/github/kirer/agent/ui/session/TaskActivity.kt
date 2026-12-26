package com.github.kirer.agent.ui.session

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.kirer.agent.AgentApplication
import com.github.kirer.agent.data.local.TaskEntity
import com.github.kirer.agent.domain.TaskStatus
import com.github.kirer.agent.ui.theme.*
import com.github.kirer.agent.ui.theme.Symbol
import kotlinx.coroutines.launch

class TaskActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val job = intent.getStringExtra("job") ?: return finish()
        val container = (application as AgentApplication).container
        val tasks = container.repository.observeTasks()
        setContent {
            val theme by container.settings.themeMode.collectAsStateWithLifecycle()
            val rows by tasks.collectAsStateWithLifecycle(initialValue = emptyList())
            val parent = rows.firstOrNull { it.jobId == job && it.parentJobId == null }
            val steps = rows.filter { it.parentJobId == job }.sortedBy { it.title }
            val scope = rememberCoroutineScope()
            AgentTheme(theme) {
                Atmosphere {
                    Column(Modifier.align(Alignment.TopCenter).widthIn(max = 680.dp).fillMaxSize().systemBarsPadding()) {
                        Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                            RoundAction(Symbol.Back, "返回会话") { finish() }
                            Text("任务详情", Modifier.align(Alignment.Center), fontWeight = FontWeight.SemiBold)
                        }
                        if (parent != null) TaskDetail(parent, steps, { finish() }) { id ->
                            scope.launch { container.runtimeManager.cancelTask(id) }
                        } else if (rows.isEmpty()) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                        else Text("这条任务记录已不存在。", Modifier.padding(24.dp))
                    }
                }
            }
        }
    }
}

private fun TaskStatus.label() = when (this) {
    TaskStatus.SUCCEEDED -> "已完成"
    TaskStatus.FAILED -> "未完成"
    TaskStatus.RUNNING -> "执行中"
    TaskStatus.CANCELLED -> "已取消"
    TaskStatus.WAITING_USER -> "等待确认"
    TaskStatus.NEEDS_RECONCILIATION -> "等待核对"
    TaskStatus.PAUSED_BY_USER -> "已暂停"
    else -> "等待执行"
}

@Composable
private fun TaskDetail(parent: TaskEntity, steps: List<TaskEntity>, back: () -> Unit, stop: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    val count = steps.count { it.status == TaskStatus.SUCCEEDED }
    val running = parent.status == TaskStatus.RUNNING
    val label = if (count > 0 && parent.status == TaskStatus.FAILED) "部分完成" else parent.status.label()
    val color = when (parent.status) {
        TaskStatus.SUCCEEDED -> c.positive
        TaskStatus.FAILED -> if (count == 0) c.error else c.amber
        else -> c.primary
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(color)
            Spacer(Modifier.width(8.dp))
            Text(label, color = color, fontSize = 14.sp, modifier = Modifier.weight(1f))
            if (running) TextButton(onClick = { stop(parent.jobId) }) { Text("停止任务", color = c.error) }
        }
        if (running) ScreenControls(parent.jobId, stop)
        SelectionContainer { Text(parent.goal, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 28.sp) }
        if (steps.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("子 Agent", Modifier.weight(1f), fontWeight = FontWeight.Medium)
                Text("完成 $count / ${steps.size}", color = c.secondary, fontSize = 13.sp)
            }
            Glass(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 15.dp)) {
                    steps.forEachIndexed { i, step ->
                        if (i > 0) HorizontalDivider(color = c.outlineVariant)
                        key(step.jobId) { StepRow(step, i + 1) }
                    }
                }
            }
        }
        if (!parent.status.isTerminal && !running) {
            Text(parent.resultSummary.orEmpty(), color = c.secondary)
            Button(onClick = back) { Text("返回会话处理") }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Orb(26.dp, running)
                Spacer(Modifier.width(8.dp))
                Text(when {
                    !running -> "主 Agent 结论"
                    steps.isEmpty() -> "正在分析请求"
                    steps.all { it.status.isTerminal } -> "正在汇总结果"
                    else -> "正在协调子任务"
                }, fontWeight = FontWeight.Medium)
            }
            if (!running) ResultBody(parent.resultSummary.orEmpty(), parent.jobId)
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun StepRow(step: TaskEntity, index: Int) {
    var open by rememberSaveable(step.jobId) { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    val tone = when (step.status) {
        TaskStatus.SUCCEEDED -> c.positive
        TaskStatus.FAILED -> c.error
        else -> c.primary
    }
    Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(28.dp).background(tone.copy(.12f), CircleShape), contentAlignment = Alignment.Center) {
            if (step.status == TaskStatus.RUNNING) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            else Text("$index", fontSize = 13.sp, color = tone)
        }
        Text(step.title.removePrefix("$index · "), Modifier.weight(1f), fontSize = 14.sp, lineHeight = 20.sp)
        Text(step.status.label(), fontSize = 12.sp, color = tone)
        Box(Modifier.rotate(if (open) 90f else 0f)) { Glyph(Symbol.Next, "子任务详情", c.secondary, 14) }
    }
    if (open) SelectionContainer {
        Column(Modifier.padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(step.goal, color = c.secondary, fontSize = 13.sp, lineHeight = 20.sp)
            Text(step.resultSummary.orEmpty(), fontSize = 14.sp, lineHeight = 22.sp)
        }
    }
}
