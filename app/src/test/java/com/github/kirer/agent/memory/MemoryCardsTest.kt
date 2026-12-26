package com.github.kirer.agent.memory

import com.github.kirer.agent.domain.MemoryLayer
import com.github.kirer.agent.data.local.MemoryEntity
import com.github.kirer.agent.data.SessionPayloads
import org.junit.Assert.*
import org.junit.Test

class MemoryCardsTest {
    private val row = MemoryEntity("12345678-abcd", MemoryLayer.SEMANTIC, "user", "user",
        "private fixture", 1.0, 1, sensitive = true, createdAt = 1, updatedAt = 1)

    @Test fun listingStoresOnlyIds() = checkCard(null)
    @Test fun recallStoresOnlyIds() = checkCard("fixture")

    private fun checkCard(keyword: String?) {
        val lines = memoryCardIds(listOf(row), keyword)
        val json = SessionPayloads.controlCard("MEMORY_REFS", "记忆", lines)
        assertFalse(json.contains(row.content))
        val ids = SessionPayloads.parseControlCard(json)!!.lines
        assertEquals(listOf(row.memoryId), ids)
        assertTrue(resolveMemoryCard(ids, listOf(row)).single().contains(row.content))
        val replacement = row.copy(memoryId = "12345678-other")
        assertEquals(listOf("记忆已遗忘。"), resolveMemoryCard(ids, listOf(replacement)))
    }
}
