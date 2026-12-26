package com.github.kirer.agent.runtime

object SearchRows {
    val money = Regex("""[¥￥]\s*\d+(?:\.\d+)?|\d+(?:\.\d+)?\s*元""")
    fun card(parts: List<String>, query: String): String? {
        val values = parts.distinct()
        val title = values.singleOrNull { it.contains(query,true) && it.length > query.length } ?: return null
        val amount = money.findAll(values.joinToString(" ").replace(Regex("""(\d)\s+\.\s*(\d)"""), "$1.$2"))
            .map { it.value }.distinct().singleOrNull() ?: return null
        return if (money.containsMatchIn(title)) title else "$title · $amount"
    }

    fun extract(texts: List<String>, query: String, prices: Boolean): List<String> =
        texts.filter { it.length in 3..400 && it != query && it.contains(query,true) && (!prices || money.containsMatchIn(it)) }
            .distinct().take(8)
}
