package com.github.kirer.agent

import com.github.kirer.agent.orchestrator.*
import com.github.kirer.agent.memory.Recall
import com.github.kirer.agent.runtime.Capability
import com.github.kirer.agent.skill.*
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class GraphTest {
    private val schema = JSONObject("""{"required":["city"],"properties":{"city":{"type":"string"},"days":{"type":"integer","maximum":7}}}""")
    private val weather = Capability("t1", "https://example.org", "weather", schema)
    private val task = """{"title":"天气","kind":"LOOKUP","input":"北京","tool":"t1","args":{"city":"北京","days":2}}"""
    private val think = """{"title":"安排","kind":"THINK","input":"制定周末行程"}"""
    private fun parse(s: String) = Plan.parse(JSONArray(s), listOf(weather), setOf("高德地图"))

    @Test fun tracesUseOnlyFixedLabelsAndPlanOrder() {
        val kinds = listOf("LOOKUP", "SCREEN", "THINK", "REMIND", "WRITE")
        val secret = "屏幕原文"
        val traces = kinds.mapIndexed { i, kind ->
            Step(secret, kind, secret, secret, JSONObject().put("value", secret), secret, emptyList(), secret)
                .startTrace("parent", i, skipped = i == 2)
        }
        assertEquals(kinds, traces.map { it.kind })
        assertEquals((1..5).toList(), traces.map { it.step })
        assertEquals(5, traces.map { it.traceId }.distinct().size)
        assertEquals("上游未完成，已跳过", traces[2].outputSummary)
        traces.forEach {
            assertEquals("parent", it.jobId)
            assertTrue(it.inputSummary.isNotBlank())
            assertFalse(it.toString().contains(secret))
            assertTrue(requireNotNull(it.expiresAt) > it.createdAt)
        }
    }

    @Test fun checksInputsAndToolIdentity() {
        assertTrue(parse("[$task]").external)
        listOf(task.replace("t1","t9"), task.replace(":2",":9"), task.replace("city","address"),
            think.replace("THINK","SHELL"), think.replace("THINK","LOOKUP")).forEach {
            assertThrows(IllegalArgumentException::class.java) { parse("[$it]") }
        }
    }

    @Test fun rejectsCyclesAndExcessiveFanOut() {
        assertThrows(IllegalArgumentException::class.java) { parse("[${JSONObject(think).put("after", JSONArray("[0]"))}]") }
        assertThrows(IllegalArgumentException::class.java) { parse(List(7) { think }.joinToString(",", "[", "]")) }
    }

    @Test fun independentTasksOverlapAndJoinInDependencyOrder() = runBlocking {
        val plan = parse("[$task,$think,${JSONObject(think).put("after", JSONArray("[1,0]"))}]")
        val barrier = CompletableDeferred<Unit>()
        val output = withTimeout(3000) {
            GraphRunner(2).run(plan) { i, _, data ->
                if (i == 0) barrier.await()
                if (i == 1) barrier.complete(Unit)
                if (i == 2) assertEquals(listOf("1","0"), data.map { it.text })
                Outcome("$i", i != 1)
            }
        }
        assertEquals(listOf(true,false,true), output.map { it.ok })
    }

    @Test fun parentCancellationStopsChildren() = runBlocking {
        val started = CompletableDeferred<Unit>()
        var ended = false
        val parent = launch {
            GraphRunner().run(parse("[$think]")) { _, _, _ ->
                started.complete(Unit)
                try { awaitCancellation() } finally { ended = true }
            }
        }
        started.await()
        parent.cancelAndJoin()
        assertTrue(ended)
    }

    @Test fun skillRebindsWithoutOldData() {
        val draft = Workflow.draft(parse("[$task,$think]"))
        assertFalse(draft.toString().contains("北京"))
        val values = listOf("南京","3","整理")
        assertThrows(IllegalArgumentException::class.java) { Workflow.bind(draft, values, listOf(weather), emptySet()) }
        val active = draft.copy(lifecycleState = SkillLifecycleState.ACTIVE)
        val plan = Workflow.bind(active, values, listOf(weather), emptySet())
        assertEquals("南京", plan.steps[0].args.getString("city"))
        assertEquals(3, plan.steps[0].args.getInt("days"))
        assertThrows(IllegalArgumentException::class.java) { Workflow.bind(active, values, emptyList(), emptySet()) }
    }

    @Test fun approvalBindsPayloadAndJob() {
        val raw = """{"expires":99,"args":"北京"}"""
        val ticket = PlanTicket.issue("a", raw)
        assertTrue(PlanTicket.valid(ticket, "a", raw, 90))
        assertFalse(PlanTicket.valid(ticket, "a", raw, 100))
        assertFalse(PlanTicket.valid(ticket, "b", raw, 90))
        assertFalse(PlanTicket.valid(ticket, "a", raw.replace("北京","南京"), 90))
    }

    @Test fun ranksRelevantPreferences() {
        assertEquals("咖啡口味", Recall.relevant("咖啡口味", listOf("无关","偏好短回答","咖啡口味")).first())
    }

    @Test fun reminderRequiresTimeAndCard() {
        val valid = """[{"title":"提醒","input":"喝水","kind":"REMIND","args":{"at":1900000000000}}]"""
        assertTrue(parse(valid).external)
        assertThrows(IllegalArgumentException::class.java) { parse(valid.replace("1900000000000", "-1")) }
    }

    @Test fun fallbackMustMatchSupportedApplication() {
        val valid = """[{"title":"路线","input":"西湖","kind":"LOOKUP","app":"高德地图"}]"""
        assertTrue(parse(valid).external)
        assertThrows(IllegalArgumentException::class.java) { parse(valid.replace("高德地图", "其他应用")) }
    }
}
