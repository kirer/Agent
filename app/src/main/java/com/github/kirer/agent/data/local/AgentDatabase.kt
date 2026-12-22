package com.github.kirer.agent.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        SessionItemEntity::class,
        TaskEntity::class,
        TaskEventEntity::class,
        TaskCheckpointEntity::class,
        PendingApprovalEntity::class,
        ModelCallEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(AgentTypeConverters::class)
abstract class AgentDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao

    abstract fun taskDao(): TaskDao

    abstract fun modelCallDao(): ModelCallDao

    companion object {
        private const val DATABASE_NAME = "agent.db"

        @Volatile
        private var instance: AgentDatabase? = null

        fun getInstance(context: Context): AgentDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AgentDatabase::class.java,
                    DATABASE_NAME,
                ).build().also { instance = it }
            }
        }
    }
}
