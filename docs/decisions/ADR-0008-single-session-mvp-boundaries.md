# ADR-0008 单会话 MVP 的数据与运行时边界

- 状态：已接受
- 日期：2026-12-22
- 阶段：M2

## 背景

M2 需要证明单会话、Room 持久化、任务检查点、模型网关边界和确定性分发可以形成闭环。后续阶段会在同一数据模型上增加审批、通知、GUI 和 Skill。

## 决定

- Room 数据库 `agent.db` 版本 1，包含 `session_items`、`tasks`、`task_events`、`task_checkpoints`、`pending_approvals` 和 `model_calls`。schema 导出到 `app/schemas/`。
- 使用 `AgentApplication` 和 `AppContainer` 做手动依赖装配，不引入 Hilt 或 Koin。
- `SessionItemEntity` 使用 `type` 和 `payloadJson` 表示四类条目。任务卡主键固定为 `task-card-<jobId>`，同任务再次写入时保留原 `sequence`。
- `RuntimeManager` 用 `Mutex` 串行化任务步骤。一个活动任务存在时，新的自然语言不创建任务。
- 任务首次执行后保存 step=1 的检查点并进入 `CHECKPOINTED`。用户点击“继续任务”执行第二步并进入 `SUCCEEDED`。应用启动时 `RUNNING` 任务进入 `RECOVERING` 后重新执行。
- `ModelGateway` 在 M2 只有 `FakeModelGateway`。真实网络适配、Keystore 凭据和成本模型不进 M2。
- 模型响应进入白名单策略 `RuntimeResponsePolicy`，只接受 `CHECKPOINT` 和 `COMPLETE`。非法响应使任务失败并写 `MODEL_OUTPUT_REJECTED`。
- M1 探针面板不再显示在单会话主界面。调试组件仍存在，但不属于 M2 生产流程。

## 后果

- M3 可以沿用 `pending_approvals` 和 `tasks.status`；需要增加 `pending_approvals` 的查询和审批逻辑。
- 真实网络模型接入要先实现凭据存储与网络适配，再替换网关。
- 所有界面状态来自 Room Flow；外部直接修改数据库只用于测试恢复路径，并需记录。
