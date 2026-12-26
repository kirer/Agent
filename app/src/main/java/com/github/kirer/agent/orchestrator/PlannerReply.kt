package com.github.kirer.agent.orchestrator

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

object PlannerReply {
    fun decode(raw: String): JSONObject {
        val text = raw.trim().replace(Regex("^\u0060\u0060\u0060(?:json)?\\s*", RegexOption.IGNORE_CASE), "")
            .removeSuffix("```").trim()
        val reader = JSONTokener(text)
        val result = when (val value = reader.nextValue()) {
            is JSONArray -> JSONObject().put("steps", value)
            is JSONObject -> if (value.has("kind") && !value.has("steps") && !value.has("blocked") && !value.has("answer"))
                JSONObject().put("steps", JSONArray().put(value)) else value
            else -> errorReply()
        }
        require(reader.nextClean() == 0.toChar())
        require(listOf("steps", "answer", "blocked").count { result.has(it) } == 1)
        if (result.has("blocked")) require(result.opt("blocked") is String && result.getString("blocked").isNotBlank())
        val steps = result.optJSONArray("steps") ?: return result
        require(steps.length() in 1..6)
        for (i in 0 until steps.length()) {
            val step = steps.getJSONObject(i)
            val kind = (step.opt("kind") as? String)?.trim()?.uppercase() ?: errorReply()
            step.put("kind", kind)
            for (key in listOf("app","tool","args","after")) if (step.isNull(key)) step.remove(key)
            if (!step.has("title")) step.put("title", when (kind) {
                "THINK" -> "分析整理"
                "LOOKUP" -> "查询资料"
                else -> errorReply()
            })
        }
        return result
    }

    private fun errorReply(): Nothing = throw IllegalArgumentException("reply")
}
