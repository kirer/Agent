package com.github.kirer.agent.execution

import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo as Node
import com.github.kirer.agent.policy.ApprovalCanonicalizer.sha256
import com.github.kirer.agent.runtime.ScreenOff
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal class ReobserveAfterTakeover : Exception()
internal class StepInvalid : IllegalStateException("操作未获批准或目标已变化")

internal data class DisplayStep(val action: Int, val control: String, val fingerprint: String, val input: String?) {
    val label: String get() = when (action) {
        Node.ACTION_CLICK -> "点击 $control"
        Node.ACTION_SCROLL_FORWARD -> "向前滚动 $control"
        Node.ACTION_SCROLL_BACKWARD -> "向后滚动 $control"
        Node.ACTION_SET_TEXT -> "输入 $control（${input!!.length} 字符，摘要 ${sha256(input).take(12)}）"
        else -> error("Unsupported action")
    }
    val detail get() = "$action\n$fingerprint\n${input?.let(::sha256)}"

    suspend fun dispatch(
        authorize: suspend (DisplayStep) -> Boolean,
        current: () -> DisplayStep?,
        authorizedNow: () -> Boolean,
        interactive: () -> Boolean,
        awaitTakeover: suspend () -> Boolean = { false },
        perform: (Int, String?) -> Boolean,
    ): Boolean {
        currentCoroutineContext().ensureActive()
        if (!authorize(this)) throw StepInvalid()
        if (awaitTakeover()) throw ReobserveAfterTakeover()
        if (current() != this || !authorizedNow()) throw StepInvalid()
        if (!interactive()) throw ScreenOff()
        currentCoroutineContext().ensureActive()
        return perform(action, input)
    }
}

@Suppress("DEPRECATION") // isChecked remains available on pre-36 devices.
internal fun Node.snapshotStep(action: Int, input: String?, anchor: Node, field: Node?): DisplayStep {
    val bounds = Rect().also { getBoundsInScreen(it) }.flattenToString()
    val control = "${viewIdResourceName ?: className} [$bounds] 窗口 $windowId"
    val identity = buildString {
        for (node in listOfNotNull(this@snapshotStep, anchor, field).distinct()) {
            val rect = Rect().also { node.getBoundsInScreen(it) }
            val hint = if (Build.VERSION.SDK_INT >= 26) node.hintText else null
            for (value in listOf(node.windowId, node.hashCode(), node.packageName, node.className,
                node.viewIdResourceName, rect, node.text, node.contentDescription, hint, node.isChecked,
                node.isSelected, node.isClickable, node.isEditable, node.isScrollable)) {
                append(value?.toString()?.length ?: -1).append(':').append(value)
            }
        }
    }
    return DisplayStep(action, control, sha256(identity), input)
}

internal fun Node.executeStep(action: Int, input: String?): Boolean =
    if (action == Node.ACTION_SET_TEXT) performAction(action, Bundle().apply {
        putCharSequence(Node.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, requireNotNull(input))
    }) else performAction(action)
