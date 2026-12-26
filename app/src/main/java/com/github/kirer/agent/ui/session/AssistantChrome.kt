package com.github.kirer.agent.ui.session

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.github.kirer.agent.ui.theme.*
import com.github.kirer.agent.ui.theme.Symbol
import com.github.kirer.agent.data.SessionPayloads
import com.github.kirer.agent.data.local.SessionItemEntity
import com.github.kirer.agent.data.local.SessionItemType

@Composable
internal fun Orb(size: Dp, moving: Boolean = false) {
    val dark = MaterialTheme.colorScheme.night
    val angle = if (moving) rememberInfiniteTransition(label = "orbit").animateFloat(0f, 360f,
        infiniteRepeatable(tween(14000, easing = LinearEasing)), label = "phase").value else 0f
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val blue = if (dark) Color(0xFF819AFF) else Color(0xFF506BEE)
        val mint = if (dark) Color(0xFF73F2D7) else Color(0xFF16BCA9)
        val sky = if (dark) Color(0xFFBFEFFF) else Color(0xFF52B9FF)
        drawCircle(Brush.radialGradient(listOf(blue.copy(.28f), Color.Transparent), radius = w*.72f), w*.72f)
        rotate(angle) {
            val ribbon = Brush.sweepGradient(listOf(blue, sky, mint, sky, blue))
            for (i in 0..17) rotate(i*3.6f) {
                drawOval(ribbon, Offset(w*.135f, w*(.29f-i*.004f)), androidx.compose.ui.geometry.Size(w*.73f,w*(.42f+i*.008f)),
                    alpha = .38f, style = Stroke(w*.026f))
            }
            rotate(116f) {
                drawOval(ribbon, Offset(w*.086f,w*.205f), androidx.compose.ui.geometry.Size(w*.828f,w*.59f), style = Stroke(w*.044f))
            }
        }
    }
}

@Composable
internal fun StartPanel(fill: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val space = (maxHeight * .14f).coerceIn(16.dp, 118.dp)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(space))
            Orb(92.dp, true)
            Spacer(Modifier.height(20.dp))
            Text("今天，想做点什么？", fontWeight = FontWeight.SemiBold, fontSize = 25.sp, letterSpacing = (-.6).sp)
            Spacer(Modifier.height(10.dp))
            Text("说出目标，我来安排步骤", fontSize = 14.sp, color = colors.secondary)
            Spacer(Modifier.height(38.dp))
            val suggestions = listOf(
                Triple(Symbol.Tasks, "安排一个轻松的周末", "帮我规划轻松的周末，分别安排室内和户外方案，列出出门清单。"),
                Triple(Symbol.Screen, "读网页，帮我提炼重点", "阅读网页，提炼三个重点并标明来源。网址 "),
                Triple(Symbol.Clock, "明早提醒我整理待办", "明天早上九点提醒我整理今天的待办。"))
            Glass(Modifier.widthIn(max = 430.dp).fillMaxWidth(), 24) {
                Column {
                    suggestions.forEachIndexed { i, (icon, label, draft) ->
                        if (i > 0) HorizontalDivider(Modifier.padding(start = 58.dp, end = 18.dp), color = colors.outlineVariant)
                        Row(Modifier.fillMaxWidth().clickable { fill(draft) }.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            val tone = listOf(colors.primary, colors.positive, colors.amber)[i]
                            Box(Modifier.size(32.dp).background(tone.copy(.11f), CircleShape), contentAlignment = Alignment.Center) {
                                Glyph(icon, tint = tone, size = 17)
                            }
                            Text(label, Modifier.weight(1f).padding(horizontal = 11.dp), fontSize = 14.sp)
                            Glyph(Symbol.Insert, "填入输入框", colors.secondary, 15)
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
internal fun HistorySearch(items: List<SessionItemEntity>, jump: (Int) -> Unit, close: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    var index by remember(query) { mutableIntStateOf(0) }
    val matches = remember(items, query) {
        if (query.isBlank()) emptyList() else items.indices.reversed().filter { i ->
            val item = items[i]
            when (item.type) {
                SessionItemType.USER_MESSAGE, SessionItemType.ASSISTANT_MESSAGE ->
                    SessionPayloads.parseText(item.payloadJson).contains(query, true)
                SessionItemType.TASK_CARD -> SessionPayloads.parseTaskCard(item.payloadJson)?.summary?.contains(query, true) == true
                SessionItemType.INLINE_CONTROL_CARD -> SessionPayloads.parseControlCard(item.payloadJson)?.let {
                    it.title.contains(query,true) || it.lines.any { line -> line.contains(query,true) }
                } == true
            }
        }
    }
    LaunchedEffect(matches,index) { matches.getOrNull(index)?.let(jump) }
    LaunchedEffect(Unit) { focus.requestFocus() }
    BackHandler { close() }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = close) { Glyph(Symbol.Back, "关闭搜索") }
        BasicTextField(query, { query = it }, Modifier.weight(1f).focusRequester(focus), singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = LocalContentColor.current),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary), decorationBox = { field ->
                if (query.isEmpty()) Text("搜索对话", color = MaterialTheme.colorScheme.secondary)
                field()
            })
        if (query.isNotEmpty()) Text(if (matches.isEmpty()) "无结果" else "${index + 1}/${matches.size}",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
        IconButton(enabled = matches.isNotEmpty(), onClick = { index = (index+1) % matches.size }) { Glyph(Symbol.Back, "更早") }
        IconButton(enabled = matches.isNotEmpty(), onClick = { index = (index+matches.size-1) % matches.size }) { Glyph(Symbol.Next, "更新") }
    }
}
