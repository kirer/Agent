package com.github.kirer.agent.scheduler

import com.github.kirer.agent.domain.TaskStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResourceLockManagerTest {
    @Test
    fun lockQueuesWaiterAndReleasePromotesIt() {
        val manager = ResourceLockManager()
        assertTrue(manager.tryAcquire("a", ResourceLockManager.GUI_FOREGROUND))
        assertFalse(manager.tryAcquire("b", ResourceLockManager.GUI_FOREGROUND))
        assertEquals(listOf("b"), manager.waiters(ResourceLockManager.GUI_FOREGROUND))
        assertEquals("b", manager.release("a", ResourceLockManager.GUI_FOREGROUND))
        assertEquals("b", manager.holder(ResourceLockManager.GUI_FOREGROUND))
    }

    @Test
    fun waitingStateReleasesOnlyForegroundAndNotificationLocks() {
        val manager = ResourceLockManager()
        manager.tryAcquire("a", ResourceLockManager.GUI_FOREGROUND)
        manager.tryAcquire("a", "NOTIFICATION_REPLY:1")
        manager.tryAcquire("a", "NETWORK")
        val released = manager.releaseWaitingLocks("a")
        assertEquals(2, released.size)
        assertNull(manager.holder(ResourceLockManager.GUI_FOREGROUND))
        assertNull(manager.holder("NOTIFICATION_REPLY:1"))
        assertEquals("a", manager.holder("NETWORK"))
    }

    @Test
    fun dependentWaitingTaskIsReadyWhenDependencyCompletes() {
        val tasks = listOf(
            DependencyState("b", "a", TaskStatus.WAITING_RESOURCE),
            DependencyState("c", "a", TaskStatus.WAITING_USER),
            DependencyState("d", "other", TaskStatus.WAITING_RESOURCE),
        )
        assertEquals(listOf("b"), DependencyScheduler.readyDependents("a", tasks))
    }
}
