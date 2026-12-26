package com.github.kirer.agent.notification

data class NotificationActionCandidate(
    val index: Int,
    val title: String,
    val hasRemoteInput: Boolean,
    val resultKey: String?,
    val intentId: String? = null,
)

data class NotificationCandidate(
    val key: String,
    val packageName: String,
    val title: String,
    val text: String,
    val actions: List<NotificationActionCandidate>,
    val postTime: Long = 0,
    val conversationTitle: String? = null,
    val shortcutId: String? = null,
) {
    val remoteInputAction: NotificationActionCandidate?
        get() = actions.firstOrNull { it.hasRemoteInput }
}

sealed interface DispatchOutcome {
    data class Dispatched(val detail: String) : DispatchOutcome
    data class Aborted(val reason: String) : DispatchOutcome
    data class Failed(val reason: String) : DispatchOutcome
}
