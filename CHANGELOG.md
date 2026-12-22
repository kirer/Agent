# Changelog

## M6 参数化 Skill 与诊断生态

- 数据库版本 4，新增 `skills` 表。
- `SkillValidator`、`SkillRunner`、`SkillDistiller`、`SkillHealing`、`SkillLifecyclePolicy`。
- `/skills demo` 创建演示 Skill，DRY_RUN 停在最终提交前，`SKILL_CARD` 批准后 ACTIVE。
- `/export` 写脱敏诊断 JSON，只有计数和状态摘要。
- VirtualDisplay 生产路线保持冻结。
- 31 项单元测试通过，Debug 和 Release 构建通过。

## M5 并发调度、上下文隔离与记忆

- 数据库版本 3：`memories` 和 `job_traces`。
- 允许多个活动任务，`取消`/`cancel` 在多个活动任务时显示 `SELECTION_CARD`。
- `ResourceLockManager`、`DependencyScheduler` 和运行时 GUI_FOREGROUND 获取释放。
- `ContextAssembler` 主会话排除 job_traces，runtime 只看本任务。
- `/memory` 列出、添加和按 ID 前缀遗忘；四层记忆模型。
- 新增 5 项单元测试，总计 26 项。

## M4 前台 GUI Driver 与触控礼让

- 统一 `ExecutionDriver` 契约和 `AccessibilityDriver`。
- 主 manifest 注册 `AgentAccessibilityService`，debug-only `/m4probe` 验证节点读取和文本核验。
- `EchoWindowTracker` 区分 Echo 与用户介入。
- `AdapterRuleBundle`、摘要校验、版本范围和热加载回滚。
- `TakeoverDecider`、`VisionFallbackPolicy` 和 `TAKEOVER_CARD` 文本支持。
- 新增 7 项单元测试，总计 21 项。

## M3 高安全通知闭环

- 数据库版本 2，增加 `action_executions`，迁移保留 M2 数据。
- 生产 `AgentNotificationListenerService`、`NotificationDriver` 和 RemoteInput 回复。
- `PolicyEngine`、`ApprovalManager`、规范化审批哈希和派发前 TOCTOU 复核。
- `APPROVAL_CARD`、`RECONCILE_CARD`、`DRAFT_CARD` 及批准、拒绝、核对按钮。
- `NotificationDriver` 发送后进入 `DISPATCHED_UNKNOWN`，用户确认后 `CONFIRMED`。
- 14 项单元测试、Debug 和 Release 构建通过。

## M2 单会话内核 MVP

- Room 版本 1：`session_items`、`tasks`、`task_events`、`task_checkpoints`、`pending_approvals`、`model_calls`。
- 单会话 Compose 时间线、输入框、任务卡、控制卡和继续任务按钮。
- 确定性斜杠指令 `/tasks`、`/doctor`、`/cancel` 和占位控制卡。
- 假网关 `ModelGateway`、PII 脱敏、Schema 校验、步骤预算和 `model_calls`。
- 检查点保存、强制停止后的检查点持久化、继续任务和 RUNNING 恢复。
- 11 项单元测试通过，Debug 和 Release 构建通过。

## M1 真机能力探针

- 增加 debug-only 能力探针面板、无障碍探针服务、通知监听探针服务和测试通知。
- 在小米 12、Android 13、MIUI 14 上验证无障碍读树、无障碍点击、通知监听和 RemoteInput 元数据。
- 记录 Shizuku 未安装、VirtualDisplay 仅 API 可创建、FLAG_SECURE 阻断截图但不阻断无障碍树、WebView 测试文本可读。
- 增加切后台、息屏和强杀观察脚本，验证 10 秒息屏期间进程存活。
- 修复 RemoteInput 测试通知的可变 PendingIntent 崩溃。
- 恢复设备原有无障碍和通知监听设置。

## M0 工程与协作基线

- 建立 `Agent` 的 Git 仓库、agent 入口、阶段文档、ADR、需求追踪表和决策日志。
- 建立 Kotlin、Compose、Room 的 Android 工程和固定版本目录。
- 加入构建、单元测试、lint、Debug APK 和设备启动验收。
- 记录当前设备能力和未验证的 Android 15、HyperOS 专项项。
