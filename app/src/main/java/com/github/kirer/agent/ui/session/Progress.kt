package com.github.kirer.agent.ui.session

import android.view.MotionEvent
import android.view.SurfaceHolder
import kotlinx.coroutines.launch
import android.view.SurfaceView
import androidx.compose.foundation.layout.*
import com.github.kirer.agent.ui.theme.*
import com.github.kirer.agent.ui.theme.Symbol
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.em
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.kirer.agent.execution.VirtualDisplaySession
import com.github.kirer.agent.orchestrator.Conclusion

@Composable
internal fun ResultBody(summary: String, job: String) {
    val report = remember(summary) { if (summary.startsWith("{")) Conclusion.parse(summary) else null }
    SelectionContainer {
        Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text(report?.text ?: summary, fontSize = LocalChatFontSize.current, lineHeight = 1.625.em)
            if (report != null && report.facts.isNotEmpty()) Spacer(Modifier.height(6.dp))
            report?.facts?.forEach { (label, value) ->
                HorizontalDivider(Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
                    Text(value, Modifier.weight(2.2f), fontSize = 14.sp, lineHeight = 21.sp)
                }
            }
            report?.sections?.forEachIndexed { block, section ->
                Spacer(Modifier.height(12.dp))
                if (section.title.isNotBlank()) Text(section.title, fontWeight = FontWeight.SemiBold)
                when (section.type) {
                    "checklist" -> ActionList(job, block, section.rows.map { it.first() })
                    "table" -> AdaptiveTable(section.rows)
                    "bars" -> {
                        val max = section.rows.maxOf { it[1].toDouble() }.takeIf { it > 0 } ?: 1.0
                        section.rows.forEach { row ->
                            Text(row.joinToString("  ·  "), fontSize = 13.sp, modifier = Modifier.padding(top = 7.dp))
                            LinearProgressIndicator(progress = { (row[1].toDouble() / max).toFloat() },
                                modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp))
                        }
                    }
                    else -> section.rows.forEachIndexed { i, row ->
                        Row(Modifier.padding(top = 7.dp)) {
                            Text(if (section.type == "steps") "${i + 1}. " else "•  ", color = MaterialTheme.colorScheme.primary)
                            Text(row.first(), fontSize = 14.sp, lineHeight = 21.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ScreenControls(jobId: String, stop: (String) -> Unit) {
    val live by VirtualDisplaySession.active.collectAsStateWithLifecycle()
    val screen = live?.takeIf { it.owner == jobId } ?: return
    key(screen) {
        var open by remember(screen) { mutableStateOf(false) }
        val waiting by screen.waitingForStep.collectAsStateWithLifecycle()
        LaunchedEffect(waiting) { if (waiting) open = false }
        val help by screen.control.help.collectAsStateWithLifecycle()
        val manual by screen.control.manual.collectAsStateWithLifecycle()
        val scope = rememberCoroutineScope()
        var busy by remember(screen) { mutableStateOf(false) }
        var failed by remember(screen) { mutableStateOf(false) }
        fun toggleControl() {
            if (busy) return
            busy = true
            scope.launch {
                try {
                    if (manual) screen.control.handBack() else screen.control.take()
                    failed = false
                } finally { busy = false }
            }
        }
        Glass(Modifier.fillMaxWidth(), 22) {
            Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(90.dp).aspectRatio(1080f / 2400f)
                    .background(androidx.compose.ui.graphics.Color.Black)
                    .clickable(onClickLabel = "放大虚拟屏") { open = true }) {
                    if (!open) AndroidView(modifier = Modifier.fillMaxSize(), factory = { context ->
                        SurfaceView(context).apply {
                            setSecure(true)
                            holder.setFixedSize(1080, 2400)
                            holder.addCallback(object : SurfaceHolder.Callback {
                                override fun surfaceCreated(holder: SurfaceHolder) = screen.preview(holder.surface)
                                override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit
                                override fun surfaceDestroyed(holder: SurfaceHolder) = screen.detach(holder.surface)
                            })
                        }
                    })
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("虚拟屏", fontWeight = FontWeight.SemiBold)
                    Text(if (help.isNotEmpty()) help else if (manual) "已接管 · 子任务暂停" else "实时画面 · 自动执行", fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.secondary)
                    FilledTonalButton(onClick = { open = true }) { Text("放大查看") }
                    TextButton(enabled = !busy, onClick = { if (!manual) open = true; toggleControl() }) {
                        Text(if (manual) "交还子 Agent" else "手动接管")
                    }
                }
            }
        }
        if (open) Dialog(onDismissRequest = { open = false },
            properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn, usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(Modifier.safeDrawingPadding().padding(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = { open = false }) { Text("退出预览") }
                        FilledTonalButton(enabled = !busy, onClick = { toggleControl() }) {
                            Text(if (manual) "交还子 Agent" else "手动接管")
                        }
                        TextButton(onClick = { open = false; stop(jobId) }) { Text("停止任务") }
                    }
                    AndroidView(modifier = Modifier.weight(1f).aspectRatio(1080f / 2400f)
                        .align(androidx.compose.ui.Alignment.CenterHorizontally), factory = { context ->
                        SurfaceView(context).apply {
                            setSecure(true)
                            var x = 0
                            var y = 0
                            var started = 0L
                            var valid = false
                            setOnTouchListener { view, event ->
                                if (!screen.control.manual.value || busy) return@setOnTouchListener false
                                val px = (event.x * 1080 / view.width).toInt()
                                val py = (event.y * 2400 / view.height).toInt()
                                when (event.actionMasked) {
                                    MotionEvent.ACTION_DOWN -> {
                                        x = px; y = py; started = event.eventTime; valid = true
                                    }
                                    MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> valid = false
                                    MotionEvent.ACTION_UP -> if (valid) {
                                        valid = false
                                        busy = true
                                        val duration = event.eventTime - started
                                        scope.launch {
                                            try { failed = !screen.gesture(x, y, px, py, duration) }
                                            finally { busy = false }
                                        }
                                    }
                                }
                                true
                            }
                            holder.setFixedSize(1080, 2400)
                            holder.addCallback(object : SurfaceHolder.Callback {
                                override fun surfaceCreated(holder: SurfaceHolder) = screen.preview(holder.surface)
                                override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit
                                override fun surfaceDestroyed(holder: SurfaceHolder) = screen.detach(holder.surface)
                            })
                        }
                    })
                    Text(when {
                        busy && manual -> "操作中…"
                        failed -> "操作未送达，请检查 Shizuku"
                        manual -> "已暂停子任务 · 可点击、长按、滑动。退出仍保持接管"
                        else -> "实时预览 · 接管后可手动操作"
                    }, fontSize = 13.sp,
                        fontWeight = FontWeight.Medium, modifier = Modifier.padding(10.dp))
                }
            }
        }
    }
}

@Composable
internal fun ResultActions(summary: String, edit: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var copied by remember(summary) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) { kotlinx.coroutines.delay(1600); copied = false }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        IconButton(onClick = {
            val report = Conclusion.parse(summary)
            val text = if (report == null) summary else buildString {
                appendLine(report.text)
                report.facts.forEach { appendLine("${it.first} · ${it.second}") }
                report.sections.forEach { block ->
                    appendLine(block.title)
                    block.rows.forEach { appendLine(it.joinToString("  ")) }
                }
            }.trim()
            context.getSystemService(android.content.ClipboardManager::class.java)
                .setPrimaryClip(android.content.ClipData.newPlainText("Agent", text))
            copied = true
        }) {
            Glyph(if (copied) Symbol.Check else Symbol.Copy, if (copied) "已复制" else "复制结果",
                if (copied) MaterialTheme.colorScheme.positive else MaterialTheme.colorScheme.secondary, 17)
        }
        IconButton(onClick = edit) { Glyph(Symbol.Edit, "修改指令", MaterialTheme.colorScheme.secondary, 17) }
    }
}

