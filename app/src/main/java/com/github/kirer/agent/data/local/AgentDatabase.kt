package com.github.kirer.agent.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        SessionItemEntity::class,
        TaskEntity::class,
        TaskEventEntity::class,
        TaskCheckpointEntity::class,
        PendingApprovalEntity::class,
        ActionExecutionEntity::class,
        ModelCallEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
@TypeConverters(AgentTypeConverters::class)
abstract class AgentDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao

    abstract fun taskDao(): TaskDao

    abstract fun modelCallDao(): ModelCallDao

    abstract fun approvalDao(): ApprovalDao

    companion object {
        private const val DATABASE_NAME = "agent.db"

        @Volatile
        private var instance: AgentDatabase? = null

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `action_executions` (" +
                        "`action_id` TEXT NOT NULL, " +
                        "`job_id` TEXT NOT NULL, " +
                        "`idempotency_key` TEXT NOT NULL, " +
                        "`risk_level` TEXT NOT NULL, " +
                        "`action_type` TEXT NOT NULL, " +
                        "`dispatch_state` TEXT NOT NULL, " +
                        "`package_name` TEXT, " +
                        "`notification_key` TEXT, " +
                        "`action_index` INTEGER, " +
                        "`canonical_fields_json` TEXT NOT NULL, " +
                        "`attachment_hashes_json` TEXT NOT NULL, " +
                        "`approval_id` TEXT, " +
                        "`precheck_fingerprint` TEXT, " +
                        "`reconcile_status` TEXT NOT NULL, " +
                        "`result_detail` TEXT, " +
                        "`created_at` INTEGER NOT NULL, " +
                        "`updated_at` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`action_id`))",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_action_executions_job_id` " +
                        "ON `action_executions` (`job_id`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_action_executions_approval_id` " +
                        "ON `action_executions` (`approval_id`)",
                )
            }
        }

        fun getInstance(context: Context): AgentDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AgentDatabase::class.java,
                    DATABASE_NAME,
                ).addMigrations(MIGRATION_1_2).build().also { instance = it }
            }
        }
    }
}
