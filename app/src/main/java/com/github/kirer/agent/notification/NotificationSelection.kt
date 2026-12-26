package com.github.kirer.agent.notification

import com.github.kirer.agent.policy.ApprovalCanonicalizer.sha256
import java.util.UUID

internal class NotificationSelection(private val now: () -> Long) {
    private val targets = mutableMapOf<String, NotificationCandidate>()
    private var expiresAt = 0L

    @Synchronized
    fun publish(candidates: List<NotificationCandidate>): List<NotificationSummary> {
        targets.clear()
        expiresAt = now() + 120_000L
        return candidates.map { candidate ->
            var id: String
            do {
                id = "n" + UUID.randomUUID().toString().replace("-", "").take(12)
            } while (id in targets)
            targets[id] = candidate.identity()
            NotificationSummary(id, candidate.packageName, candidate.remoteInputAction != null)
        }
    }

    @Synchronized
    fun resolve(id: String, lookup: (String) -> NotificationCandidate?): NotificationCandidate? {
        if (now() >= expiresAt) targets.clear()
        val expected = targets.remove(id) ?: return null
        return lookup(expected.key)?.takeIf { now() < expiresAt && it.identity() == expected }
    }

    // The list never reads message bodies. Approval binds the body digest after selection.
    private fun NotificationCandidate.identity() = copy(
        title = sha256(title),
        conversationTitle = conversationTitle?.let(::sha256),
        bodyHash = null,
    )
}
