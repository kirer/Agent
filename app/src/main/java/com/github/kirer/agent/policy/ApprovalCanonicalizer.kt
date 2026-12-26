package com.github.kirer.agent.policy

import com.github.kirer.agent.notification.NotificationCandidate
import java.security.MessageDigest
import java.text.Normalizer

data class CanonicalApprovalPayload(
    val packageName: String?,
    val actionType: String,
    val targetFingerprint: String?,
    val fields: Map<String, String>,
    val attachmentHashes: List<String> = emptyList(),
    val policyVersion: Int,
)

object ApprovalCanonicalizer {
    private val whitespace = Regex("\\s+")

    fun normalize(value: String): String {
        return Normalizer.normalize(value, Normalizer.Form.NFC)
            .trim()
            .replace(whitespace, " ")
    }

    fun canonicalString(payload: CanonicalApprovalPayload): String {
        val sortedFields = payload.fields.toSortedMap().entries.joinToString("&") { (key, value) ->
            "${normalize(key)}=${normalize(value)}"
        }
        val sortedAttachments = payload.attachmentHashes
            .map { normalize(it).lowercase() }
            .sorted()
            .joinToString(",")
        return listOf(
            normalize(payload.packageName ?: ""),
            normalize(payload.actionType),
            normalize(payload.targetFingerprint ?: ""),
            sortedFields,
            sortedAttachments,
            payload.policyVersion.toString(),
        ).joinToString("\n")
    }

    fun hash(payload: CanonicalApprovalPayload): String = sha256(canonicalString(payload))

    fun targetFingerprint(candidate: NotificationCandidate, actionIndex: Int): String? {
        val action = candidate.actions.getOrNull(actionIndex) ?: return null
        if (candidate.key.isBlank() || candidate.packageName.isBlank() || candidate.title.isBlank() ||
            candidate.bodyHash.isNullOrBlank() || candidate.postTime <= 0 || action.index != actionIndex || action.title.isBlank() ||
            !action.hasRemoteInput || action.resultKey.isNullOrBlank() || action.intentId.isNullOrBlank()
        ) return null

        // Preserve exact identifiers and field boundaries, including embedded newlines.
        val fields = listOf(
            "notification-reply-v3", candidate.key, candidate.packageName, candidate.title, candidate.bodyHash,
            candidate.conversationTitle, candidate.shortcutId, candidate.postTime.toString(),
            actionIndex.toString(), action.title, action.resultKey, action.intentId,
        )
        return sha256(fields.joinToString("") { value -> value?.let { "${it.length}:$it" } ?: "-1:" })
    }

    fun sha256(value: String): String {
        return MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }
}
