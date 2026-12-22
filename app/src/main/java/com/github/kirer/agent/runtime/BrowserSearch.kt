package com.github.kirer.agent.runtime

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import com.github.kirer.agent.accessibility.AgentAccessibilityService
import com.github.kirer.agent.execution.VirtualDisplaySession
import com.github.kirer.agent.orchestrator.Outcome
import com.github.kirer.agent.model.PiiRedactor
import kotlinx.coroutines.delay
import java.net.URLEncoder

object BrowserSearch {
    const val name = "小米浏览器·百度"
    const val pkg = "com.android.browser"

    private val direct = Regex("""^(?:请?(?:用|使用)(?:小米)?浏览器(?:打开)?百度搜索(?:一下)?|use (?:xiaomi )?browser to search baidu for )\s*([\p{L}\p{N} ]{1,60})[。.!！]?$""", RegexOption.IGNORE_CASE)

    fun directQuery(goal: String): String? = direct.matchEntire(goal.trim())?.groupValues?.get(1)?.trim()
        ?.takeIf { it.isNotBlank() && !Regex("并|然后|再帮|总结|分析| and | then ", RegexOption.IGNORE_CASE).containsMatchIn(it) }

    fun url(query: String): String {
        require(query.isNotBlank() && query.length <= 96 && query.none { it.isISOControl() })
        return "https://m.baidu.com/s?word=" + URLEncoder.encode(query, "UTF-8")
    }

    fun available(context: Context) = Intent(Intent.ACTION_VIEW, Uri.parse("https://m.baidu.com"))
        .setPackage(pkg).resolveActivity(context.packageManager) != null

    fun results(labels: List<String>, query: String): String? {
        val rows = labels.distinct().filter { it.length in 5..180 && it != query &&
            !it.contains("百度一下") && !it.contains("百度搜索") && !it.startsWith("http") }
        if (rows.size < 2 || rows.none { it.contains(query, true) && it.length > query.length + 2 }) return null
        return rows.take(20).joinToString("\n").take(1800)
    }

    suspend fun search(context: Context, jobId: String, query: String): Outcome {
        if (Build.VERSION.SDK_INT < 30 || !available(context)) return Outcome("小米浏览器不可用。", false)
        val screen = VirtualDisplaySession(context, captureFrames = false, accessibleDisplay = true, owner = jobId)
        try {
            val id = screen.start().getOrNull() ?: return Outcome("虚拟屏创建失败。", false)
            if (screen.launchBaidu(query).isFailure) return Outcome("Shizuku 未能在虚拟屏启动小米浏览器。", false)
            var error = "虚拟屏未找到小米浏览器窗口。"
            repeat(28) {
                delay(550)
                val root = AgentAccessibilityService.displayRoot(id, pkg) ?: return@repeat
                error = "浏览器已启动，未读到匹配的百度搜索结果。"
                val rows = mutableListOf<String>()
                var remaining = 600
                fun visit(node: AccessibilityNodeInfo, level: Int, web: Boolean) {
                    if (level > 32 || remaining-- <= 0 || node.isPassword || node.isEditable) return
                    val page = web || node.className?.toString()?.endsWith("WebView") == true
                    if (node.isVisibleToUser) {
                        val text = (node.text ?: node.contentDescription)?.toString()?.trim().orEmpty()
                        if (page && text.isNotBlank()) rows.add(text)
                        if (!page && text.contains("隐私政策")) error = "请先手动完成小米浏览器首次设置。"
                    }
                    for (i in 0 until node.childCount) {
                        if (remaining <= 0) break
                        node.getChild(i)?.let { visit(it, level + 1, page) }
                    }
                }
                visit(root, 0, false)
                if (rows.any { it.contains("安全验证") || it.contains("验证码") })
                    return Outcome("百度要求安全验证，请手动处理。", false)
                results(rows, query)?.let { return Outcome("$name · 页面摘录\n" + PiiRedactor.redact(it).text, true) }
            }
            return Outcome(error, false)
        } finally {
            screen.stop()
        }
    }
}
