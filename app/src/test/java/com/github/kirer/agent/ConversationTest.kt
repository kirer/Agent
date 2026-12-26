package com.github.kirer.agent

import com.github.kirer.agent.data.local.TaskCheckpointEntity
import com.github.kirer.agent.data.local.TaskEntity
import com.github.kirer.agent.domain.TaskStatus
import com.github.kirer.agent.orchestrator.Conversation
import com.github.kirer.agent.orchestrator.Plan
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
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

    @Test fun consecutiveRetriesBothRejectLegacyPlanWithoutSavingAnotherCheckpoint() = runBlocking {
        val original = failed.copy(goal = "京东搜索洗碗机")
        val state = """{"steps":[{"title":"搜索","kind":"LOOKUP","app":"京东","input":"洗碗机"}]}"""
        val legacy = TaskCheckpointEntity("legacy", original.jobId, 20, state, 1)
        val firstRetry = failed.copy(jobId = "retry-1", goal = "再试一次")
        for (history in listOf(listOf(original), listOf(firstRetry, original))) {
            val saved = Conversation.retryCheckpoint(history) { id -> legacy.takeIf { it.jobId == id } }
            assertEquals(legacy, saved)
            assertNull(Plan.restore(JSONObject(saved!!.stateJson), emptyList(), setOf("京东"), 1) { null })
        }
    }

    @Test fun retryRejectsBlockedIntermediateOrOriginalBeforeReadingAnyPlan() = runBlocking {
        val retry = failed.copy(jobId = "latest", goal = "重试", status = TaskStatus.SUCCEEDED)
        for (status in TaskStatus.entries - setOf(TaskStatus.FAILED, TaskStatus.SUCCEEDED)) {
            val blocked = failed.copy(jobId = "blocked", status = status)
            for (history in listOf(listOf(retry, blocked.copy(goal = "retry"), failed), listOf(retry, blocked))) {
                assertNull(Conversation.retryCheckpoint(history) { error("Unexpected checkpoint read for $it") })
                assertNull(Conversation.original(history))
            }
        }
    }

    @Test fun retryCheckpointStopsAtOriginalAndPrefersNewestPlan() = runBlocking {
        val retry = failed.copy(jobId = "retry-1", goal = "重试")
        val older = failed.copy(jobId = "older")
        val history = listOf(retry, failed, older)
        assertNull(Conversation.retryCheckpoint(history) { id ->
            check(id != older.jobId)
            null
        })
        val newest = TaskCheckpointEntity("plan", retry.jobId, 20, "{}", 3)
        assertEquals(newest, Conversation.retryCheckpoint(history) { id -> newest.copy(jobId = id) })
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
