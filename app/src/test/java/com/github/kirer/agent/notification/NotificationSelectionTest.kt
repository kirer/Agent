package com.github.kirer.agent.notification

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationSelectionTest {
    private var time = 0L
    private val selection = NotificationSelection { time }
    private val reply = NotificationActionCandidate(0, "回复", true, "reply", "token")
    private val a = NotificationCandidate("A", "chat", "Alice", null, listOf(reply), 10L, "room")
    private val b = a.copy(key = "B", title = "Bob")

    @Test fun unsupportedInputsAreDraftOnly() {
        // The listener omits both identifiers for choice-only or multiple inputs.
        val unsupported = reply.copy(resultKey = null, intentId = null)
        for (action in listOf(unsupported, reply.copy(resultKey = " "), reply.copy(intentId = null))) {
            val candidate = a.copy(actions = listOf(action))
            assertEquals(false, selection.publish(listOf(candidate)).single().replyable)
            assertNull(candidate.remoteInputAction)
        }
    }

    @Test fun unsupportedInputDoesNotHideLaterTextReply() {
        val unsupported = reply.copy(resultKey = null, intentId = null)
        val text = reply.copy(index = 1)
        val candidate = a.copy(actions = listOf(unsupported, text))
        assertEquals(text, candidate.remoteInputAction)
        assertEquals(true, selection.publish(listOf(candidate)).single().replyable)
    }

    @Test fun reorderKeepsDisplayedTarget() {
        val displayed = listOf(a, b)
        val id = selection.publish(displayed).first().id
        val refreshed = displayed.reversed()
        val selected = selection.resolve(id) { key -> refreshed.singleOrNull { it.key == key }?.copy(bodyHash = "digest") }
        assertEquals(a.copy(bodyHash = "digest"), selected)
        assertNull(selection.resolve(id) { error("already consumed") })
    }

    @Test fun changedOrMissingTargetRequiresReselection() {
        for (changed in listOf(null, b, a.copy(packageName = "other"), a.copy(postTime = 11L),
            a.copy(title = "Bob"), a.copy(conversationTitle = "other"), a.copy(shortcutId = "other"),
            a.copy(actions = listOf(reply.copy(intentId = "new"))))) {
            val id = selection.publish(listOf(a)).single().id
            assertNull(selection.resolve(id) { changed })
            assertNull(selection.resolve(id) { a })
        }
    }

    @Test fun expiredRefreshedAndLegacyIdsCannotReadNotifications() {
        val old = selection.publish(listOf(a)).single().id
        val id = selection.publish(listOf(a)).single().id
        assertNull(selection.resolve(old) { error("refreshed") })
        assertNull(selection.resolve("0") { error("legacy index") })
        time = 120_000
        assertNull(selection.resolve(id) { error("expired") })
    }
}
