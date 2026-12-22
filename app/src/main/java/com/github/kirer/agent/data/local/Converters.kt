package com.github.kirer.agent.data.local

import androidx.room.TypeConverter
import com.github.kirer.agent.domain.TaskStatus
import com.github.kirer.agent.domain.MemoryLayer
import com.github.kirer.agent.model.ModelTier
import com.github.kirer.agent.policy.DispatchState
import com.github.kirer.agent.policy.ReconcileStatus
import com.github.kirer.agent.policy.RiskLevel
import com.github.kirer.agent.skill.SkillLifecycleState

class AgentTypeConverters {
    @TypeConverter
    fun fromSessionItemType(value: SessionItemType): String = value.name

    @TypeConverter
    fun toSessionItemType(value: String): SessionItemType = SessionItemType.valueOf(value)

    @TypeConverter
    fun fromTaskStatus(value: TaskStatus): String = value.name

    @TypeConverter
    fun toTaskStatus(value: String): TaskStatus = TaskStatus.valueOf(value)

    @TypeConverter
    fun fromModelTier(value: ModelTier): String = value.name

    @TypeConverter
    fun toModelTier(value: String): ModelTier = ModelTier.valueOf(value)

    @TypeConverter
    fun fromRiskLevel(value: RiskLevel): String = value.name

    @TypeConverter
    fun toRiskLevel(value: String): RiskLevel = RiskLevel.valueOf(value)

    @TypeConverter
    fun fromDispatchState(value: DispatchState): String = value.name

    @TypeConverter
    fun toDispatchState(value: String): DispatchState = DispatchState.valueOf(value)

    @TypeConverter
    fun fromReconcileStatus(value: ReconcileStatus): String = value.name

    @TypeConverter
    fun toReconcileStatus(value: String): ReconcileStatus = ReconcileStatus.valueOf(value)

    @TypeConverter
    fun fromMemoryLayer(value: MemoryLayer): String = value.name

    @TypeConverter
    fun toMemoryLayer(value: String): MemoryLayer = MemoryLayer.valueOf(value)

    @TypeConverter
    fun fromSkillLifecycleState(value: SkillLifecycleState): String = value.name

    @TypeConverter
    fun toSkillLifecycleState(value: String): SkillLifecycleState = SkillLifecycleState.valueOf(value)
}
