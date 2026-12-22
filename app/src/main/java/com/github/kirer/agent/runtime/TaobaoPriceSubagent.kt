package com.github.kirer.agent.runtime

import android.content.Context
import android.util.Base64
import com.github.kirer.agent.AgentApplication
import com.github.kirer.agent.execution.ShizukuBridge
import com.github.kirer.agent.execution.VirtualDisplayProbe
import com.github.kirer.agent.model.ModelRequest
import com.github.kirer.agent.model.ModelTier
import com.github.kirer.agent.model.OpenAiCompatibleModelGateway
import com.github.kirer.agent.model.PiiRedactionPolicy
import com.github.kirer.agent.model.TokenBudget
import kotlinx.coroutines.delay
import java.io.File

object TaobaoPriceSubagent {
    suspend fun run(context: Context): String {
        val app = context.applicationContext as AgentApplication
        val settings = app.container.settings
        val started = VirtualDisplayProbe.run(context)
        if (started.none { it.contains("launchTaobao=true") }) {
            return "子任务失败：${started.joinToString(" | ")}"
        }
        val displayId = VirtualDisplayProbe.activeDisplayId() ?: return "子任务失败：无虚拟屏"
        delay(800)
        // Taobao home: search bar bounds measured from uiautomator dump [184,206][756,299].
        ShizukuBridge.runShellCommand(listOf("input", "tap", "470", "252"))
        delay(1500)
        // SearchActivity: edit text [119,106][823,189]. ADBKeyboard accepts UTF-8 via broadcast.
        ShizukuBridge.runShellCommand(listOf("input", "tap", "470", "147"))
        delay(500)
        ShizukuBridge.runShellCommand(
            listOf("am", "broadcast", "-a", "ADB_CLEAR_TEXT", "-p", "com.android.adbkeyboard"),
        )
        val keywordB64 = Base64.encodeToString("洗碗机".toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        ShizukuBridge.runShellCommand(
            listOf(
                "am", "broadcast", "-a", "ADB_INPUT_B64", "--es", "msg", keywordB64,
                "-p", "com.android.adbkeyboard",
            ),
        )
        delay(500)
        ShizukuBridge.runShellCommand(listOf("input", "tap", "975", "147"))
        delay(3000)
        VirtualDisplayProbe.captureCurrent(context)
        val file = File(context.filesDir, "vdisplay/vprobe-current.png")
        val dataUrl = "data:image/png;base64," +
            Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
        val answer = OpenAiCompatibleModelGateway({ settings.modelConfig() }).complete(
            ModelRequest(
                jobId = "taobao-price-subagent",
                tier = ModelTier.VISION,
                systemPrompt = "你是淘宝搜索子代理。只读虚拟屏截图，回答用户问题；列出可见商品名和价格，不要编造看不到的数据。",
                trustedUserContext = "这是虚拟屏上的淘宝页面。请回答：洗碗机搜索结果里有哪些商品和价格？",
                untrustedObservations = emptyList(),
                toolSchemas = emptyList(),
                responseSchema = null,
                budget = TokenBudget(4000, 800, 4),
                piiPolicy = PiiRedactionPolicy(true),
                imageDataUrls = listOf(dataUrl),
            ),
        )
        return "displayId=$displayId 淘宝搜索返回：${answer.content}"
    }
}
