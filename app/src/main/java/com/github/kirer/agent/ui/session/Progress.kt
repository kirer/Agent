package com.github.kirer.agent.ui.session

import android.view.MotionEvent
import android.view.SurfaceHolder
import kotlinx.coroutines.launch
import android.view.SurfaceView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.kirer.agent.execution.VirtualDisplaySession
import com.github.kirer.agent.orchestrator.Conclusion

@Composable
internal fun ResultBody(summary: String) {
    val report = remember(summary) { if (summary.startsWith("{")) Conclusion.parse(summary) else null }
    SelectionContainer {
        Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text(report?.text ?: summary, fontSize = 15.sp, lineHeight = 23.sp)
            report?.facts?.forEach { (label, value) ->
                HorizontalDivider(Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
                    Text(value, Modifier.weight(2.2f), fontSize = 14.sp, lineHeight = 21.sp)
                }
            }
            report?.sections?.forEach { section ->
                Spacer(Modifier.height(12.dp))
                if (section.title.isNotBlank()) Text(section.title, fontWeight = FontWeight.SemiBold)
                when (section.type) {
                    "table" -> Column(Modifier.horizontalScroll(rememberScrollState())) {
                        section.rows.forEachIndexed { i, row ->
                            Row(Modifier.background(if (i == 0) MaterialTheme.colorScheme.surfaceVariant
                                else androidx.compose.ui.graphics.Color.Transparent)) {
                                row.forEach { cell ->
                                    Text(cell, Modifier.width(126.dp).padding(7.dp), fontSize = 13.sp,
                                        fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Normal)
                                }
                            }
                        }
                    }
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
    var open by remember(screen) { mutableStateOf(false) }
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
    Row {
        TextButton(onClick = { open = true }) { Text(if (manual) "接管中 · 返回虚拟屏" else "打开虚拟屏") }
        TextButton(enabled = !busy, onClick = { if (!manual) open = true; toggleControl() }) {
            Text(if (manual) "交还子 Agent" else "手动接管")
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
                            override fun surfaceDestroyed(holder: SurfaceHolder) = screen.preview(null)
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
