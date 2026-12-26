package com.github.kirer.agent

import android.os.Bundle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import com.github.kirer.agent.ui.session.LocalChatFontSize
import com.github.kirer.agent.ui.session.chatFontSize
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.kirer.agent.ui.session.SingleSessionScreen
import com.github.kirer.agent.ui.theme.AgentTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val settings = (application as AgentApplication).container.settings
        setContent {
            val themeMode by settings.themeMode.collectAsStateWithLifecycle()
            AgentTheme(themeMode = themeMode) {
                val size by settings.chatTextSize.collectAsStateWithLifecycle()
                CompositionLocalProvider(LocalChatFontSize provides LocalDensity.current.chatFontSize(size)) {
                    SingleSessionScreen()
                }
            }
        }
    }
}
