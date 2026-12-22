package com.github.kirer.agent.skill

import com.github.kirer.agent.data.AgentRepository

class SkillStore(private val repository: AgentRepository) {
    suspend fun save(skill: SkillDefinition) {
        repository.upsertSkill(SkillCodec.toEntity(skill))
    }

    suspend fun get(skillId: String, version: Int): SkillDefinition? {
        return repository.getSkill(skillId, version)?.let(SkillCodec::fromEntity)
    }

    suspend fun getLatest(skillId: String): SkillDefinition? {
        return repository.getLatestSkill(skillId)?.let(SkillCodec::fromEntity)
    }

    suspend fun list(): List<SkillDefinition> = repository.getSkills().map(SkillCodec::fromEntity)

    suspend fun approve(skillId: String, version: Int): SkillDefinition? {
        val current = get(skillId, version) ?: return null
        if (current.lifecycleState != SkillLifecycleState.USER_APPROVAL || getLatest(skillId)?.version != version || !current.dryRunPassed) return null
        val updated = current.copy(lifecycleState = SkillLifecycleState.ACTIVE)
        save(updated)
        repository.closeSkillCard(skillId, version, "已启用 · ${current.name}")
        return updated
    }

    suspend fun reject(skillId: String, version: Int): SkillDefinition? {
        val current = get(skillId, version) ?: return null
        if (current.lifecycleState != SkillLifecycleState.USER_APPROVAL || getLatest(skillId)?.version != version || !current.dryRunPassed) return null
        val updated = current.copy(lifecycleState = SkillLifecycleState.DRAFT)
        save(updated)
        repository.closeSkillCard(skillId, version, "已拒绝 · ${current.name}")
        return updated
    }
}
