package com.github.kirer.agent.domain

import org.json.JSONObject

data class TaskBudget(
    val maxSteps: Int = 2,
    val maxInputTokens: Int = 8_000,
    val maxOutputTokens: Int = 2_000,
) {
    fun toJson(): String = JSONObject()
        .put("maxSteps", maxSteps)
        .put("maxInputTokens", maxInputTokens)
        .put("maxOutputTokens", maxOutputTokens)
        .toString()

    companion object {
        fun fromJson(raw: String?): TaskBudget {
            if (raw.isNullOrBlank()) return TaskBudget()
            return runCatching {
                val json = JSONObject(raw)
                TaskBudget(
                    maxSteps = json.optInt("maxSteps", 2).coerceAtLeast(1),
                    maxInputTokens = json.optInt("maxInputTokens", 8_000).coerceAtLeast(1),
                    maxOutputTokens = json.optInt("maxOutputTokens", 2_000).coerceAtLeast(1),
                )
            }.getOrDefault(TaskBudget())
        }
    }
}
