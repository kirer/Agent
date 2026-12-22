# M2 单会话内核 MVP 需求

## 目标

在严格单会话界面内完成最小任务闭环：用户输入或斜杠指令进入唯一时间线，创建单个任务，保存检查点，继续任务并完成，状态和卡片持久化到 Room。

## 范围

包含：

- 唯一 `SingleSessionScreen` 和固定 `sessionId = "main"` 的 Room 时间线。
- `USER_MESSAGE`、`ASSISTANT_MESSAGE`、`TASK_CARD`、`INLINE_CONTROL_CARD` 四类条目。
- 输入框和确定性斜杠指令。
- `/tasks`、`/approvals`、`/skills`、`/memory`、`/profiles`、`/doctor`、`/export`、`/cancel`。
- `/doctor` 展示当前设备状态和 M1 已知限制。
- Room 表：`session_items`、`tasks`、`task_events`、`task_checkpoints`、`pending_approvals`、`model_calls`。
- `SessionActionDispatcher` 处理卡片按钮和斜杠指令。
- 单任务运行时，保存检查点后进入 `CHECKPOINTED`，用户点击继续后完成。
- `ModelGateway` 接口、假网关、PII 脱敏、响应 Schema 校验、步骤预算和 `model_calls` 记录。
- 模型输出只能产生白名单动作，不能直接调用 Driver 或执行外部副作用。
- 重启后保留时间线、任务和检查点；`RUNNING` 任务进入恢复流程。

不包含：

- 真实网络模型调用和 Keystore 凭据管理。M2 只验证网关边界和假网关。
- 真实通知回复、审批卡片、无障碍 GUI 执行、并发多任务和 Skill 引擎。
- `/approvals`、`/skills`、`/memory`、`/profiles`、`/export` 的完整业务实现，它们先返回确定性占位卡。

## 功能需求

| ID | 需求 |
| --- | --- |
| M2-F-01 | 唯一界面显示按 `sequence` 排序的 `main` 会话时间线 |
| M2-F-02 | 输入自然语言时写入用户消息；空闲时创建任务并显示 `TASK_CARD` |
| M2-F-03 | 存在活动任务时不创建第二个任务，提示先继续或取消 |
| M2-F-04 | 斜杠指令由 `SlashCommandParser` 确定性解析，不调用模型 |
| M2-F-05 | `/tasks` 展示任务列表；`/cancel` 取消当前活动任务 |
| M2-F-06 | `/doctor` 展示设备、无障碍、通知监听、Shizuku 和未验证项 |
| M2-F-07 | `/approvals`、`/skills`、`/memory`、`/profiles`、`/export` 返回占位控制卡 |
| M2-F-08 | `TASK_CARD` 原地更新，一个任务只有一张卡 |
| M2-F-09 | 任务首次执行保存检查点并进入 `CHECKPOINTED`，卡片提供“继续任务” |
| M2-F-10 | 点击继续后从检查点恢复，调用假网关并完成，状态变为 `SUCCEEDED` |
| M2-F-11 | 每次模型调用记录模型、Token、延迟和是否脱敏到 `model_calls` |
| M2-F-12 | 云端请求前脱敏验证码、密码、身份证、银行卡和令牌 |
| M2-F-13 | 模型响应必须是合法 JSON，动作必须在白名单中；非法响应被拒绝 |
| M2-F-14 | 超过步骤预算时任务挂起并显示预算提示，不继续调用模型 |
| M2-F-15 | 应用重启后时间线、任务和检查点保留；`RUNNING` 任务恢复处理 |

## 非功能需求

| ID | 需求 |
| --- | --- |
| M2-N-01 | 所有状态写入 Room，UI 只观察 Flow |
| M2-N-02 | 时间线写入和任务事件写入使用事务，避免半状态 |
| M2-N-03 | 探针面板不再占据 M2 主界面，生产流程保持单会话 |
| M2-N-04 | 不提交 API Key、用户正文到日志或真实网络请求 |
| M2-N-05 | 保持 M0/M1 的构建、lint 和真机安装验证方式 |
| M2-N-06 | 数据库导出 schema，版本 1 的初始迁移策略可复现 |

## 验收条件

- `verify.ps1` 通过，新增单元测试通过。
- 在小米 12 上安装并完成一次自然语言任务：用户消息、任务卡、检查点、继续按钮、完成状态都可见。
- 强制停止后重新打开，检查点任务仍存在，点击继续可以完成。
- `/tasks`、`/doctor` 和 `/cancel` 产生确定性卡片或状态变化。
- 数据库文件可通过 `run-as` 拉取，表中有对应 session、task、event、checkpoint 和 model_call 记录。
- 恶意或非法模型响应被策略拒绝，没有外部副作用。
- 记录未实现的真实模型网络调用、通知和 GUI 能力。
