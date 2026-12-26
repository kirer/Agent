package com.github.kirer.agent.orchestrator

import org.json.JSONObject
import org.json.JSONArray

data class Section(val type: String, val title: String, val rows: List<List<String>>)

data class Conclusion(val text: String, val facts: List<Pair<String, String>>, val sections: List<Section>) {
    companion object {
        fun local(plan: Plan, outcomes: List<Outcome>): String {
            val count = outcomes.count { it.ok }
            val rows = JSONArray().put(JSONArray(listOf("子任务", "状态", "摘录或原因")))
            outcomes.forEachIndexed { i, item ->
                val excerpt = item.text.substringAfter('\n').lineSequence().map { it.trim() }
                    .filter { it.length >= 8 }.take(3).joinToString(" ").ifBlank { item.text }
                rows.put(JSONArray(listOf(plan.steps[i].title, if (item.ok) "完成" else "未完成", excerpt.take(180))))
            }
            val source = JSONObject().put("type", "table").put("title", "执行结果").put("rows", rows)
            return JSONObject().put("conclusion", "完成 $count/${outcomes.size} 个子任务。模型未能汇总，以下为实际摘录。")
                .put("sections", JSONArray().put(source)).toString()
        }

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
            val blocks = json.optJSONArray("sections")
            val sections = (0 until minOf(blocks?.length() ?: 0, 5)).mapNotNull { i ->
                val block = blocks?.optJSONObject(i) ?: return@mapNotNull null
                val kind = block.optString("type")
                val width = when (kind) {
                    "checklist", "list", "steps" -> 1
                    "bars" -> 2
                    "table" -> 4
                    else -> return@mapNotNull null
                }
                val data = block.optJSONArray("rows") ?: return@mapNotNull null
                val items = (0 until minOf(data.length(), 10)).mapNotNull row@{ j ->
                    val cells = data.optJSONArray(j) ?: return@row null
                    if (cells.length() !in 1..width) return@row null
                    val values = (0 until cells.length()).map { k ->
                        val value = cells.opt(k)
                        if (value !is String && value !is Number) return@row null
                        value.toString().trim().take(200)
                    }
                    if (values.any { it.isBlank() }) return@row null
                    if (kind == "bars" && (values.size != 2 || values.last().toDoubleOrNull()
                            ?.let { it.isFinite() && it >= 0 } != true)) return@row null
                    values
                }
                if (items.isEmpty() || (kind == "table" && (items.size < 2 || items.first().size < 2 ||
                        items.any { it.size != items.first().size }))) return@mapNotNull null
                Section(kind, (block.opt("title") as? String).orEmpty().take(48), items)
            }
            Conclusion(text, facts, sections)
        }.getOrNull()
    }
}
