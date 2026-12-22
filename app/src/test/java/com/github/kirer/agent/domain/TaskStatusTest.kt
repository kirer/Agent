package com.github.kirer.agent.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskStatusTest {
    @Test
    fun terminalAndWaitingStatesAreClassified() {
        assertTrue(TaskStatus.SUCCEEDED.isTerminal)
        assertTrue(TaskStatus.FAILED.isTerminal)
        assertTrue(TaskStatus.CANCELLED.isTerminal)
        assertFalse(TaskStatus.RUNNING.isTerminal)
        assertTrue(TaskStatus.CHECKPOINTED.isWaiting)
        assertTrue(TaskStatus.WAITING_USER.isWaiting)
        assertFalse(TaskStatus.QUEUED.isWaiting)
    }
}
