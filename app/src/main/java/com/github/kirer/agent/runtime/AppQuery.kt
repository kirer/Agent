package com.github.kirer.agent.runtime

data class AppQuery(val app: String, val term: String, val prices: Boolean) {
    companion object {
        const val PDD = "com.xunmeng.pinduoduo"
        val sources = mapOf("拼多多" to PDD, "淘宝" to "淘宝", "京东" to "京东")
        private val pattern = Regex("""^(?:请)?(?:帮我)?(?:去|在|用|打开)?(拼多多|淘宝|京东)(?:里|上)?(?:搜索|搜|查询|查)(?:一下)?\s*([\p{L}\p{N} .-]{1,64}?)(?:的)?(价格|多少钱|报价)?[。？！!?]?$""")
        fun parse(text: String): AppQuery? {
            val m = pattern.matchEntire(text.trim()) ?: return null
            val term = m.groupValues[2].trim()
            if (term.isBlank() || Regex("并|然后|对比|再帮|下单|购买|付款|取消|不要").containsMatchIn(term)) return null
            return AppQuery(sources.getValue(m.groupValues[1]),term,m.groupValues[3].isNotEmpty())
        }
    }
}
