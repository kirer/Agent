package com.github.kirer.agent.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.github.kirer.agent.data.settings.ThemeMode

private val LightColors = lightColorScheme(
    primary = Color(0xFF31558C),
    onPrimary = Color.White,
    secondary = Color(0xFF536680),
    background = Color(0xFFEFF3FA),
    surface = Color(0xFFEFF3FA),
    surfaceVariant = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD6E6FF),
    onSurface = Color(0xFF1D304E),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB6D0FF),
    onPrimary = Color(0xFF142A48),
    secondary = Color(0xFFA7B9D2),
    background = Color(0xFF090B10),
    surface = Color(0xFF090B10),
    surfaceVariant = Color(0xFF1B2230),
    primaryContainer = Color(0xFF223755),
    onSurface = Color(0xFFF2F6FF),
)

@Composable
fun AgentTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
