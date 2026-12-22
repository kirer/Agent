package com.github.kirer.agent.orchestrator

import org.json.JSONObject

data class Conclusion(val text: String, val facts: List<Pair<String, String>>) {
    companion object {
        fun parse(raw: String): Conclusion? = runCatching {
            val json = JSONObject(raw)
            val text = (json.get("conclusion") as String).trim().take(1600)
            require(text.isNotEmpty())
            val rows = json.optJSONArray("facts")
            val facts = (0 until minOf(6, rows?.length() ?: 0)).mapNotNull { i ->
                val row = rows?.optJSONObject(i) ?: return@mapNotNull null
                val label = (row.opt("label") as? String)?.trim()?.take(24).orEmpty()
                val value = (row.opt("value") as? String)?.trim()?.take(160).orEmpty()
                if (label.isBlank() || value.isBlank()) null else label to value
            }
            Conclusion(text, facts)
        }.getOrNull()
    }
}
