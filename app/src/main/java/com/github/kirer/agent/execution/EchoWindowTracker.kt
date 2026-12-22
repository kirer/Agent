package com.github.kirer.agent.execution

data class ObservedAccessibilityEvent(
    val type: Int,
    val windowId: Int?,
    val timestamp: Long,
)

enum class EchoDecision {
    ECHO,
    USER_INTERVENTION,
    IGNORED,
}

class EchoWindowTracker(private val echoWindowMillis: Long = 1_500L) {
    private data class Window(
        val actionId: String,
        val targetWindowId: Int,
        val expectedEventTypes: Set<Int>,
        val startTs: Long,
        val endTs: Long,
    )

    private val windows = mutableListOf<Window>()
    private val interruptedActionIds = mutableSetOf<String>()

    fun register(
        actionId: String,
        targetWindowId: Int,
        expectedEventTypes: Set<Int>,
        now: Long,
    ) {
        windows.removeAll { it.endTs < now }
        windows += Window(actionId, targetWindowId, expectedEventTypes, now, now + echoWindowMillis)
    }

    fun onEvent(event: ObservedAccessibilityEvent): EchoDecision {
        windows.removeAll { it.endTs < event.timestamp }
        val echo = windows.firstOrNull { window ->
            window.targetWindowId == event.windowId &&
                event.type in window.expectedEventTypes &&
                event.timestamp in window.startTs..window.endTs
        }
        if (echo != null) return EchoDecision.ECHO
        if (windows.isNotEmpty()) {
            windows.forEach { interruptedActionIds += it.actionId }
            windows.clear()
            return EchoDecision.USER_INTERVENTION
        }
        return EchoDecision.IGNORED
    }

    fun isInterrupted(actionId: String): Boolean = actionId in interruptedActionIds
}
