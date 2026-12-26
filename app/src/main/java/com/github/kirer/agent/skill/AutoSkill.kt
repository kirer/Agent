package com.github.kirer.agent.skill

import com.github.kirer.agent.orchestrator.ExecutionRisk
import com.github.kirer.agent.orchestrator.Plan
import com.github.kirer.agent.runtime.Capability
import com.github.kirer.agent.runtime.digest
import org.json.JSONObject

/** Retain the shape of an explicit query, never the user's previous search term. */
object AutoSkill {
    private val term = Regex("""[\p{L}\p{N} ._-]{1,64}""")
    private val compound = Regex("""并且|然后|再帮|顺便|总结|分析|对比|不要|取消| and | then """, RegexOption.IGNORE_CASE)

    fun template(goal: String, plan: Plan, tools: List<Capability>): SkillDefinition? {
        val step = plan.steps.singleOrNull() ?: return null
        if (step.kind != "LOOKUP" || !term.matches(step.input) || compound.containsMatchIn(goal) ||
            ExecutionRisk.needsApproval(plan, goal, tools)) return null
        val prefix = goal.indexOf(step.input)
        if (prefix < 0 || prefix != goal.lastIndexOf(step.input) || goal.length - step.input.length < 2) return null
        val suffix = goal.length - prefix - step.input.length
        val draft = Workflow.draft(plan)
        if (draft.inputs.size != 1) return null
        val route = draft.steps.single()
        val pattern = digest(goal.take(prefix) + "\u0000" + goal.takeLast(suffix))
        val locator = JSONObject(requireNotNull(route.locator)).put("prefix", prefix)
            .put("suffix", suffix).put("pattern", pattern)
        val name = step.app.ifBlank { tools.singleOrNull { it.id == step.tool }?.name ?: return null }
        return draft.copy(skillId = "flow-" + digest(draft.skillId + pattern).take(16),
            name = "$name · 快速查询", steps = listOf(route.copy(locator = locator.toString())))
    }

    fun match(goal: String, skills: List<SkillDefinition>, tools: List<Capability>, apps: Set<String>, version: Int): Plan? {
        if (compound.containsMatchIn(goal)) return null
        return skills.groupBy { it.skillId }.values.mapNotNull { versions ->
            val skill = versions.maxBy { it.version }
            if (SkillLifecyclePolicy.stateAfterUpgrade(skill, version) != SkillLifecycleState.ACTIVE ||
                skill.steps.singleOrNull()?.action != "LOOKUP") return@mapNotNull null
            runCatching {
                val route = JSONObject(requireNotNull(skill.steps.single().locator))
                val left = route.getInt("prefix")
                val right = route.getInt("suffix")
                val value = goal.substring(left, goal.length - right)
                require(term.matches(value) && digest(goal.take(left) + "\u0000" + goal.takeLast(right)) == route.getString("pattern"))
                val plan = Workflow.bind(skill, listOf(value), tools, apps)
                require(!ExecutionRisk.needsApproval(plan, goal, tools))
                Plan(listOf(plan.steps.single().copy(title = "技能 · ${skill.name}")), skill)
            }.getOrNull()
        }.singleOrNull()
    }
}
