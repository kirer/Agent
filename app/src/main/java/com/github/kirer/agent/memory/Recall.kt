package com.github.kirer.agent.memory

object Recall {
    fun relevant(goal: String, notes: List<String>): List<String> {
        val keys = goal.lowercase().windowed(2).filter { it.none(Char::isWhitespace) }.toSet()
        return notes.distinct().map { note ->
            note to (keys.count { it in note.lowercase() } + if (note.startsWith("偏好")) 1 else 0)
        }.filter { it.second > 0 }.sortedByDescending { it.second }.take(4).map { it.first.take(160) }
    }
}
