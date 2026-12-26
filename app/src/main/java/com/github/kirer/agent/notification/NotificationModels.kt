package com.github.kirer.agent.notification

data class NotificationActionCandidate(
    val index: Int,
    val title: String,
    val hasRemoteInput: Boolean,
    val resultKey: String?,
    val intentId: String? = null,
)

internal fun List<NotificationActionCandidate>.firstTextReply() = firstOrNull {
    it.hasRemoteInput && !it.resultKey.isNullOrBlank() && !it.intentId.isNullOrBlank() && it.title.isNotBlank()
}

data class NotificationSummary(val id: String, val packageName: String, val replyable: Boolean)

data class NotificationCandidate(
    val key: String,
    val packageName: String,
    val title: String,
    val bodyHash: String?,
    val actions: List<NotificationActionCandidate>,
    val postTime: Long = 0,
    val conversationTitle: String? = null,
    val shortcutId: String? = null,
) {
    val remoteInputAction: NotificationActionCandidate?
        get() = actions.firstTextReply()
}

sealed interface DispatchOutcome {
    data class Dispatched(val detail: String) : DispatchOutcome
    data class Aborted(val reason: String) : DispatchOutcome
    data class Failed(val reason: String) : DispatchOutcome
}
