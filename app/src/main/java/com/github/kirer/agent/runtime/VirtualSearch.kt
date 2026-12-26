package com.github.kirer.agent.runtime

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo as Node
import com.github.kirer.agent.accessibility.AgentAccessibilityService
import com.github.kirer.agent.execution.VirtualDisplaySession
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object VirtualSearch {
    private val lease = Mutex()
    val apps = mapOf(
        "淘宝" to "com.taobao.taobao", "京东" to "com.jingdong.app.mall",
        "哔哩哔哩" to "tv.danmaku.bili", "知乎" to "com.zhihu.android",
        "高德地图" to "com.autonavi.minimap", "百度地图" to "com.baidu.BaiduMap",
        "小红书" to "com.xingin.xhs", "百度" to "com.baidu.searchbox",
        "网易云音乐" to "com.netease.cloudmusic", "美团" to "com.sankuai.meituan",
    )

    suspend fun browser(context: Context, jobId: String, query: String, web: Boolean) = lease.withLock {
        BrowserSearch.search(context, jobId, query, web)
    }

    fun targets(extra: Set<String>): Map<String, String> = apps + (if (com.github.kirer.agent.BuildConfig.DEBUG) mapOf("测试应用" to "com.github.kirer.agent") else emptyMap()) + extra.filter {
        it.matches(Regex("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+")) &&
            !it.startsWith("com.android.") && it != "com.github.kirer.agent"
    }.associateWith { it }

    suspend fun navigate(context: Context, jobId: String, pkg: String, route: String): String? = lease.withLock {
        val actions = ScreenRoute.parse(route)
        if (Build.VERSION.SDK_INT < 30 || !AgentAccessibilityService.connected) return null
        if (pkg != context.packageName && !com.github.kirer.agent.execution.ShizukuBridge.hasPermission()) return null
        val screen = VirtualDisplaySession(context, captureFrames = false, accessibleDisplay = true, owner = jobId)
        try {
            val id = screen.start().getOrNull() ?: return null
            if (screen.launchPackage(pkg).isFailure) return null
            screen.ready()
            for (action in actions) {
                val arg = action.substringAfter(':', "")
                var done = false
                for (attempt in 0..9) {
                    delay(if (attempt == 0) 600 else 300)
                    screen.control.begin()
                    try {
                        val root = AgentAccessibilityService.displayRoot(id, pkg) ?: continue
                        val nodes = mutableListOf<Node>()
                        fun visit(n: Node, depth: Int) {
                            if (n.isPassword) error("protected screen")
                            if (depth > 18 || nodes.size >= 400 || !n.isVisibleToUser) return
                            nodes += n
                            for (i in 0 until n.childCount) n.getChild(i)?.let { visit(it, depth + 1) }
                        }
                        visit(root, 0)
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
            }
            null
        } finally {
            screen.stop()
        }
    }

    suspend fun search(context: Context, jobId: String, app: String, query: String): String? = lease.withLock {
        val pkg = app
        if (Build.VERSION.SDK_INT < 30 || !AgentAccessibilityService.connected) return null
        if (pkg != context.packageName && !com.github.kirer.agent.execution.ShizukuBridge.hasPermission()) return null
        val screen = VirtualDisplaySession(context, captureFrames = false, accessibleDisplay = true, owner = jobId)
        try {
            val id = screen.start().getOrNull() ?: return null
            if (screen.launchPackage(pkg).isFailure) return null
            screen.ready()
            var opened = false
            var generation = 0
            var submitted = false
            var before = emptySet<String>()
            val rows = linkedSetOf<String>()
            var scrolls = 0
            var lastAction = 0L
            withTimeoutOrNull(660000) {
                for (attempt in 0 until 40) {
                    delay(450)
                    screen.control.begin()
                    try {
                        if (generation != screen.control.generation) {
                            generation = screen.control.generation
                            rows.clear()
                            before = emptySet()
                            scrolls = 0
                            opened = false
                            submitted = false
                            lastAction = 0L
                        }
                        val root = AgentAccessibilityService.displayRoot(id, pkg) ?: continue
                        val nodes = mutableListOf<Node>()
                        fun visit(n: Node, depth: Int) {
                            if (depth > 18 || nodes.size >= 450 || n.isPassword) return
                            if (n.isVisibleToUser) nodes.add(n)
                            for (i in 0 until n.childCount) n.getChild(i)?.let { visit(it, depth + 1) }
                        }
                        visit(root, 0)
                        val edit = nodes.firstOrNull { it.isEditable && it.isEnabled &&
                            (it.hintText?.contains("搜") == true || it.viewIdResourceName?.contains("search") == true ||
                                it.text?.toString() == query) }
                        val button = nodes.firstOrNull { it.isClickable && it.isEnabled &&
                            (it.text?.toString() == "搜索" || it.contentDescription?.toString() == "搜索") }
                        val labels = nodes.mapNotNull { it.text?.toString()?.trim() }
                        if (generation > 0 && !submitted && query in labels &&
                            labels.any { it != query && it.contains(query, true) }) submitted = true
                        if (!ScreenRoute.safe(labels)) return@withTimeoutOrNull null
                        currentCoroutineContext().ensureActive()
                        if (AgentAccessibilityService.displayRoot(id, pkg)?.windowId != root.windowId) continue
                        when {
                            submitted -> {
                                if (android.os.SystemClock.elapsedRealtime() - lastAction < 1200 || query !in labels) continue
                                val visible = labels.filter { it !in before && it != query && it.length in 3..180 }
                                if (visible.none { it.contains(query, true) } && rows.isEmpty()) continue
                                rows.addAll(visible)
                                if (scrolls++ >= 2 || rows.size >= 16 ||
                                    nodes.firstOrNull { it.isScrollable }?.performAction(Node.ACTION_SCROLL_FORWARD) != true) {
                                    return@withTimeoutOrNull rows.take(20).joinToString("\n").take(1800).ifBlank { null }
                                }
                                lastAction = android.os.SystemClock.elapsedRealtime()
                            }
                            edit != null && edit.text?.toString() != query -> {
                                edit.performAction(Node.ACTION_SET_TEXT, Bundle().apply {
                                    putCharSequence(Node.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, query)
                                })
                            }
                            edit != null && button != null -> {
                                before = labels.toSet()
                                submitted = button.performAction(Node.ACTION_CLICK)
                                lastAction = android.os.SystemClock.elapsedRealtime()
                            }
                            !opened && button != null -> opened = button.performAction(Node.ACTION_CLICK)
                        }
                    } finally { screen.control.end() }
                }
                @Suppress("UNREACHABLE_CODE")
                null
            }
        } finally {
            screen.stop()
        }
    }
}
