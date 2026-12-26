package com.github.kirer.agent.notification

import com.github.kirer.agent.policy.ApprovalCanonicalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationTargetTest {
    private val action = NotificationActionCandidate(0, "回复", true, "reply", "intent-a")
    private val target = NotificationCandidate("key", "chat", "Alice", ApprovalCanonicalizer.sha256("message"), listOf(action), 123L, "room", "id")
    private fun fingerprint(candidate: NotificationCandidate) = ApprovalCanonicalizer.targetFingerprint(candidate, 0)
    private val approved = requireNotNull(fingerprint(target))

    @Test fun candidateDoesNotRetainNotificationBody() {
        assertNull(NotificationCandidate::class.java.declaredFields.find { it.name == "text" })
    }

    @Test fun filterChecksGrantBeforeActionsAndSkipsActionlessNotifications() {
        val grants = setOf("chat")
        assertEquals(false, acceptsNotification("other", grants) { error("read unauthorized actions") })
        assertEquals(false, acceptsNotification("chat", grants) { false })
        assertEquals(true, acceptsNotification("chat", grants) { true })
    }

    @Test
    fun sameKeyDifferentContactInvalidatesApproval() {
        assertNotEquals(approved, fingerprint(target.copy(title = "Bob")))
    }

    @Test
    fun sameTitleCannotMaskChangedConversationOrAction() {
        assertEquals(approved, fingerprint(target.copy()))
        assertNotEquals(approved, fingerprint(target.copy(bodyHash = ApprovalCanonicalizer.sha256("updated"))))
        assertNotEquals(approved, fingerprint(target.copy(conversationTitle = "other")))
        assertNotEquals(approved, fingerprint(target.copy(shortcutId = "other")))
        assertNotEquals(approved, fingerprint(target.copy(postTime = 124L)))
        for (changed in listOf(action.copy(intentId = "intent-b"), action.copy(resultKey = "reply "), action.copy(title = "发送"))) {
            assertNotEquals(approved, fingerprint(target.copy(actions = listOf(changed))))
        }
    }

    @Test
    fun missingIdentityCannotAuthorizeDispatch() {
        assertNull(fingerprint(target.copy(title = " ")))
        assertNull(fingerprint(target.copy(bodyHash = null)))
        assertNull(fingerprint(target.copy(postTime = 0L)))
        assertNull(fingerprint(target.copy(actions = emptyList())))
        for (invalid in listOf(action.copy(intentId = null), action.copy(resultKey = ""), action.copy(hasRemoteInput = false))) {
            assertNull(fingerprint(target.copy(actions = listOf(invalid))))
        }
    }
}
