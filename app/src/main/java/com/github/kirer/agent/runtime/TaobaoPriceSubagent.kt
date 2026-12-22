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

object TaobaoPriceSubagent {
    private val lease = Mutex()
    private const val PKG = "com.taobao.taobao"
    private val price = Regex("[¥￥]\\s*\\d+(?:\\.\\d{1,2})?")

    suspend fun search(context: Context, query: String): String? = lease.withLock {
        if (Build.VERSION.SDK_INT < 30 || !AgentAccessibilityService.connected ||
            !ShizukuBridge.hasPermission()) return null
        val screen = VirtualDisplaySession(context, captureFrames = false)
        try {
            val id = screen.start().getOrNull() ?: return null
            if (screen.launchPackage(PKG).isFailure) return null
            var opened = false
            var submitted = false
            withTimeoutOrNull(18000) {
                while (true) {
                    delay(450)
                    val root = AgentAccessibilityService.displayRoot(id, PKG) ?: continue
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
                    currentCoroutineContext().ensureActive()
                    when {
                        submitted -> {
                            val labels = nodes.mapNotNull { it.text?.toString() }
                            if (query in labels) {
                                val rows = labels.filter { price.containsMatchIn(it) }.distinct().take(8)
                                if (rows.isNotEmpty()) return@withTimeoutOrNull rows.joinToString("\n")
                            }
                        }
                        edit != null && edit.text?.toString() != query -> {
                            edit.performAction(Node.ACTION_SET_TEXT, Bundle().apply {
                                putCharSequence(Node.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, query)
                            })
                        }
                        edit != null && button != null -> submitted = button.performAction(Node.ACTION_CLICK)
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
