package com.github.kirer.agent.runtime

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import com.github.kirer.agent.accessibility.AgentAccessibilityService
import com.github.kirer.agent.execution.VirtualDisplaySession
import com.github.kirer.agent.execution.SecureWindow
import com.github.kirer.agent.execution.ReobserveAfterTakeover
import com.github.kirer.agent.execution.StepInvalid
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

    fun browser(context: Context): String? =
        Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).resolveActivity(context.packageManager)
            ?.packageName?.takeIf { it != "android" && it != context.packageName }

    fun available(context: Context) = Intent(Intent.ACTION_VIEW, Uri.parse("https://m.baidu.com"))
        .setPackage(pkg).resolveActivity(context.packageManager) != null

    fun results(labels: List<String>, query: String): String? {
        val rows = labels.distinct().filter { it.length in 5..180 && it != query &&
            !it.contains("百度一下") && !it.contains("百度搜索") && !it.startsWith("http") }
        if (rows.size < 2 || rows.none { it.contains(query, true) && it.length > query.length + 2 }) return null
        return rows.take(20).joinToString("\n").take(1800)
    }

    suspend fun staticArticle(target: String): Outcome? {
        val article = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { PublicArticle.load(target) }
            ?: return null
        return Outcome("$target · HTML 正文\n" + PiiRedactor.redact(article).text, true)
    }

    suspend fun search(context: Context, jobId: String, query: String, web: Boolean): Outcome {
        val target = if (web) query else url(query)
        val browser = if (web) browser(context) else pkg
        if (Build.VERSION.SDK_INT < 30 || browser == null || (web && !WebPage.accepts(target)))
            return Outcome("未找到可用的默认浏览器或网址不可用。", false)
        val screen = VirtualDisplaySession.forTask(context, jobId)
        try {
            val id = screen.start().getOrNull() ?: return Outcome("虚拟屏创建失败。", false)
            if (screen.launchWeb(target, browser).isFailure) return Outcome("无法确认浏览器仅在虚拟屏运行。请检查 Shizuku 和主屏已有的浏览器窗口。", false)
            recordTaskActivity()
            screen.ready()
            var error = "未找到目标浏览器窗口。"
            var generation = 0
            var allowStatic = web
            var pages = 0
            var stable = 0
            val collected = linkedSetOf<String>()
            var attempt = -1
            while (++attempt < (if (web) 25 else 36)) {
                delay(550)
                screen.control.begin()
                try {
                    if (screen.control.generation != generation) {
                        generation = screen.control.generation
                        attempt = 0
                        collected.clear()
                        pages = 0
                        stable = 0
                    }
                    if (!screen.permitRead()) return Outcome("浏览器授权已撤销。", false)
                    if (screen.control.awaitTakeover(emptyList(), SecureWindow.onDisplay(id))) continue
                    val root = AgentAccessibilityService.displayRoot(id, browser) ?: continue
                    error = "浏览器已启动，未读到足够的正文。"
                    val labels = mutableListOf<String>()
                    val visible = mutableListOf<String>()
                    var scroll: AccessibilityNodeInfo? = null
                    var remaining = 900
                    var sensitive = false
                    fun visit(node: AccessibilityNodeInfo, level: Int, inside: Boolean) {
                        if (level > 42 || remaining-- <= 0) return
                        if (node.isPassword && node.isVisibleToUser) sensitive = true
                        if (node.isPassword || node.isEditable) return
                        val page = inside || node.className?.toString()?.endsWith("WebView") == true
                        if (node.isVisibleToUser) {
                            node.text?.let { visible.add(it.toString()) }
                            node.contentDescription?.let { visible.add(it.toString()) }
                            val text = (node.text ?: node.contentDescription)?.toString()?.trim().orEmpty()
                            if (text.contains("安全验证") || text.contains("隐私政策") ||
                                text.contains("Access Denied", true)) allowStatic = false
                            if (page && text.isNotBlank()) labels.add(text)
                            if (page && node.isScrollable && scroll == null) scroll = node
                            if (!page && text.contains("隐私政策")) error = "请先手动完成浏览器首次设置。"
                        }
                        for (i in 0 until node.childCount) {
                            if (remaining <= 0) break
                            node.getChild(i)?.let { visit(it, level + 1, page) }
                        }
                    }
                    visit(root, 0, false)
                    if (screen.control.awaitTakeover(visible)) continue
                    if (sensitive || labels.any { it.contains("安全验证") })
                        return Outcome("网页含敏感表单或安全验证，已停止提取。", false)
                    val current = WebPage.clean(labels)
                    if (current.isEmpty()) continue
                    if (collected.addAll(current)) stable = 0 else stable++
                    if ((stable < 2 && attempt < 19) || attempt < 7) continue
                    val rows = collected.toList()
                    val body = if (web || generation > 0) WebPage.article(rows) else results(rows, query)
                    if (body == null) continue
                    if (pages < 3 && body.length < 2400 && scroll?.let { screen.perform(root, it, AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) } == true) {
                        recordTaskActivity()
                        pages++
                        stable = 0
                        continue
                    }
                    val source = if (generation > 0) "接管后当前网页" else if (web) target else name
                    return Outcome("$source · 页面摘录\n" + PiiRedactor.redact(body).text, true)
                } catch (_: ReobserveAfterTakeover) {
                    attempt = -1
                    continue
                } finally { screen.control.end() }
            }
            screen.control.begin()
            try {
                if (allowStatic && screen.control.generation == 0) {
                    screen.stop()
                    staticArticle(target)?.let { return it }
                }
                return Outcome(error, false)
            } finally { screen.control.end() }
        } catch (_: StepInvalid) {
            return Outcome("操作未获批准或目标已变化，已停止。", false)
        } finally { screen.stop() }
    }
}
