package com.github.kirer.agent.policy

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

    fun targetFingerprint(
        notificationKey: String,
        packageName: String,
        actionIndex: Int,
        actionTitle: String,
        resultKey: String,
    ): String {
        return sha256(
            listOf(
                normalize(notificationKey),
                normalize(packageName),
                actionIndex.toString(),
                normalize(actionTitle),
                normalize(resultKey),
            ).joinToString("\n"),
        )
    }

    fun sha256(value: String): String {
        return MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }
}
