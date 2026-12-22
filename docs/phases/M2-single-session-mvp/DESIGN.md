# M2 单会话内核设计

## 数据形状

### 会话条目

```kotlin
enum class SessionItemType { USER_MESSAGE, ASSISTANT_MESSAGE, TASK_CARD, INLINE_CONTROL_CARD }

data class SessionItemEntity(
    val itemId: String,
    val sessionId: String,
    val sequence: Long,
    val type: SessionItemType,
    val jobId: String?,
    val payloadJson: String,
    val updatedAt: Long,
)
```

`itemId` 是主键。用户消息和助手消息使用 UUID。任务卡使用 `task-card-<jobId>`，同任务再次写入时保留原 `sequence`。控制卡使用 UUID。

### 任务

```kotlin
enum class TaskStatus {
    QUEUED, RUNNING, WAITING_RESOURCE, WAITING_USER, PAUSED_BY_USER,
    CHECKPOINTED, RECOVERING, NEEDS_RECONCILIATION, SUCCEEDED, FAILED, CANCELLED,
}

data class TaskEntity(
    val jobId: String,
    val title: String,
    val goal: String,
    val status: TaskStatus,
    val priority: Int,
    val idempotencyKey: String,
    val budgetJson: String,
    val resultSummary: String?,
    val createdAt: Long,
    val updatedAt: Long,
)
```

M2 不使用父子任务和依赖，后续阶段再加字段和迁移。`TaskEventEntity`、`TaskCheckpointEntity`、`PendingApprovalEntity` 和 `ModelCallEntity` 按方案第 8 节建立最小字段。

## 数据库

- `AgentDatabase` 版本 1，导出 schema 到 `app/schemas/`。
- DAO 按 `SessionDao`、`TaskDao`、`ModelCallDao` 分开。
- 仓库层使用 `withTransaction` 组合时间线、任务状态和事件。
- M2 不做破坏性迁移。未来结构变化增加版本和迁移测试。

## 依赖装配

- `AgentApplication` 持有 `AppContainer`。
- `AppContainer` 创建数据库、`AgentRepository`、`ModelGateway` 和 `RuntimeManager`。
- 不引入额外 DI 框架，避免 M2 增加构建复杂度。
- `SessionViewModel` 观察会话 Flow，处理输入和卡片按钮。

## 确定性分发

`SessionActionDispatcher` 的输入是 `SessionAction`：

- `SubmitText(text)`：空文本忽略；斜杠文本走 `SlashCommandParser`；其他文本走自然语言。
- `ContinueTask(jobId)`：请求运行时从检查点继续。

斜杠指令白名单为 `/tasks`、`/approvals`、`/skills`、`/memory`、`/profiles`、`/doctor`、`/export`、`/cancel`。未知指令返回助手消息，不调用模型。

## 模型网关

`ModelGateway.complete(request)` 是唯一模型入口。

`ModelRequest` 包含 `jobId`、`tier`、`systemPrompt`、`trustedUserContext`、`untrustedObservations`、`toolSchemas`、`responseSchema`、`budget`、`piiPolicy`、`step` 和 `checkpointSummary`。M2 不发送真实网络请求。

`FakeModelGateway` 使用 `step` 决定结果：

- `step == 0` 返回 `{"action":"CHECKPOINT","summary":"..."}`。
- `step > 0` 返回 `{"action":"COMPLETE","summary":"..."}`。

网关返回内容先经过 `SchemaValidator`。只有 `action` 为 `CHECKPOINT` 或 `COMPLETE` 才进入运行时。其他动作进入 `FAILED`，并写 `MODEL_OUTPUT_REJECTED` 事件。

## 任务运行时

`RuntimeManager` 持有 `Mutex`，保证同一时刻只运行一个任务。

1. 新建任务写入 `QUEUED` 和 `TASK_CREATED`，更新任务卡。
2. 运行任务：写 `RUNNING` 和 `TASK_STARTED`。
3. 读取最新检查点；没有则 `step=0`。
4. 检查步骤预算；超限写 `WAITING_USER` 和 `BUDGET_EXCEEDED`。
5. 脱敏任务目标后调用 `ModelGateway`，记录 `model_calls`。
6. 校验响应。`CHECKPOINT` 保存检查点、写 `CHECKPOINTED`、更新卡片并显示继续按钮；`COMPLETE` 写 `SUCCEEDED`、更新卡片并追加助手消息。
7. 应用启动时把 `RUNNING` 任务标记为 `RECOVERING` 后重新执行。`CHECKPOINTED` 任务等待用户点击继续。

## 脱敏和预算

`PiiRedactor` 在出端前替换验证码、密码、身份证号、银行卡号和常见令牌。返回是否发生替换。

`TaskBudget` 默认最大步骤为 2。`TokenBudget` 用于请求描述；M2 主要执行步骤预算，Token 上限和成本上限在真实模型接入时启用。

## 界面

`SingleSessionScreen` 使用 `LazyColumn` 渲染时间线，底部是输入框和发送按钮。卡片根据 `payloadJson` 渲染：

- 用户和助手消息显示文本。
- 任务卡显示状态、摘要和按需的“继续任务”按钮。
- 控制卡显示标题和若干行文本。

M1 探针面板不再出现在主界面。探针代码和调试组件保留用于诊断，但不再占据单会话流。

## 已知边界

- 真实模型端点和 Keystore 凭据在后续阶段接入，M2 只验证假网关和网关边界。
- 审批、通知、GUI 执行、并发多任务和 Skill 仍为占位或未实现。
- `job_traces` 隔离和四层记忆在 M5 实现。
