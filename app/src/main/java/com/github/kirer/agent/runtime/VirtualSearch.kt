package com.github.kirer.agent.runtime

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo as Node
import com.github.kirer.agent.accessibility.AgentAccessibilityService
import com.github.kirer.agent.execution.VirtualDisplaySession
import com.github.kirer.agent.execution.SecureWindow
import kotlinx.coroutines.*
import com.github.kirer.agent.orchestrator.Outcome
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object VirtualSearch {
    private val lease = Mutex()
    suspend fun browser(context: Context, jobId: String, query: String, web: Boolean) = lease.withLock {
        BrowserSearch.search(context, jobId, query, web)
    }

    suspend fun navigate(context: Context, jobId: String, pkg: String, route: String): String? = lease.withLock {
        val actions = ScreenRoute.parse(route)
        if (Build.VERSION.SDK_INT < 30 || !AgentAccessibilityService.connected) return null
        if (pkg != context.packageName && !com.github.kirer.agent.execution.ShizukuBridge.hasPermission()) return null
        val screen = VirtualDisplaySession(context, captureFrames = false, accessibleDisplay = true, owner = jobId)
        try {
            val id = screen.start().getOrNull() ?: return null
            if (screen.launchPackage(pkg).isFailure) return null
            recordTaskActivity()
            screen.ready()
            for (action in actions) {
                val arg = action.substringAfter(':', "")
                var done = false
                for (attempt in 0..9) {
                    delay(if (attempt == 0) 600 else 300)
                    screen.control.begin()
                    try {
                        if (!screen.permitted()) error("App permission revoked")
                        if (screen.control.awaitTakeover(emptyList(), SecureWindow.onDisplay(id))) continue
                        val root = AgentAccessibilityService.displayRoot(id, pkg) ?: continue
                        val nodes = mutableListOf<Node>()
                        var password = false
                        fun visit(n: Node, depth: Int) {
                            if (n.isPassword) { password = true; return }
                            if (depth > 18 || nodes.size >= 400 || !n.isVisibleToUser) return
                            nodes += n
                            for (i in 0 until n.childCount) n.getChild(i)?.let { visit(it, depth + 1) }
                        }
                        visit(root, 0)
                        val visible = nodes.flatMap { listOfNotNull(it.text?.toString(), it.contentDescription?.toString()) }
                        if (screen.control.awaitTakeover(visible)) continue
                        if (password) error("protected screen")
                        fun label(n: Node) = (n.text ?: n.contentDescription)?.toString()?.trim().orEmpty()
                        val labels = nodes.map(::label).filter { it.isNotBlank() }.distinct()
                        if (!ScreenRoute.safe(labels)) return null
                        if (labels.isEmpty()) continue
                        currentCoroutineContext().ensureActive()
                        if (AgentAccessibilityService.displayRoot(id, pkg)?.windowId != root.windowId) continue
                        when {
                            action == "READ" -> return labels.take(40).joinToString("\n").take(2400)
                            action.startsWith("WAIT:") -> done = labels.any { it.contains(arg, true) }
                            action.startsWith("FIND:") -> {
                                val edit = nodes.singleOrNull { it.isEnabled && it.isEditable &&
                                    (it.hintText?.contains("搜") == true || it.hintText?.contains("search", true) == true ||
                                    it.viewIdResourceName?.contains("search", true) == true) } ?: continue
                                if (!edit.refresh() || edit.isPassword) return null
                                if (!edit.performAction(Node.ACTION_SET_TEXT, Bundle().apply {
                                    putCharSequence(Node.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, arg)
                                })) return null
                                delay(250)
                                if (!edit.refresh() || edit.text?.toString() != arg) return null
                                done = true
                            }
                            action.startsWith("TAP:") -> {
                                val match = nodes.singleOrNull { it.isEnabled && it.isClickable &&
                                    label(it).equals(arg, true) && it.packageName?.toString() == pkg } ?: continue
                                if (!match.refresh() || !label(match).equals(arg, true) || !match.performAction(Node.ACTION_CLICK)) return null
                                done = true
                            }
                            else -> {
                                val view = nodes.firstOrNull { it.isScrollable } ?: continue
                                if (!view.performAction(if (action == "DOWN") Node.ACTION_SCROLL_FORWARD else Node.ACTION_SCROLL_BACKWARD)) return null
                                done = true
                            }
                        }
                    } finally { screen.control.end() }
                    if (done) break
                }
                if (!done) return null
                recordTaskActivity()
            }
            null
        } finally {
            screen.stop()
        }
    }

    suspend fun search(context: Context, jobId: String, pkg: String, query: String, prices: Boolean): Outcome = lease.withLock {
        if (Build.VERSION.SDK_INT < 30 || !AgentAccessibilityService.connected) return Outcome("请开启无障碍服务。", false)
        val screen = VirtualDisplaySession(context, captureFrames = false, accessibleDisplay = true, owner = jobId)
        try {
            val id = screen.start().getOrNull() ?: return Outcome("无法创建虚拟屏。", false)
            if (screen.launchPackage(pkg).isFailure)
                return Outcome("未能在独立虚拟屏启动应用。请检查主屏是否已有该应用窗口。", false)
            recordTaskActivity()
            screen.ready()
            var opened = false
            var generation = 0
            var submitted = false
            var lastAction = 0L
            var reason = "应用已启动，未找到可读取的虚拟屏窗口。"
            var attempts = 0
            var fills = 0
            var pause = ""
            var blockedFrames = 0
            while (++attempts <= 48) {
                if (pause.isNotEmpty()) {
                    screen.control.take()
                    if (screen.control.manual.value) screen.control.help.value = pause
                    pause = ""
                }
                delay(450)
                screen.control.begin()
                try {
                    if (generation != screen.control.generation) {
                        generation = screen.control.generation
                        attempts = 1
                        fills = 0
                        blockedFrames = 0
                        opened = false
                        submitted = false
                    }
                    if (!screen.permitted()) return Outcome("应用授权已撤销。", false)
                    if (screen.control.awaitTakeover(emptyList(), SecureWindow.onDisplay(id))) continue
                    val root = AgentAccessibilityService.displayRoot(id, pkg) ?: continue
                    val nodes = mutableListOf<Node>()
                    var budget = 850
                    fun visit(n: Node, depth: Int) {
                        if (depth > 32 || budget-- <= 0) return
                        if (n.isVisibleToUser && n.packageName?.toString() == pkg) nodes += n
                        for (i in 0 until n.childCount) {
                            if (budget <= 0) break
                            n.getChild(i)?.let { visit(it, depth + 1) }
                        }
                    }
                    visit(root, 0)
                    fun labels(n: Node) = listOfNotNull(n.text, n.contentDescription).map { it.toString().trim() }.filter { it.isNotBlank() }
                    val texts = nodes.filterNot { it.isPassword }.flatMap(::labels).distinct()
                    if (screen.control.awaitTakeover(texts)) continue
                    val edits = nodes.filter { it.isEditable && it.isEnabled && !it.isPassword }
                    val edit = edits.firstOrNull { it.hintText?.contains("搜") == true || it.viewIdResourceName?.contains("search",true) == true ||
                        it.text?.toString() == query } ?: edits.singleOrNull()?.takeIf { opened || "搜索" in texts }
                    val search = nodes.filter { n -> labels(n).any { it in setOf("搜索","搜索框","搜一搜","Search") } }
                    val blocked = nodes.any { it.isPassword } || !ScreenRoute.safe(texts)
                    if (com.github.kirer.agent.BuildConfig.DEBUG && attempts % 3 == 1)
                        android.util.Log.d("SearchStage","nodes=${nodes.size} texts=${texts.size} edits=${edits.size} search=${search.size} blocked=$blocked opened=$opened submitted=$submitted hits=${texts.count{it.contains(query)}} money=${texts.count{SearchRows.money.containsMatchIn(it)}}")
                    if (blocked) {
                        if (++blockedFrames >= 5) {
                            pause = when {
                                texts.any { "安全验证" in it } -> "应用需要本人验证"
                                texts.any { "授权" in it } -> "应用提示授权"
                                else -> "应用显示敏感提示"
                            }
                        }
                        continue
                    }
                    blockedFrames = 0
                    if (attempts == 20 && !submitted && generation == 0) {
                        pause = "未识别搜索控件，请手动搜索"
                        continue
                    }
                    currentCoroutineContext().ensureActive()
                    if (AgentAccessibilityService.displayRoot(id, pkg)?.windowId != root.windowId) continue
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (now - lastAction < 900) continue
                    fun click(node: Node): Boolean {
                        var item = node
                        repeat(4) {
                            if (!item.isEnabled || item.packageName?.toString() != pkg) return false
                            if (item.isClickable) return item.refresh() && item.performAction(Node.ACTION_CLICK)
                            item = item.parent ?: return false
                        }
                        return false
                    }
                    when {
                        submitted || generation > 0 && query in texts && texts.any { it != query && it.contains(query) } -> {
                            reason = if (prices) "已提交搜索，但没有读到能与商品对应的价格。" else "已提交搜索，未读到匹配结果。"
                            val cards = if (!prices) emptyList() else nodes.filter { node ->
                                !node.isEditable && labels(node).any { it.contains(query, true) && it.length > query.length }
                            }.take(12).mapNotNull { title ->
                                var group = title
                                for (depth in 0..4) {
                                    val parts = mutableListOf<String>()
                                    var remaining = 48
                                    fun collect(node: Node, level: Int) {
                                        if (--remaining < 0 || level > 8 || !node.isVisibleToUser || node.isPassword || node.isEditable) return
                                        parts.addAll(labels(node))
                                        for (i in 0 until node.childCount) {
                                            if (remaining < 0) break
                                            node.getChild(i)?.let { collect(it, level + 1) }
                                        }
                                    }
                                    collect(group, 0)
                                    if (remaining < 0) break
                                    SearchRows.card(parts, query)?.let { return@mapNotNull it }
                                    group = group.parent ?: break
                                }
                                null
                            }
                            val results = SearchRows.extract(texts + cards, query, prices)
                            if (results.isNotEmpty() && now - lastAction >= 1800) return Outcome(results.joinToString("\n"), true)
                        }
                        edit != null && edit.text?.toString() != query -> {
                            reason = "找到输入框，未能填入搜索词。"
                            if (fills++ < 3 && edit.refresh() && !edit.isPassword) {
                                if (edit.performAction(Node.ACTION_SET_TEXT, Bundle().apply {
                                    putCharSequence(Node.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, query)
                                })) recordTaskActivity()
                                lastAction = now
                            }
                        }
                        edit != null -> {
                            reason = "已填入搜索词，未找到可点击的搜索按钮。"
                            val submit = search.lastOrNull { "搜索" in labels(it) || "Search" in labels(it) }
                            if (submit != null && click(submit)) {
                                recordTaskActivity()
                                submitted = true
                                lastAction = now
                            }
                        }
                        !opened -> {
                            reason = "未找到可点击的搜索入口。"
                            val entry = search.firstOrNull() ?: nodes.firstOrNull { n ->
                                n.viewIdResourceName?.substringAfterLast('/') in setOf("search_bar","search_box","search_input")
                            }
                            if (entry != null && click(entry)) {
                                recordTaskActivity()
                                opened = true
                                lastAction = now
                            }
                        }
                        else -> reason = "已点击搜索入口，未读到搜索输入框。"
                    }
                } finally { screen.control.end() }
            }
            Outcome(reason, false)
        } finally { screen.stop() }
    }
}
