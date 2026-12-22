package com.github.kirer.agent

import com.github.kirer.agent.data.local.TaskEntity
import com.github.kirer.agent.domain.TaskStatus
import com.github.kirer.agent.orchestrator.Conversation
import org.junit.Assert.*
import org.junit.Test

class ConversationTest {
    private val failed = TaskEntity("a", "搜索", "百度搜索洗碗机", TaskStatus.FAILED,
        idempotencyKey = "a", budgetJson = "{}", resultSummary = "需要 Shizuku", createdAt = 1, updatedAt = 2)

    @Test fun retryUsesFailedTurnAndNeverSkipsPendingWork() {
        assertTrue(Conversation.isRetry("再试一次"))
        assertFalse(Conversation.isRetry("再试一次，换成冰箱"))
        assertEquals(failed, Conversation.retryTarget(failed))
        for (status in TaskStatus.entries.filterNot { it == TaskStatus.FAILED || it == TaskStatus.SUCCEEDED })
            assertNull(Conversation.retryTarget(failed.copy(status = status)))
    }

    @Test fun repeatedRetryAnchorsBeforeOriginalQuestion() {
        val question = failed.copy(jobId = "double", goal = "Double it", resultSummary = "94")
        val turns = listOf(failed.copy(goal = "retry"), failed.copy(goal = "再试一次"), question,
            failed.copy(goal = "Reply only with 47"))
        assertEquals("double", Conversation.original(turns)?.jobId)
    }

    @Test fun includesRepliesAndFailureInChronologicalOrder() {
        val context = Conversation.describe(listOf(failed.copy(goal = "为什么", resultSummary = "请授权"), failed))
        assertTrue(context.contains("洗碗机") && context.contains("FAILED"))
        assertTrue(context.indexOf("Shizuku") in 0 until context.indexOf("请授权"))
    }

    @Test fun excludesSensitiveTurnsChildrenAndOldTasks() {
        val context = Conversation.describe(listOf(failed.copy(goal = "验证码 456123"),
            failed.copy(parentJobId = "child", goal = "私有轨迹"), failed.copy(goal = "13800001111"),
            failed, failed, failed.copy(goal = "旧任务")))
        assertTrue(context.contains("PHONE_REDACTED"))
        assertFalse(Regex("456123|私有轨迹|13800001111|旧任务").containsMatchIn(context))
    }
}
