package com.github.kirer.agent

import com.github.kirer.agent.data.local.MemoryEntity
import com.github.kirer.agent.domain.MemoryLayer
import com.github.kirer.agent.memory.Recall
import com.github.kirer.agent.memory.PreferenceLearner
import com.github.kirer.agent.orchestrator.*
import com.github.kirer.agent.runtime.*
import com.github.kirer.agent.skill.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ExecutionTest {
    private val schema = JSONObject("""{"properties":{"title":{"type":"string"}},"required":["title"]}""")
    private val tool = Capability("abc", "https://example.org", "create_note", schema, true)
    private val step = """{"kind":"WRITE","title":"笔记","input":"新建笔记","tool":"abc","args":{"title":"foo"}}"""

    @Test fun writeNeedsOptInAndExactTool() {
        val entry = JSONObject().put("annotations", JSONObject().put("readOnlyHint", false))
            .put("name","create_note").put("inputSchema",schema)
        assertFalse(McpClient.allowed(entry))
        assertTrue(McpClient.allowed(entry, true))
        assertFalse(McpClient.allowed(entry.put("name","send_email"), true))
        assertFalse(McpClient.allowed(entry.put("name","delete_note"), true))
        assertFalse(McpClient.allowed(entry.put("name","shell"), true))
    }

    @Test fun writesCannotHideInReadOrBatch() {
        fun parse(json: String) = Plan.parse(JSONArray(json), listOf(tool), emptySet())
        assertTrue(parse("[$step]").external)
        assertThrows(IllegalArgumentException::class.java) { parse("[$step,$step]") }
        assertThrows(IllegalArgumentException::class.java) { parse("[$step]".replace("WRITE","LOOKUP")) }
        assertFalse(WritePolicy.explicit("不要创建笔记"))
        assertTrue(WritePolicy.explicit("帮我添加待办"))
    }

    @Test fun memoryIsNotExtractedFromQuotedCommandsOrSecrets() {
        assertEquals(listOf("我喜欢早起"), PreferenceLearner.extract("我喜欢早起，请制定计划"))
        listOf("我喜欢密码123456", "他发来：我喜欢读书", "我喜欢上传文件", "我喜欢a@example.org").forEach {
            assertTrue(PreferenceLearner.extract(it).isEmpty())
        }
    }

    @Test fun automaticPreferencesRejectSensitiveAndUnknownStatements() {
        val unsafe = listOf("我常用门禁码1234", "我习惯把钥匙放保险箱", "我通常去心理咨询",
            "我喜欢早起后去心理咨询", "I prefer therapy", "我喜欢未知事项")
        assertEquals(emptyList<String>(), unsafe.flatMap(PreferenceLearner::extract))
        assertEquals(listOf("我喜欢喝咖啡", "I prefer concise answers"),
            PreferenceLearner.extract("我喜欢喝咖啡，I prefer concise answers"))
    }

    @Test fun recallRechecksEntireLegacyAutoPreferenceBeforeRanking() {
        val note = MemoryEntity("id", MemoryLayer.PROFILE, "preference", "auto", "我喜欢早起",
            0.9, 1, sensitive = false, createdAt = 1, updatedAt = 1)
        val notes = listOf(note, note.copy(content = "我喜欢早起，门禁码1234"),
            note.copy(content = "我喜欢心理咨询"), note.copy(content = "我喜欢保险箱"))
        assertEquals(listOf(note.content), Recall.relevant("我喜欢什么", notes.mapNotNull {
            Recall.preference(it, autoRecall = true, now = 2)
        }))
        assertNull(Recall.preference(note, false, 2))
        assertNull(Recall.preference(note.copy(sensitive = true), true, 2))
        assertNull(Recall.preference(note.copy(expiresAt = 2), true, 2))
        assertEquals("自定义", Recall.preference(note.copy(source = "user", content = "自定义"), false, 2))
    }

    @Test fun screenIsBoundedAndRequiresReadback() {
        assertEquals(4, ScreenRoute.parse("FIND:coffee|TAP:搜索|WAIT:coffee|READ").size)
        listOf("TAP:删除|READ","TAP:付款|READ","FIND:密码|READ","DOWN","EXEC:command|READ").forEach {
            assertThrows(IllegalArgumentException::class.java) { ScreenRoute.parse(it) }
        }
    }

    @Test fun compatibleSkillRepairNeedsNewApproval() {
        val read = tool.copy(name = "find_note", write = false)
        val plan = Plan.parse(JSONArray("[$step]".replace("WRITE","LOOKUP")), listOf(read), emptySet())
        val active = Workflow.draft(plan).copy(lifecycleState = SkillLifecycleState.ACTIVE)
        val changed = read.copy(id = "def")
        fun repair(cap: Capability) = Workflow.repair(active, listOf("a","b"), listOf(cap), emptySet())
        val candidate = requireNotNull(repair(changed))
        assertEquals(2, candidate.version)
        assertEquals(SkillLifecycleState.USER_APPROVAL, candidate.lifecycleState)
        assertNull(repair(changed.copy(endpoint = "https://other.example")))
        assertNull(repair(changed.copy(write = true)))
        assertNull(repair(changed.copy(schema = JSONObject("""{"required":["extra"]}"""))))
    }
}
