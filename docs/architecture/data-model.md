# 数据模型基线

Room 是唯一事实来源。表结构在 M2 起逐步落地，每增加或修改表都需要迁移和测试。以下字段是方案约束，不是最终 SQL。

## 会话

| 表 | 用途 | 关键字段 | 约束 |
| --- | --- | --- | --- |
| `session_items` | 唯一会话时间线 | `item_id`、`session_id`、`sequence`、`type`、`job_id`、`card_payload_json`、`updated_at` | `session_id` 固定 `main`；`sequence` 单调递增；一个 `job_id` 只有一张 `TASK_CARD`，原地更新 |
| `active_focus` | 最近活跃或待决卡片栈 | `card_id`、`job_id`、`reply_to_card_id`、`updated_at` | 显式引用优先；引用失效时清除 |

## 任务与审计

| 表 | 用途 | 关键字段 | 约束 |
| --- | --- | --- | --- |
| `tasks` | 任务状态 | `job_id`、`parent_job_id`、`depends_on_job_id`、`profile_id`、`status`、`priority`、`idempotency_key`、`budget_json`、`result_summary` | `idempotency_key` 唯一；状态迁移必须写事件 |
| `task_events` | 不可变状态和审计事件 | `sequence`、`job_id`、`event_type`、`payload_json`、`created_at` | 只追加；先写库再推送 Flow |
| `job_traces` | 任务执行轨迹 | `trace_id`、`job_id`、`step`、`tool`、`input_summary`、`output_summary`、`screenshot_ref`、`echo_record`、`created_at` | 按任务隔离；主会话不读取原文；支持 TTL 清理 |
| `task_checkpoints` | 可恢复步骤快照 | `checkpoint_id`、`job_id`、`step`、`state_json`、`created_at` | 只有安全检查点可以自动恢复 |
| `action_executions` | 外部动作执行记录 | `action_id`、`job_id`、`idempotency_key`、`risk_level`、`dispatch_state`、`approval_id`、`precheck_fingerprint`、`reconcile_status` | 副作用动作先记录再派发；未知状态不得重放 |
| `model_calls` | 模型调用账本 | `call_id`、`job_id`、`tier`、`model_id`、`input_tokens`、`output_tokens`、`latency_ms`、`estimated_cost`、`redacted` | 不保存密钥和未脱敏敏感正文 |

## 审批

| 表 | 用途 | 关键字段 | 约束 |
| --- | --- | --- | --- |
| `pending_approvals` | 待处理审批 | `approval_id`、`job_id`、`action_id`、`package_name`、`action_type`、`target_fingerprint`、`canonical_payload_hash`、`attachment_hashes`、`policy_version`、`expires_at`、`consumed_at` | 一次性消费；任一受保护字段变化使旧审批失效；过期不可使用 |

规范化输入包含 `packageName`、`actionType`、`targetFingerprint`、按字典序排列的规范字段、`attachmentHashes` 和 `policyVersion`。文本先 NFC 规范化并去除无意义空白，再计算 SHA-256。

## 设备与能力

| 表 | 用途 | 关键字段 | 约束 |
| --- | --- | --- | --- |
| `app_capabilities` | 目标 App 能力记录 | `package_name`、`version_name`、`version_code`、`rule_bundle_version`、`supported_version_range`、`available_drivers`、`remote_input_supported`、`last_device_verification`、`failure_reason` | 规则过期或版本不匹配时降级 |

## Skill

| 表 | 用途 | 关键字段 | 约束 |
| --- | --- | --- | --- |
| `skills` | 参数化技能 | `skill_id`、`version`、`lifecycle_state`、`app_version_range`、`input_schema_json`、`output_bindings_json`、`steps_json`、`dry_run_passed`、`fail_streak` | 有副作用技能必须通过试跑；版本超出范围自动停用 |

## 记忆

| 表 | 用途 | 关键字段 | 约束 |
| --- | --- | --- | --- |
| `memories` | 四层记忆 | `memory_id`、`layer`、`domain`、`source`、`content`、`confidence`、`evidence_count`、`expires_at` | 敏感字段使用 Keystore 密钥加密；可被用户遗忘和按域关闭 |

## 持久化规则

- 所有状态变化通过仓库写事务完成。UI 只观察 Flow。
- 先写 `task_events` 和必要状态，再发出界面更新。进程被杀后从数据库恢复。
- 不把 `job_traces` 原文拼接进主会话上下文。
- 审批、派发、恢复和 Skill 生命周期都要有可回放的审计记录。
- 数据库迁移必须有升级测试。未经验证的破坏性迁移禁止合入。
