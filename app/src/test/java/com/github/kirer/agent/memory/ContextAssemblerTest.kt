package com.github.kirer.agent.memory

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContextAssemblerTest {
    @Test
    fun mainContextNeverContainsRawJobTraces() {
        val text = ContextAssembler.buildMainContext(
            recentMessages = listOf("用户: 你好"),
            activeTasks = listOf(ContextTaskSummary("j1", "整理消息", "CHECKPOINTED")),
            memories = listOf(ContextMemory("SEMANTIC", "user", "偏好中文")),
        )
        assertFalse(text.contains("RAW_NODE_TREE"))
        assertTrue(text.contains("整理消息"))
    }

    @Test
    fun runtimeContextOnlyContainsItsOwnTrace() {
        val traces = listOf(
            ContextTrace("j1", 0, "MODEL_RESPONSE", "j1-trace"),
            ContextTrace("j2", 0, "MODEL_RESPONSE", "j2-trace"),
        )
        val j1 = ContextAssembler.buildRuntimeContext("j1", "goal1", traces, emptyList())
        assertTrue(j1.contains("j1-trace"))
        assertFalse(j1.contains("j2-trace"))
        val j2 = ContextAssembler.buildRuntimeContext("j2", "goal2", traces, emptyList())
        assertTrue(j2.contains("j2-trace"))
        assertFalse(j2.contains("j1-trace"))
    }
}
