# M5 实现记录

## 完成内容

- 数据库版本 3：新增 `memories` 和 `job_traces`，`MIGRATION_2_3` 保留版本 2 数据。
- `MemoryLayer`、`MemoryEntity`、`JobTraceEntity`、`MemoryDao`、`JobTraceDao` 和仓库方法。
- `scheduler/ResourceLockManager.kt`：`ResourceLockManager`、`DependencyScheduler`。
- `memory/ContextAssembler.kt`：主会话无轨迹，runtime context 只含本 jobId 轨迹。
- `RuntimeManager` 允许多个活动任务，每步获取/释放 `GUI_FOREGROUND`，写 `job_traces`。
- `SessionActionDispatcher` 增加模糊 `取消`/`cancel` 选择卡、`SelectOption` 和 `/memory add|forget`。
- `ControlCardPayload` 增加选择项；`SingleSessionScreen` 渲染 `SELECTION_CARD` 按钮。
- 新增 5 项单元测试，总数 26。

## 文件

- `app/src/main/java/com/github/kirer/agent/domain/MemoryLayer.kt`
- `app/src/main/java/com/github/kirer/agent/scheduler/ResourceLockManager.kt`
- `app/src/main/java/com/github/kirer/agent/memory/ContextAssembler.kt`
- `app/src/main/java/com/github/kirer/agent/data/local/Entities.kt`、`Daos.kt`、`Converters.kt`、`AgentDatabase.kt`
- `app/src/main/java/com/github/kirer/agent/runtime/RuntimeManager.kt`
- `app/src/main/java/com/github/kirer/agent/dispatcher/SessionActionDispatcher.kt`
- `app/src/main/java/com/github/kirer/agent/data/SessionPayloads.kt`
- `app/src/main/java/com/github/kirer/agent/ui/session/SingleSessionScreen.kt`、`SessionViewModel.kt`

## 实施步骤

1. 写 M5 需求/设计。
2. 升数据库到版本 3。在 M3 设备数据上安装 M5 APK：`user_version=3`，`memories` 和 `job_traces` 出现，旧任务保留。
3. 输入 `task one` 创建第二个活动任务。`cancel` 产生 `SELECTION_CARD`，显示两个选项，数据库中任务未变化。
4. 点击 `取消：task one`，只将 `task one` 改为 `CANCELLED`，`cancel test` 保持 `WAITING_USER`。
5. `/memory add note1` 写入 `memories`，`/memory` 显示 `4c4affaa · SEMANTIC · user · note1`，`/memory forget 4` 删除成功。
6. `job_traces` 有一条 `MODEL_RESPONSE` 摘要，`ContextAssemblerTest` 证明主会话不含轨迹。
7. 运行 26 项单元测试、Debug 和 Release 构建均通过。

## 已知边界

- 任务步骤仍由 `Mutex` 串行，不是并行执行。
- `EchoWindowTracker` 的 USER_INTERVENTION 还未接到 `PAUSED_BY_USER` 状态；`ResourceLockManager.releaseWaitingLocks` 可支持该集成。
- `sensitive` 记忆的 Keystore 加密尚未实现。
- `/memory forget` 用 ID 前缀匹配，输入错误或空 ID 时提示未找到。
