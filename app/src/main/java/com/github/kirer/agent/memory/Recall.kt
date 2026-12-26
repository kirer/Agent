package com.github.kirer.agent.memory

import com.github.kirer.agent.data.local.MemoryEntity

object Recall {
    internal fun preference(note: MemoryEntity, autoRecall: Boolean, now: Long): String? {
        if (note.sensitive || (note.expiresAt ?: Long.MAX_VALUE) <= now) return null
        return when (note.source) {
            "user" -> MemoryCrypto.decrypt(note.content)
            "auto" -> if (autoRecall) MemoryCrypto.decrypt(note.content).takeIf(PreferenceLearner::allowed) else null
            else -> null
        }
    }

    private val globalStyle = Regex(
        """(?:我?喜欢|请)?(?:用?(?:中文|英文)(?:回答|回复)?|(?:简短|简洁|短|详细|分点)(?:回答|回复)|(?:回答|回复)(?:简短|简洁|详细)(?:一些|一点)?)"""
    )
    private val topicWords = Regex("""[一-鿿]{2,}|[a-z]{2,}""")
    private val genericWords = Regex("""偏好|喜欢|回答|回复|推荐|希望|习惯|常用|简短|简洁|详细|分点|\b(?:prefer|like|please|recommend|the|to|for|and|my|is|in)\b""")

    private fun topics(text: String): Set<String> =
        topicWords.findAll(genericWords.replace(text.lowercase(), " ")).flatMap { match ->
            val word = match.value
            if (word.first() in 'a'..'z') listOf(word) else word.windowed(2)
        }.toSet()

    fun relevant(goal: String, notes: List<String>): List<String> {
        val keys = goal.lowercase().windowed(2).filter { it.none(Char::isWhitespace) }.toSet()
        val goalTopics = topics(goal)
        return notes.distinct().map { note ->
            val score = if (note.startsWith("偏好")) {
                val body = note.removePrefix("偏好").trimStart('：', ':', ' ').trimEnd('。', ' ')
                if (globalStyle.matches(body)) 1 else topics(body).count { it in goalTopics }
            } else {
                val normalized = note.lowercase()
                keys.count { it in normalized }
            }
            note to score
        }.filter { it.second > 0 }.sortedByDescending { it.second }.take(4).map { it.first.take(160) }
    }
}
