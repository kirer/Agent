package com.github.kirer.agent.probe

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class ProbeAccessibilityService : AccessibilityService() {
    companion object {
        @Volatile
        private var instance: ProbeAccessibilityService? = null

        @Volatile
        var connected: Boolean = false
            private set

        fun snapshotActiveWindow(expectedText: String? = null): AccessibilitySnapshot {
            val service = instance
                ?: return AccessibilitySnapshot(
                    serviceConnected = connected,
                    rootAvailable = false,
                    error = "Accessibility service is not connected",
                )
            return service.snapshot(expectedText)
        }

        fun clickNodeByText(text: String): Boolean = instance?.clickByText(text) == true
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        connected = true
    }

    override fun onDestroy() {
        connected = false
        instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    private fun snapshot(expectedText: String?): AccessibilitySnapshot {
        return runCatching {
            val root = rootInActiveWindow
                ?: return AccessibilitySnapshot(
                    serviceConnected = connected,
                    rootAvailable = false,
                    error = "rootInActiveWindow returned null",
                )
            var nodeCount = 0
            var clickableCount = 0
            var expectedTextFound = false
            fun visit(node: AccessibilityNodeInfo?, depth: Int) {
                if (node == null || depth > 60) return
                nodeCount++
                if (node.isClickable) clickableCount++
                if (expectedText != null && !expectedTextFound) {
                    val text = node.text?.toString()
                    val description = node.contentDescription?.toString()
                    if (text?.contains(expectedText) == true || description?.contains(expectedText) == true) {
                        expectedTextFound = true
                    }
                }
                for (index in 0 until node.childCount) {
                    visit(node.getChild(index), depth + 1)
                }
            }
            visit(root, 0)
            AccessibilitySnapshot(
                serviceConnected = connected,
                rootAvailable = true,
                nodeCount = nodeCount,
                clickableCount = clickableCount,
                packageName = root.packageName?.toString(),
                expectedTextFound = if (expectedText != null) expectedTextFound else null,
            )
        }.getOrElse { error ->
            AccessibilitySnapshot(
                serviceConnected = connected,
                rootAvailable = false,
                error = "${error.javaClass.simpleName}: ${error.message}",
            )
        }
    }

    private fun clickByText(text: String): Boolean {
        return runCatching {
            val root = rootInActiveWindow ?: return false
            val target = findNodeByText(root, text, 0) ?: return false
            var clickable: AccessibilityNodeInfo? = target
            while (clickable != null && !clickable.isClickable) {
                clickable = clickable.parent
            }
            clickable?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        }.getOrDefault(false)
    }

    private fun findNodeByText(
        node: AccessibilityNodeInfo?,
        text: String,
        depth: Int,
    ): AccessibilityNodeInfo? {
        if (node == null || depth > 60) return null
        if (node.text?.toString() == text || node.contentDescription?.toString() == text) {
            return node
        }
        for (index in 0 until node.childCount) {
            val found = findNodeByText(node.getChild(index), text, depth + 1)
            if (found != null) return found
        }
        return null
    }
}
