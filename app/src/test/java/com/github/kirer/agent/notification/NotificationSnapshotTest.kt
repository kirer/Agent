package com.github.kirer.agent.notification

import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationSnapshotTest {
    @Test fun malformedActionDoesNotHideOtherNotifications() {
        val result = readNotifications({ arrayOf("first", "bad", "denied", "last") }) { pkg ->
            pkg.takeIf {
                acceptsNotification(pkg, setOf("first", "bad", "last")) {
                    check(pkg != "bad")
                    true
                }
            }
        }
        assertEquals(listOf("first", "last"), result.items)
    }

    @Test fun distinguishesDisconnectedFailedAndEmptyReads() {
        fun status(read: (() -> Array<String>?)?) = readNotifications(read) { it }.status
        assertEquals(NotificationReadStatus.DISCONNECTED, status(null))
        assertEquals(NotificationReadStatus.FAILED, status { throw SecurityException() })
        assertEquals(NotificationReadStatus.FAILED, status { null })
        assertEquals(NotificationReadStatus.OK, status { emptyArray() })
    }

    @Test fun parseFailureIsDifferentFromNoMatchingItems() {
        val source = { arrayOf("one") }
        assertEquals(NotificationReadStatus.FAILED, readNotifications(source) { error("bad") }.status)
        assertEquals(NotificationReadStatus.OK, readNotifications(source) { null }.status)
    }
}