@Composable
private fun AdaptiveTable(rows: List<List<String>>) {
    val colors = MaterialTheme.colorScheme
    val header = rows.first()
    val stacked = header.size > 3 || rows.any { row -> row.any { it.length > 16 } } ||
        androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.2f
    if (stacked) {
        rows.drop(1).forEach { row ->
            Spacer(Modifier.height(10.dp))
            Glass(Modifier.fillMaxWidth(), 18) {
                Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(row.first(), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    for (i in 1..row.lastIndex) {
                        if (row[i].length < 24) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(header[i], fontSize = 13.sp, color = colors.secondary, modifier = Modifier.weight(1f))
                            Text(row[i], fontSize = 14.sp, modifier = Modifier.weight(2.2f))
                        } else {
                            Text(header[i], color = colors.secondary, fontSize = 12.sp)
                            Text(row[i], fontSize = 14.sp, lineHeight = 22.sp)
                        }
                    }
                }
            }
        }
    } else {
        Spacer(Modifier.height(10.dp))
        Glass(Modifier.fillMaxWidth(), 16) {
            Column {
                rows.forEachIndexed { i, row ->
                    if (i > 0) HorizontalDivider(color = colors.outlineVariant)
                    Row(Modifier.fillMaxWidth().background(if (i == 0) colors.primary.copy(.08f)
                        else androidx.compose.ui.graphics.Color.Transparent).padding(horizontal = 10.dp, vertical = 11.dp)) {
                        row.forEach { cell ->
                            Text(cell, Modifier.weight(1f).padding(horizontal = 4.dp), fontSize = 13.sp,
                                lineHeight = 19.sp, fontWeight = if (i == 0) FontWeight.SemiBold else FontWeight.Normal)
                        }
                    }
                }
            }
        }
    }
}


@Composable
private fun ActionList(job: String, block: Int, items: List<String>) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("checked_items", android.content.Context.MODE_PRIVATE) }
    val id = "$job/$block"
    var selected by remember(id) { mutableIntStateOf(prefs.getInt(id, 0)) }
    DisposableEffect(prefs, id) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { data, key ->
            if (key == id) selected = data.getInt(id, 0)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val palette = MaterialTheme.colorScheme
    val done = selected.countOneBits()
    Spacer(Modifier.height(8.dp))
    Glass(Modifier.fillMaxWidth(), 18) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LinearProgressIndicator(progress = { done.toFloat() / items.size }, color = palette.positive,
                    trackColor = palette.outlineVariant, modifier = Modifier.weight(1f).padding(end = 14.dp))
                Text("$done / ${items.size}", color = palette.secondary, fontSize = 12.sp)
            }
            items.forEachIndexed { i, title ->
                val bit = 1 shl i
                val checked = selected and bit != 0
                Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).toggleable(checked, role = androidx.compose.ui.semantics.Role.Checkbox) {
                    selected = selected xor bit
                    prefs.edit().putInt(id, selected).apply()
                }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked, null, colors = CheckboxDefaults.colors(checkedColor = palette.positive))
                    Text(title, modifier = Modifier.padding(start = 12.dp), fontSize = 15.sp,
                        color = if (checked) palette.secondary else palette.onSurface,
                        textDecoration = if (checked) androidx.compose.ui.text.style.TextDecoration.LineThrough else null)
                }
            }
        }
    }
}
