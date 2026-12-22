package com.github.kirer.agent.data.local

import androidx.room.TypeConverter
import com.github.kirer.agent.domain.TaskStatus
import com.github.kirer.agent.model.ModelTier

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
}
