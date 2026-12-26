package com.github.kirer.agent.policy

import com.github.kirer.agent.data.local.ActionExecutionEntity
import org.junit.Assert.*
import org.junit.Test

class ReplyPrivacyTest {
    private val fields = mapOf("notificationKey" to "fixture-key", "notificationTitle" to "fixture-title", "replyText" to "fixture-body")

    @Test fun historyOmitsCommandArguments() {
        for (prefix in listOf("/reply ", "/REPLY ", "/reply\t")) {
            assertFalse(replyHistory(prefix + "0 fixture-body").contains("fixture-body"))
        }
        assertEquals("hello", replyHistory("hello"))
    }

    @Test fun storageOmitsBothFields() {
        val stored = requireNotNull(encodeReply(fields) { "opaque" })
        assertTrue(fields.values.none { it in stored })
    }

    @Test fun encryptionFailureStopsCreation() {
        assertNull(encodeReply(fields) { "" })
    }

    @Test fun pendingPayloadRoundTripsAndCannotFallBackToPlaintext() {
        var plaintext = ""
        val stored = requireNotNull(encodeReply(fields) { plaintext = it; "opaque" })
        assertEquals(fields, decodeReply(stored) { if (it == "opaque") plaintext else "" })
        assertNull(decodeReply(plaintext) { plaintext })
        assertNull(decodeReply(stored) { "" })
        assertNull(decodeReply(stored) { "{}" })
    }

    @Test fun consumptionDropsPayloadAndKeyOnlyForNotificationReplies() {
        val action = ActionExecutionEntity(
            "action", "job", "once", RiskLevel.EXTERNAL_LOW, PolicyEngine.ACTION_NOTIFICATION_REPLY,
            DispatchState.PREPARED, "pkg", "key", 0, "reply:v1:opaque", approvalId = "approval",
            precheckFingerprint = "fingerprint", reconcileStatus = ReconcileStatus.NONE,
            resultDetail = null, createdAt = 1, updatedAt = 1,
        )
        assertEquals(action.copy(canonicalFieldsJson = "{}", notificationKey = null), action.clearReply())
        val display = action.copy(actionType = PolicyEngine.ACTION_VIRTUAL_DISPLAY_CONTROL)
        assertEquals(display, display.clearReply())
    }
}
