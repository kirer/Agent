package com.github.kirer.agent.skill

import com.github.kirer.agent.orchestrator.Plan
import com.github.kirer.agent.runtime.Capability
import com.github.kirer.agent.runtime.digest
import org.json.JSONArray
import org.json.JSONObject

/** Persist topology and typed argument slots only, never a previous user's values. */
object Workflow {
    fun draft(plan: Plan): SkillDefinition {
        val inputs = mutableListOf<SkillInput>()
        val steps = plan.steps.mapIndexed { i, step ->
            val param = "input${i + 1}"
            inputs += SkillInput(param)
            val args = JSONObject()
            for (key in step.args.keys().asSequence().sorted()) {
                val value = step.args.get(key)
                val slot = if (value == step.input) param else "${i + 1}_$key"
                if (slot != param) inputs += SkillInput(slot, when (value) {
                    is Number -> "number"
                    is Boolean -> "boolean"
                    else -> "string"
                })
                args.put(key, slot)
            }
            val pattern = step.json().put("identity", step.toolIdentity).put("title", "步骤 ${i + 1}").put("input", param).put("args", args)
            SkillStep(i, step.kind, pattern.toString(), param)
        }
        val id = "flow-" + digest(steps.toString() + inputs).take(10)
        return SkillDefinition(id, 1, plan.steps.joinToString(" → ") {
            it.app.ifEmpty { if (it.kind == "THINK") "分析" else "查询" }
        }, "1-1", inputs, listOf("summary"), steps, steps.size, SkillLifecycleState.USER_APPROVAL, true)
    }

    fun repair(skill: SkillDefinition, values: List<String>, tools: List<Capability>, apps: Set<String>): SkillDefinition? {
        if (skill.lifecycleState != SkillLifecycleState.ACTIVE || !skill.dryRunPassed) return null
        var changed = false
        val steps = skill.steps.map { step ->
            val route = JSONObject(step.locator ?: return null)
            val old = route.optString("tool")
            if (step.action != "LOOKUP" || old.isBlank() || tools.any { it.id == old }) return@map step
            val match = tools.singleOrNull { !it.write && it.identity == route.optString("identity") } ?: return null
            if (changed) return null
            changed = true
            step.copy(locator = route.put("tool", match.id).toString())
        }
        if (!changed) return null
        val candidate = skill.copy(version = skill.version + 1, steps = steps, failStreak = 0)
        if (runCatching { bind(candidate, values, tools, apps) }.isFailure) return null
        return candidate.copy(lifecycleState = SkillLifecycleState.USER_APPROVAL)
    }

    fun bind(skill: SkillDefinition, values: List<String>, tools: List<Capability>, apps: Set<String>): Plan {
        require(skill.lifecycleState == SkillLifecycleState.ACTIVE && skill.dryRunPassed)
        require(skill.inputs.size == values.size && values.none { it.isBlank() })
        val params = skill.inputs.map { it.name }.zip(values).toMap()
        require(SkillRunner.runDryRun(skill, params).passed)
        val array = JSONArray()
        skill.steps.forEach { step ->
            val item = JSONObject(requireNotNull(step.locator))
            val args = item.getJSONObject("args")
            for (key in args.keys().asSequence().toList()) {
                val slot = args.getString(key)
                val value = params.getValue(slot)
                args.put(key, when (skill.inputs.first { it.name == slot }.type) {
                    "number" -> value.toLongOrNull() ?: value.toDouble()
                    "boolean" -> value.toBooleanStrict()
                    else -> value
                })
            }
            array.put(item.put("input", params.getValue(item.getString("input"))))
        }
        return Plan.parse(array, tools, apps, skill)
    }
}
