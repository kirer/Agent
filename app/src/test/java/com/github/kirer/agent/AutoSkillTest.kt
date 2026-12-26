package com.github.kirer.agent

import com.github.kirer.agent.orchestrator.*
import com.github.kirer.agent.skill.*
import com.github.kirer.agent.runtime.AppQuery
import com.github.kirer.agent.runtime.executedSkill
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AutoSkillTest {
    private val step = Step("搜相机", "LOOKUP", "相机", "", JSONObject(), "京东", emptyList())
    private val plan = Plan(listOf(step))
    private fun draft(term: String) = AutoSkill.template("京东搜索$term",
        Plan(listOf(step.copy(input = term))), emptyList())!!

    @Test fun reusableWithoutPreviousContent() {
        val a = draft("相机")
        assertEquals(a.skillId, draft("收音机").skillId)
        assertFalse(a.toString().contains("相机"))
        val active = a.copy(lifecycleState = SkillLifecycleState.ACTIVE)
        assertEquals("收音机", AutoSkill.match("京东搜索收音机", listOf(active), emptyList(), setOf("京东"), 1)?.steps?.single()?.input)
        for (goal in listOf("京东搜索联系人", "京东搜索耳机然后付款", "京东搜索相机并且总结", "淘宝搜索相机"))
            assertNull(AutoSkill.match(goal, listOf(active), emptyList(), setOf("京东"), 1))
        assertNull(AutoSkill.match("京东搜索收音机", listOf(a), emptyList(), setOf("京东"), 1))
        assertNull(AutoSkill.match("京东搜索收音机", listOf(active), emptyList(), emptySet(), 1))
    }

    @Test fun manualAndAutomaticRunsKeepTheSkillVersionInTheirCheckpoint() {
        val active = draft("相机").copy(version = 2, lifecycleState = SkillLifecycleState.ACTIVE)
        val apps = setOf("京东")
        val manual = Workflow.bind(active, listOf("耳机"), emptyList(), apps)
        val automatic = requireNotNull(AutoSkill.match("京东搜索耳机", listOf(active), emptyList(), apps, 1))
        for (run in listOf(manual, automatic)) {
            val saved = run.checkpoint()
            assertEquals(active.skillId, saved.getString("skillId"))
            assertEquals(2, saved.getInt("skillVersion"))
        }
        assertFalse(plan.checkpoint().has("skillId"))
    }

    @Test fun checkpointRestoreRejectsUnverifiableOrSuspendedSkills() = kotlinx.coroutines.runBlocking {
        val active = draft("相机").copy(lifecycleState = SkillLifecycleState.ACTIVE)
        val apps = setOf("京东")
        suspend fun restore(saved: JSONObject, current: SkillDefinition) =
            Plan.restore(saved, emptyList(), apps, 1) { id -> current.takeIf { it.skillId == id } }
        val suspended = active.copy(lifecycleState = SkillLifecycleState.SUSPENDED)
        val manual = Workflow.bind(active, listOf("耳机"), emptyList(), apps)
        val automatic = requireNotNull(AutoSkill.match("京东搜索耳机", listOf(active), emptyList(), apps, 1))
        for (run in listOf(manual, automatic)) {
            val legacy = JSONObject().put("steps", org.json.JSONArray(run.encode()))
            assertNull(restore(legacy, suspended))
            for (key in listOf("skillId", "skillVersion"))
                assertNull(restore(run.checkpoint().apply { remove(key) }, active))
            assertNull(restore(run.checkpoint(), suspended))
            assertNull(restore(run.checkpoint(), active.copy(version = 2)))
            assertEquals(active, restore(run.checkpoint(), active)?.skill)
        }
        assertEquals(plan.encode(), restore(plan.checkpoint(), suspended)?.encode())
    }

    @Test fun directSearchOnlyCreditsTheSameLookup() {
        val active = draft("相机").copy(version = 2, lifecycleState = SkillLifecycleState.ACTIVE)
        val goal = "京东搜索耳机"
        val direct = requireNotNull(AppQuery.parse(goal))
        val reuse = requireNotNull(AutoSkill.match(goal, listOf(active), emptyList(), setOf("京东"), 1))
        val run = direct.searchPlan(reuse)
        assertEquals(active, run.skill)
        assertEquals(2, run.checkpoint().getInt("skillVersion"))
        assertNull(direct.searchPlan(null).skill)
        assertNull(direct.copy(app = "淘宝").searchPlan(reuse).skill)
        val prices = requireNotNull(AppQuery.parse("京东搜索耳机价格"))
        val different = requireNotNull(AutoSkill.match("京东搜索耳机价格", listOf(active), emptyList(), setOf("京东"), 1))
        assertNull(prices.searchPlan(different).skill)
        assertEquals("耳机", prices.searchPlan(different).steps.single().input)
    }

    @Test fun planlessFailuresCountOnlyAfterSkillExecutionStarts() {
        for (message in listOf("任务超时", "执行异常")) {
            val failure = AssistantResult(message, false)
            assertNull(failure.executedSkill(null))
            var skill = draft("相机").copy(version = 2, lifecycleState = SkillLifecycleState.ACTIVE)
            repeat(3) {
                val started = Workflow.bind(skill, listOf("耳机"), emptyList(), setOf("京东")).skill
                val recorded = failure.executedSkill(started)
                assertEquals(skill, recorded)
                skill = SkillLifecyclePolicy.afterExecution(requireNotNull(recorded), failure.success)
            }
            assertEquals(SkillLifecycleState.SUSPENDED, skill.lifecycleState)
        }
    }

    @Test fun onlyConsecutiveFailuresSuspendAnActiveSkill() {
        var skill = draft("相机").copy(lifecycleState = SkillLifecycleState.ACTIVE)
        fun finish(success: Boolean, expected: Int) {
            skill = SkillLifecyclePolicy.afterExecution(skill, success)
            assertEquals(expected, skill.failStreak)
            assertEquals(if (expected == 3) SkillLifecycleState.SUSPENDED else SkillLifecycleState.ACTIVE, skill.lifecycleState)
        }
        finish(false, 1)
        finish(false, 2)
        finish(true, 0)
        finish(false, 1)
        finish(false, 2)
        finish(false, 3)
        assertNull(AutoSkill.match("京东搜索相机", listOf(skill), emptyList(), setOf("京东"), 1))
        assertEquals(skill, SkillLifecyclePolicy.afterExecution(skill, true))
    }

    @Test fun checklistIsBoundedAndTextOnly() {
        val summary = Conclusion.parse("""{"conclusion":"出发","sections":[{"type":"checklist","rows":[["饮用水"],[{"action":"send"}],["背包"]]}]}""")!!
        assertEquals(listOf(listOf("饮用水"), listOf("背包")), summary.sections.single().rows)
    }

    @Test fun rejectWritesAndUnclearArguments() {
        assertNull(AutoSkill.template("京东搜索相机", Plan(listOf(step.copy(kind = "WRITE"))), emptyList()))
        assertNull(AutoSkill.template("找东西", plan, emptyList()))
        assertNull(AutoSkill.template("京东搜索相机和相机", plan, emptyList()))
    }
}
