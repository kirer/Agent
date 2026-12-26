package com.github.kirer.agent.data.local

import android.content.Context
import com.github.kirer.agent.data.SessionPayloads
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
        MemoryEntity::class,
        JobTraceEntity::class,
        SkillEntity::class,
    ],
    version = 4,
    exportSchema = true,
)
@TypeConverters(AgentTypeConverters::class)
abstract class AgentDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao

    abstract fun taskDao(): TaskDao

    abstract fun modelCallDao(): ModelCallDao

    abstract fun approvalDao(): ApprovalDao

    abstract fun memoryDao(): MemoryDao

    abstract fun jobTraceDao(): JobTraceDao

    abstract fun skillDao(): SkillDao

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

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `memories` (" +
                        "`memory_id` TEXT NOT NULL, " +
                        "`layer` TEXT NOT NULL, " +
                        "`domain` TEXT NOT NULL, " +
                        "`source` TEXT NOT NULL, " +
                        "`content` TEXT NOT NULL, " +
                        "`confidence` REAL NOT NULL, " +
                        "`evidence_count` INTEGER NOT NULL, " +
                        "`expires_at` INTEGER, " +
                        "`sensitive` INTEGER NOT NULL, " +
                        "`created_at` INTEGER NOT NULL, " +
                        "`updated_at` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`memory_id`))",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_memories_layer` ON `memories` (`layer`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_memories_domain` ON `memories` (`domain`)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `job_traces` (" +
                        "`trace_id` TEXT NOT NULL, " +
                        "`job_id` TEXT NOT NULL, " +
                        "`step` INTEGER NOT NULL, " +
                        "`kind` TEXT NOT NULL, " +
                        "`input_summary` TEXT NOT NULL, " +
                        "`output_summary` TEXT NOT NULL, " +
                        "`created_at` INTEGER NOT NULL, " +
                        "`expires_at` INTEGER, " +
                        "PRIMARY KEY(`trace_id`))",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_job_traces_job_id` ON `job_traces` (`job_id`)",
                )
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `skills` (" +
                        "`skill_id` TEXT NOT NULL, " +
                        "`version` INTEGER NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`lifecycle_state` TEXT NOT NULL, " +
                        "`app_version_range` TEXT NOT NULL, " +
                        "`input_schema_json` TEXT NOT NULL, " +
                        "`output_bindings_json` TEXT NOT NULL, " +
                        "`steps_json` TEXT NOT NULL, " +
                        "`dry_run_passed` INTEGER NOT NULL, " +
                        "`fail_streak` INTEGER NOT NULL, " +
                        "`dry_run_stop_step` INTEGER NOT NULL, " +
                        "`updated_at` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`skill_id`, `version`))",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_skills_lifecycle_state` " +
                        "ON `skills` (`lifecycle_state`)",
                )
            }
        }

        // Strip legacy snapshots before the first session observer can read them.
        private val redactLegacySnapshots = object : RoomDatabase.Callback() {
            override fun onOpen(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """UPDATE session_items SET card_payload_json = ?
                       WHERE type = 'USER_MESSAGE' AND
                       lower(replace(card_payload_json, '\/', '/')) LIKE '{"text":"/reply %'""",
                    arrayOf(SessionPayloads.message("请求通知回复")),
                )
                db.execSQL(
                    """UPDATE session_items SET card_payload_json = ?
                       WHERE type = 'INLINE_CONTROL_CARD' AND (
                       instr(card_payload_json, '"kind":"APPROVAL_CARD","title":"审批通知回复"') > 0 OR
                       instr(card_payload_json, '"kind":"NOTIFICATIONS","title":"可回复通知"') > 0 OR
                       instr(card_payload_json, '"kind":"DRAFT_CARD","title":"通知回复草稿"') > 0)""",
                    arrayOf(SessionPayloads.controlCard("NOTICE", "通知", listOf("旧版通知内容已清理，如需回复请重新申请。"))),
                )
                // A legacy approval cannot be verified once its plaintext has been removed.
                val now = System.currentTimeMillis()
                db.execSQL(
                    """UPDATE pending_approvals SET consumed_at = ?
                       WHERE action_type = 'NOTIFICATION_REPLY' AND consumed_at IS NULL
                       AND (expires_at <= ? OR action_id IN (
                           SELECT action_id FROM action_executions
                           WHERE action_type = 'NOTIFICATION_REPLY' AND canonical_fields_json LIKE '{%'
                       ))""",
                    arrayOf(now, now),
                )
                db.execSQL(
                    """UPDATE action_executions SET canonical_fields_json = '{}', notification_key = NULL
                       WHERE action_type = 'NOTIFICATION_REPLY' AND
                       (notification_key IS NOT NULL OR (canonical_fields_json <> '{}' AND (
                           canonical_fields_json LIKE '{%' OR approval_id IN (
                               SELECT approval_id FROM pending_approvals WHERE consumed_at IS NOT NULL
                           )
                       )))""",
                )

                db.execSQL(
                    """UPDATE session_items SET card_payload_json = ?
                       WHERE type = 'INLINE_CONTROL_CARD'
                       AND instr(card_payload_json, '"kind":"MEMORY"') > 0""",
                    arrayOf(SessionPayloads.controlCard("MEMORY_NOTICE", "记忆", listOf("旧版记忆卡片已清理，请重新查看 /memory。"))),
                )
                db.execSQL(
                    """UPDATE session_items SET card_payload_json = ?
                       WHERE type = 'USER_MESSAGE' AND instr(card_payload_json, '{"text":"回忆 ') = 1""",
                    arrayOf(SessionPayloads.message("查询记忆")),
                )
            }
        }

        fun getInstance(context: Context): AgentDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AgentDatabase::class.java,
                    DATABASE_NAME,
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).addCallback(redactLegacySnapshots).build().also { instance = it }
            }
        }
    }
}
