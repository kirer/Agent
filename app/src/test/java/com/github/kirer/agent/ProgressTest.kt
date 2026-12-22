package com.github.kirer.agent

import com.github.kirer.agent.orchestrator.*
import com.github.kirer.agent.runtime.BrowserSearch
import com.github.kirer.agent.runtime.Capability
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ProgressTest {
    private val step = Step("查询", "LOOKUP", "洗碗机", "", JSONObject(), BrowserSearch.name, emptyList())
    private val goal = "用浏览器打开百度搜索一下洗碗机"

    @Test fun publicSearchOnlyWhenExplicit() {
        assertEquals("洗碗机", BrowserSearch.directQuery(goal))
        assertEquals("dishwasher", BrowserSearch.directQuery("Use Xiaomi browser to search Baidu for dishwasher"))
        assertNull(BrowserSearch.directQuery("用浏览器百度搜索洗碗机并总结"))
        assertFalse(ExecutionRisk.needsApproval(Plan(listOf(step)), goal, emptyList()))
        assertTrue(ExecutionRisk.needsApproval(Plan(listOf(step)), "不要搜索洗碗机", emptyList()))
        for (unsafe in listOf(step.copy(input = "历史隐私"), step.copy(kind = "WRITE"),
            step.copy(kind = "SCREEN"), step.copy(app = "com.example.private")))
            assertTrue(ExecutionRisk.needsApproval(Plan(listOf(step, unsafe)), goal, emptyList()))
    }

    @Test fun mcpReadOnlyIsInsufficientByItself() {
        val tool = Capability("t", "local", "web_search", JSONObject())
        val plan = Plan(listOf(step.copy(app = "", tool = "t", args = JSONObject().put("query", "洗碗机"))))
        assertFalse(ExecutionRisk.needsApproval(plan, goal, listOf(tool)))
        assertTrue(ExecutionRisk.needsApproval(plan, goal, listOf(tool.copy(name = "read_mail"))))
        assertTrue(ExecutionRisk.needsApproval(plan, goal, listOf(tool.copy(write = true))))
    }

    @Test fun resultSupportsOnlyBoundedText() {
        val report = Conclusion.parse("""{"conclusion":"结果","facts":[{"label":"来源","value":"网页","action":"run"},{}]}""")!!
        assertEquals(listOf("来源" to "网页"), report.facts)
        assertNull(Conclusion.parse("""{"action":"run"}"""))
    }
}
