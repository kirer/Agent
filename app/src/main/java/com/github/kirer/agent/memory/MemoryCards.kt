package com.github.kirer.agent.memory

import com.github.kirer.agent.data.local.MemoryEntity

internal fun memoryCardIds(rows: List<MemoryEntity>, keyword: String? = null): List<String> {
    if (keyword == null) return rows.map { it.memoryId }
    return rows.asSequence().filter { keyword in MemoryCrypto.decrypt(it.content) }
        .take(5).map { it.memoryId }.toList()
}

internal fun resolveMemoryCard(ids: List<String>, rows: List<MemoryEntity>): List<String> {
    val current = rows.associateBy { it.memoryId }
    return ids.mapNotNull { current[it] }.map { memory ->
        "${memory.memoryId.take(8)} · ${memory.layer} · ${memory.domain} · ${MemoryCrypto.decrypt(memory.content)}"
    }.ifEmpty { listOf("记忆已遗忘。") }
}
