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

    fun relevant(goal: String, notes: List<String>): List<String> {
        val keys = goal.lowercase().windowed(2).filter { it.none(Char::isWhitespace) }.toSet()
        return notes.distinct().map { note ->
            note to (keys.count { it in note.lowercase() } + if (note.startsWith("偏好")) 1 else 0)
        }.filter { it.second > 0 }.sortedByDescending { it.second }.take(4).map { it.first.take(160) }
    }
}
