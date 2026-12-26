package com.github.kirer.agent.ui.theme

import android.app.Activity
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

val ColorScheme.night get() = background.luminance() < .4f
val ColorScheme.positive get() = if (night) Color(0xFF73DEB7) else Color(0xFF147757)
val ColorScheme.amber get() = if (night) Color(0xFFF4C87B) else Color(0xFF91550C)

enum class Symbol(val d: String) {
    More("M12 5v.6M12 11.7v.6M12 18.4v.6"),
    Search("M19 10.5a8 8 0 1 1-16 0a8 8 0 1 1 16 0M16.5 16.5L22 22"),
    Insert("M6 18L18 6M7 6H18V17"),
    Copy("M9 9H21V21H9ZM5 15H3V3H15V5"),
    Edit("M4 16L16 4L20 8L8 20L3 21ZM14 6L18 10"),
    Gear("M10 2h4l.7 2.6 2 .9 2.5-1.1 2 3.5-2 1.8.3 2.3-.3 2.3 2 1.8-2 3.5-2.5-1.1-2 .9L14 22h-4l-.7-2.6-2-.9-2.5 1.1-2-3.5 2-1.8L4.5 12l.3-2.3-2-1.8 2-3.5 2.5 1.1 2-.9Z M15.5 12a3.5 3.5 0 1 1-7 0a3.5 3.5 0 1 1 7 0"),
    Plus("M5 12h14M12 5v14"),
    Up("M12 20V4M5 11l7-7 7 7"),
    Back("M15 5l-7 7 7 7"),
    Next("M9 5l7 7-7 7"),
    Mic("M9 5a3 3 0 0 1 6 0v7a3 3 0 0 1-6 0Z M5 10v2a7 7 0 0 0 14 0v-2M12 19v3"),
    Tasks("M9 6h12M9 12h12M9 18h12M2 5l2 2 2-3M2 11l2 2 2-3M2 18h3"),
    Memory("M5 21V4a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2v17l-7-5Z"),
    Skill("M10 3Q11 12 19 12Q11 13 10 22Q9 13 1 12Q9 11 10 3ZM19 2v6M16 5h6"),
    Doctor("M2 12h5l3-8 4 16 3-8h5"),
    Tool("M3 6h6M13 6h8M3 18h11M18 18h3M11 3v6M16 15v6"),
    Screen("M3 4h18v13H3ZM12 17v4M8 21h8"),
    Lock("M5 10h14v11H5ZM8 10V7a4 4 0 0 1 8 0v3M12 14v3"),
    Check("M4 12l5 5L20 6"),
    Clock("M21 12a9 9 0 1 1-18 0a9 9 0 1 1 18 0M12 7v5l3 2"),
}

@Composable
fun Glyph(symbol: Symbol, label: String? = null, tint: Color = LocalContentColor.current, size: Int = 19) {
    val path = remember(symbol) { PathParser().parsePathString(symbol.d).toPath() }
    Canvas(Modifier.size(size.dp).semantics { if (label != null) contentDescription = label }) {
        scale(this.size.width / 24f, pivot = Offset.Zero) {
            drawPath(path, tint, style = Stroke(1.75f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun Atmosphere(content: @Composable BoxScope.() -> Unit) {
    val palette = MaterialTheme.colorScheme
    val view = LocalView.current
    SideEffect {
        (view.context as? Activity)?.window?.let {
            WindowCompat.getInsetsController(it, view).apply {
                isAppearanceLightStatusBars = !palette.night
                isAppearanceLightNavigationBars = !palette.night
            }
        }
    }
    Box(Modifier.fillMaxSize().background(palette.background).drawBehind {
        drawRect(Brush.radialGradient(listOf(Color(0xFF6C8DE6).copy(alpha = if (palette.night) .22f else .19f),
            Color.Transparent), Offset(size.width * .09f, -size.height * .05f), size.width * 1.1f))
        drawRect(Brush.radialGradient(listOf(Color(0xFF5BCBC5).copy(alpha = .11f), Color.Transparent),
            Offset(size.width*.9f, size.height * .99f), size.width * 1.2f))
    }, content = content)
}

@Composable
fun Glass(modifier: Modifier = Modifier, radius: Int = 22, content: @Composable BoxScope.() -> Unit) {
    val dark = MaterialTheme.colorScheme.night
    val shape = RoundedCornerShape(radius.dp)
    val frost = if (dark) listOf(Color(0x15FFFFFF), Color(0x09FFFFFF)) else listOf(Color(0xDDFFFFFF), Color(0x85FFFFFF))
    val rim = if (dark) listOf(Color(0x40FFFFFF), Color(0x18FFFFFF)) else listOf(Color.White, Color(0x204B6184))
    Box(modifier.clip(shape).background(Brush.linearGradient(frost)).border(1.dp, Brush.verticalGradient(rim), shape), content = content)
}

@Composable
fun RoundAction(icon: Symbol, label: String, click: () -> Unit) {
    IconButton(onClick = click) {
        Glass(Modifier.size(36.dp), 24) {
            Box(Modifier.align(Alignment.Center)) { Glyph(icon, label) }
        }
    }
}

@Composable
fun StatusDot(color: Color) {
    Box(Modifier.size(8.dp).background(color, CircleShape))
}
