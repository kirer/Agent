package com.github.kirer.agent.accessibility

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.os.SystemClock
import com.github.kirer.agent.execution.ScreenSnapshot
import com.github.kirer.agent.execution.EchoWindowTracker
import com.github.kirer.agent.execution.EchoDecision
import com.github.kirer.agent.execution.ObservedAccessibilityEvent

class AgentAccessibilityService : AccessibilityService() {
    companion object {
        @Volatile
        private var instance: AgentAccessibilityService? = null

        @Volatile
        var connected: Boolean = false
            private set

        @Volatile
        var onUserIntervention: (() -> Unit)? = null

        fun snapshotActiveWindow(expectedText: String? = null): ScreenSnapshot {
            val service = instance
                ?: return ScreenSnapshot(
                    serviceConnected = connected,
                    rootAvailable = false,
                    error = "Accessibility service is not connected",
                )
            return service.snapshot(expectedText)
        }

        fun displayRoot(id: Int, pkg: String): AccessibilityNodeInfo? {
            if (android.os.Build.VERSION.SDK_INT < 30 || id <= 0) return null
            val windows = instance?.windowsOnAllDisplays?.get(id) ?: return null
            val window = windows.singleOrNull { it.isFocused } ?: windows.singleOrNull()
            return window?.root?.takeIf { it.packageName?.toString() == pkg }
        }

        fun clickByText(text: String, expectedPackage: String? = null): Boolean =
            instance?.clickText(text, expectedPackage) == true
    }

    private val echoTracker = EchoWindowTracker()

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

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val decision = echoTracker.onEvent(
            ObservedAccessibilityEvent(event.eventType, event.windowId, event.eventTime),
        )
        if (decision == EchoDecision.USER_INTERVENTION) onUserIntervention?.invoke()
    }

    override fun onInterrupt() = Unit

    private fun snapshot(expectedText: String?): ScreenSnapshot {
        return runCatching {
            val root = rootInActiveWindow
                ?: return ScreenSnapshot(
                    serviceConnected = connected,
                    rootAvailable = false,
                    error = "rootInActiveWindow returned null",
                )
            var nodeCount = 0
            var clickableCount = 0
            var found = false
            fun visit(node: AccessibilityNodeInfo?, depth: Int) {
                if (node == null || depth > 60) return
                nodeCount++
                if (node.isClickable) clickableCount++
                if (expectedText != null && !found) {
                    val text = node.text?.toString()
                    val description = node.contentDescription?.toString()
                    if (text?.contains(expectedText) == true || description?.contains(expectedText) == true) {
                        found = true
                    }
                }
                for (index in 0 until node.childCount) visit(node.getChild(index), depth + 1)
            }
            visit(root, 0)
            ScreenSnapshot(
                serviceConnected = connected,
                rootAvailable = true,
                nodeCount = nodeCount,
                clickableCount = clickableCount,
                packageName = root.packageName?.toString(),
                expectedTextFound = if (expectedText != null) found else null,
            )
        }.getOrElse { error ->
            ScreenSnapshot(
                serviceConnected = connected,
                rootAvailable = false,
                error = "${error.javaClass.simpleName}: ${error.message}",
            )
        }
    }

    private fun clickText(text: String, expectedPackage: String? = null): Boolean {
        return runCatching {
            val root = rootInActiveWindow ?: return false
            // Never click in a window that does not belong to the expected app.
            if (expectedPackage != null && root.packageName?.toString() != expectedPackage) return false
            val matches = mutableListOf<AccessibilityNodeInfo>()
            findNodes(root, text, 0, matches)
            // Ambiguous matches are not clicked; the caller must disambiguate.
            if (matches.size != 1) return false
            val target = matches.single()
            var clickable: AccessibilityNodeInfo? = target
            while (clickable != null && !clickable.isClickable) clickable = clickable.parent
            if (clickable == null) return false
            // Register the echo window only once a clickable target is actually found.
            echoTracker.register(
                "click-${SystemClock.uptimeMillis()}",
                root.windowId,
                setOf(AccessibilityEvent.TYPE_VIEW_CLICKED, AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED),
                SystemClock.uptimeMillis(),
            )
            clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }.getOrDefault(false)
    }

    private fun findNodes(node: AccessibilityNodeInfo?, text: String, depth: Int, out: MutableList<AccessibilityNodeInfo>) {
        if (node == null || depth > 60) return
        if (node.text?.toString() == text || node.contentDescription?.toString() == text) out += node
        for (index in 0 until node.childCount) findNodes(node.getChild(index), text, depth + 1, out)
    }
}
