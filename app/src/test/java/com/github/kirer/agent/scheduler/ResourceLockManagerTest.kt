package com.github.kirer.agent.scheduler

import com.github.kirer.agent.domain.TaskStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.*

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

    @Test
    fun contentionSuspendsUntilReleaseAndSkipsCancelledWaiter() = runBlocking {
        val manager = ResourceLockManager()
        val gui = ResourceLockManager.GUI_FOREGROUND
        val events = mutableListOf<String>()
        fun enqueue(id: String) = launch(start = CoroutineStart.UNDISPATCHED) {
            manager.withResource(id, gui, { from, to ->
                events += "$id:$from->$to"
                true
            }) {
                assertEquals(id, manager.holder(gui))
                events += "$id:run"
            }
        }
        val jobs = manager.withResource("a", gui, { _, _ -> error("unexpected wait") }) {
            val b = enqueue("b")
            val c = enqueue("c")
            val d = enqueue("d")
            assertEquals(listOf("b", "c", "d"), manager.waiters(gui))
            c.cancelAndJoin()
            assertEquals(listOf("b", "d"), manager.waiters(gui))
            listOf(b, d)
        }
        withTimeout(2000) { jobs.joinAll() }
        assertEquals(listOf("b:RUNNING->WAITING_RESOURCE", "c:RUNNING->WAITING_RESOURCE",
            "d:RUNNING->WAITING_RESOURCE", "b:WAITING_RESOURCE->RUNNING", "b:run",
            "d:WAITING_RESOURCE->RUNNING", "d:run"), events)
        assertNull(manager.holder(gui))
    }

    @Test
    fun rejectedResumePassesLockToNextWaiter() = runBlocking {
        val manager = ResourceLockManager()
        val resource = ResourceLockManager.NOTIFICATION_REPLY_PREFIX + "key"
        assertTrue(manager.tryAcquire("owner", resource))
        val stopped = async(start = CoroutineStart.UNDISPATCHED) {
            runCatching {
                manager.withResource("stopped", resource, { _, to -> to == TaskStatus.WAITING_RESOURCE }) {
                    "unexpected execution"
                }
            }
        }
        val next = async(start = CoroutineStart.UNDISPATCHED) {
            manager.withResource("next", resource, { _, _ -> true }) { manager.holder(resource) }
        }
        manager.releaseWaitingLocks("owner")
        withTimeout(2000) {
            assertTrue(stopped.await().exceptionOrNull() is IllegalStateException)
            assertEquals("next", next.await())
        }
        assertNull(manager.holder(resource))
    }
}
