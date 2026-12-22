package com.github.kirer.agent.runtime

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo as Node
import com.github.kirer.agent.accessibility.AgentAccessibilityService
import com.github.kirer.agent.execution.ShizukuBridge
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

    suspend fun search(context: Context, app: String, query: String): String? = lease.withLock {
        val pkg = apps.getValue(app)
        if (Build.VERSION.SDK_INT < 30 || !AgentAccessibilityService.connected ||
            !ShizukuBridge.hasPermission()) return null
        val screen = VirtualDisplaySession(context, captureFrames = false)
        try {
            val id = screen.start().getOrNull() ?: return null
            if (screen.launchPackage(pkg).isFailure) return null
            var opened = false
            var submitted = false
            var before = emptySet<String>()
            val rows = linkedSetOf<String>()
            var scrolls = 0
            var lastAction = 0L
            withTimeoutOrNull(18000) {
                while (true) {
                    delay(450)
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
                    if (labels.any { it in setOf("登录", "请输入验证码", "立即支付", "输入密码", "确认支付") }) return@withTimeoutOrNull null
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
                }
                @Suppress("UNREACHABLE_CODE")
                null
            }
        } finally {
            screen.stop()
        }
    }
}
