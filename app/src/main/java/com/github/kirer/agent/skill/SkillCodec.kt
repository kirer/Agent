package com.github.kirer.agent.skill

import com.github.kirer.agent.data.local.SkillEntity
import org.json.JSONArray
import org.json.JSONObject

object SkillCodec {
    fun toEntity(skill: SkillDefinition, updatedAt: Long = System.currentTimeMillis()): SkillEntity {
        val inputs = JSONArray().apply {
            skill.inputs.forEach { input ->
                put(JSONObject().put("name", input.name).put("type", input.type).put("required", input.required))
            }
        }
        val steps = JSONArray().apply {
            skill.steps.forEach { step ->
                put(
                    JSONObject()
                        .put("index", step.index)
                        .put("action", step.action)
                        .put("locator", step.locator ?: JSONObject.NULL)
                        .put("paramName", step.paramName ?: JSONObject.NULL)
                        .put("isFinalSubmit", step.isFinalSubmit),
                )
            }
        }
        return SkillEntity(
            skillId = skill.skillId,
            version = skill.version,
            name = skill.name,
            lifecycleState = skill.lifecycleState,
            appVersionRange = skill.appVersionRange,
            inputSchemaJson = inputs.toString(),
            outputBindingsJson = JSONArray(skill.outputs).toString(),
            stepsJson = steps.toString(),
            dryRunPassed = skill.dryRunPassed,
            failStreak = skill.failStreak,
            dryRunStopStep = skill.dryRunStopStep,
            updatedAt = updatedAt,
        )
    }

    fun fromEntity(entity: SkillEntity): SkillDefinition {
        val inputsJson = JSONArray(entity.inputSchemaJson)
        val inputs = buildList {
            for (i in 0 until inputsJson.length()) {
                val item = inputsJson.getJSONObject(i)
                add(SkillInput(item.optString("name"), item.optString("type", "String"), item.optBoolean("required", true)))
            }
        }
        val stepsJson = JSONArray(entity.stepsJson)
        val steps = buildList {
            for (i in 0 until stepsJson.length()) {
                val item = stepsJson.getJSONObject(i)
                add(
                    SkillStep(
                        index = item.getInt("index"),
                        action = item.getString("action"),
                        locator = item.optString("locator").takeIf { it.isNotBlank() && it != "null" },
                        paramName = item.optString("paramName").takeIf { it.isNotBlank() && it != "null" },
                        isFinalSubmit = item.optBoolean("isFinalSubmit"),
                    ),
                )
            }
        }
        val outputsJson = JSONArray(entity.outputBindingsJson)
        val outputs = buildList { for (i in 0 until outputsJson.length()) add(outputsJson.getString(i)) }
        return SkillDefinition(
            skillId = entity.skillId,
            version = entity.version,
            name = entity.name,
            appVersionRange = entity.appVersionRange,
            inputs = inputs,
            outputs = outputs,
            steps = steps,
            dryRunStopStep = entity.dryRunStopStep,
            lifecycleState = entity.lifecycleState,
            dryRunPassed = entity.dryRunPassed,
            failStreak = entity.failStreak,
        )
    }
}
