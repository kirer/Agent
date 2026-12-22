# M2 实现记录

## 完成内容

- 新增 Room 数据库 `agent.db` 版本 1 和六张表：`session_items`、`tasks`、`task_events`、`task_checkpoints`、`pending_approvals`、`model_calls`。
- 导出 Room schema 到 `app/schemas/com.github.kirer.agent.data.local.AgentDatabase/1.json`。
- 新增 `AgentApplication`、`AppContainer`、`AgentRepository` 和 DAO。
- 新增 `TaskStatus`、`TaskBudget`、`ModelGateway`、`FakeModelGateway`、`PiiRedactor`、`SchemaValidator`、`RuntimeResponsePolicy`。
- 新增 `SlashCommandParser`、`SessionActionDispatcher`、`DoctorChecker`、`RuntimeManager` 和 `SessionViewModel`。
- 把 `SingleSessionScreen` 改为 Compose 时间线、输入框、消息气泡、任务卡和控制卡。
- M1 探针面板不再出现在主界面；探针代码保留在 debug 组件中。
- 新增 9 项单元测试，使单元测试总数达到 11 项。

## 关键文件

```text
app/src/main/java/com/github/kirer/agent/
├── AgentApplication.kt
├── data/AgentRepository.kt
├── data/SessionPayloads.kt
├── data/local/AgentDatabase.kt
├── data/local/Converters.kt
├── data/local/Daos.kt
├── data/local/Entities.kt
├── diagnostics/DoctorChecker.kt
├── dispatcher/SessionActionDispatcher.kt
├── domain/TaskBudget.kt
├── domain/TaskStatus.kt
├── model/ModelGateway.kt
├── model/ModelSupport.kt
├── orchestrator/SlashCommandParser.kt
├── runtime/RuntimeManager.kt
├── runtime/RuntimeResponsePolicy.kt
└── ui/session/SessionViewModel.kt
```

## 实施步骤

1. 先写 M2 需求和设计文档，再定义数据形状和 Room schema。
2. 建立实体、转换器、DAO、数据库和仓库。首次构建生成 schema，无迁移，因为版本 1 是初始版本。
3. 建立手动依赖装配和 `SessionViewModel`，界面接 Room Flow。
4. 实现模型网关边界和策略白名单，新增单元测试。
5. 安装 Debug APK，输入英文任务 `M2 checkpoint test`，显示 `CHECKPOINTED` 和继续任务按钮。
6. 强制停止并重启后，时间线、任务卡和检查点仍在。点击继续，任务变为 `SUCCEEDED`。
7. 通过 `run-as` 拉取数据库并用 Python sqlite3 检查表记录，evidence 保留。
8. 发送 `/tasks`、`/doctor`、`/cancel`；验证单活动任务拦截和第二任务不创建。
9. 把持久化任务状态改为 `RUNNING` 后重新打开，验证 app 启动恢复，出现 `TASK_RECOVERING` 并完成。
10. 把 `cancel test` 的预算设为 `maxSteps=1` 并恢复执行，验证 `BUDGET_EXCEEDED` 和 `WAITING_USER`。
11. 运行 `verify.ps1` 和 `assembleRelease`，均成功。

## 已知边界

- 真实网络模型没有接入。`FakeModelGateway` 的模型 ID 是 `fake/m2-runtime`。
- `/approvals`、`/skills`、`/memory`、`/profiles`、`/export` 只返回占位控制卡。
- `pending_approvals` 表已建但没有审批业务逻辑。
- 输入中文在自动化脚本中用英文文本测试；界面本身支持任意 Unicode 文本。
- 外部修改数据库只用于验证恢复和预算分支，属于测试手段，不是生产流程。
