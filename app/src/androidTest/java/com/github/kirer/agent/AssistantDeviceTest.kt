package com.github.kirer.agent

import android.app.Instrumentation
import android.os.Bundle
import android.system.Os
import android.system.OsConstants
import com.github.kirer.agent.data.settings.AppSettings
import com.github.kirer.agent.data.settings.McpServerConfig
import com.github.kirer.agent.data.settings.ModelProviderConfig

/** Test-only bootstrap for a fresh installation. No secrets in intent arguments or output. */
class AssistantDeviceTest : Instrumentation() {
    private var mode: String? = null
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        mode = arguments?.getString("fixture")
        start()
    }

    override fun onStart() {
        waitForIdleSync()
        val settings = AppSettings(targetContext)
        val base = "http://127.0.0.1:17346"
        val original = settings.modelConfig()
        val local = ModelProviderConfig("$base/v1", "fixture", "fixture", false, true)
        val test = listOf(McpServerConfig("local", "Test", "$base/mcp", true, true))
        val status = when {
            mode == "local" && original.apiKey.isEmpty() && settings.mcpServers().isEmpty() -> {
                settings.saveModelConfig(local)
                settings.saveMcpServers(test)
                settings.autoRecall = true
                "ready"
            }
            mode == "restore" && original == local && settings.mcpServers() == test -> {
                val pipe = targetContext.filesDir.resolve("fixture-input")
                check(OsConstants.S_ISFIFO(Os.lstat(pipe.path).st_mode))
                val key = pipe.readText().trim()
                check(key.isNotEmpty())
                settings.saveModelConfig(ModelProviderConfig(AppSettings.DEFAULT_BASE_URL, key, AppSettings.DEFAULT_MODEL, false, true))
                settings.saveMcpServers(emptyList())
                settings.autoRecall = false
                check(settings.modelConfig().apiKey == key)
                "restored"
            }
            else -> "unchanged"
        }
        targetContext.getSharedPreferences("agent_settings", 0).edit().commit()
        finish(-1, Bundle().apply { putString("status", status) })
    }
}
