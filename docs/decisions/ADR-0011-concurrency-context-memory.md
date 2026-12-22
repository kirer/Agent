# ADR-0011 并发调度、轨迹隔离与记忆

- 状态：已接受
- 日期：2026-12-22
- 阶段：M5

## 背景

M2 曾限制只有一个活动任务。M5 需要多个挂起任务的存在、模糊指令选择、资源锁、轨迹隔离和 `/memory` 管理。

## 决定

- 数据库版本 3 新增 `memories` 和 `job_traces`，从版本 2 迁移保留全部旧数据。
- `RuntimeManager.startNewTask` 不再阻断已有活动任务，因此可以存在多个 CHECKPOINTED/WAITING 任务。步骤执行仍由 `Mutex` 串行，M5 的并发是任务级等待与选择，不是并行执行。
- 模糊文本 `取消` 或 `cancel` 在活动任务数大于等于 2 时生成 `SELECTION_CARD`，不执行任何动作。用户点击选项后按 jobId 取消选定任务。活动任务数为 1 时直接取消。
- `ResourceLockManager` 实现 `GUI_FOREGROUND`、`NOTIFICATION_REPLY:` 等资源锁、等待队列和 `releaseWaitingLocks`；运行时在每步获取和释放 `GUI_FOREGROUND`。`DependencyScheduler.readyDependents` 只返回依赖完成且状态为 `WAITING_RESOURCE` 的任务。
- `job_traces` 只写摘要型 MODEL_RESPONSE 记录，TTL 24 小时，`deleteExpiredJobTraces` 在新建任务前清理；`ContextAssembler` 的 main context 不接受轨迹，runtime context 只包含本 jobId 的轨迹。
- 四层记忆使用 `WORKING`、`EPISODIC`、`SEMANTIC`、`PROFILE` 枚举。`/memory` 支持列出、`add <content>` 和 `forget <id prefix>`；`sensitive` 字段已预留但 Keystore 加密尚未实现。

## 后果

- 早期 M2 的“一个活动任务”行为已被 M5 的选择卡替代。
- 并发步骤仍串行，真正的并发 Driver 调度留待未来阶段。
- Echo 用户介入还没有接到 `PAUSED_BY_USER` 状态；`ResourceLockManager.releaseWaitingLocks` 已可供该集成使用。
