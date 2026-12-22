package com.github.kirer.agent.policy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ApprovalCanonicalizerTest {
    private val base = CanonicalApprovalPayload(
        packageName = "com.example.chat",
        actionType = PolicyEngine.ACTION_NOTIFICATION_REPLY,
        targetFingerprint = "target-hash",
        fields = mapOf("replyText" to "你好", "notificationTitle" to "消息"),
        attachmentHashes = listOf("b", "a"),
        policyVersion = 1,
    )

    @Test
    fun fieldOrderAndWhitespaceDoNotChangeHash() {
        val reordered = base.copy(
            fields = linkedMapOf("notificationTitle" to "  消息 ", "replyText" to "你好  "),
            attachmentHashes = listOf("a", "b"),
        )
        assertEquals(ApprovalCanonicalizer.hash(base), ApprovalCanonicalizer.hash(reordered))
    }

    @Test
    fun changingProtectedFieldInvalidatesHash() {
        assertNotEquals(ApprovalCanonicalizer.hash(base), ApprovalCanonicalizer.hash(base.copy(fields = base.fields + ("replyText" to "改"))))
        assertNotEquals(ApprovalCanonicalizer.hash(base), ApprovalCanonicalizer.hash(base.copy(packageName = "com.other")))
        assertNotEquals(ApprovalCanonicalizer.hash(base), ApprovalCanonicalizer.hash(base.copy(targetFingerprint = "other")))
        assertNotEquals(ApprovalCanonicalizer.hash(base), ApprovalCanonicalizer.hash(base.copy(attachmentHashes = listOf("a"))))
        assertNotEquals(ApprovalCanonicalizer.hash(base), ApprovalCanonicalizer.hash(base.copy(policyVersion = 2)))
    }
}
