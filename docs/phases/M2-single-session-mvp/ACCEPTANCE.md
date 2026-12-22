# M2 验收记录

验证日期：2026-12-22
设备：Xiaomi 2201123C，Android 13，SDK 33，MIUI 14，构建号 `V14.0.22.12.5.DEV`

## 自动检查

```powershell
$env:GRADLE_OPTS='-Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=7890 -Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=7890'
.\scripts\verify.ps1
.\gradlew.bat assembleRelease
```

- `verify.ps1` 退出码 0，`BUILD SUCCESSFUL`。
- 单元测试 11 项通过，失败 0，错误 0，跳过 0。
- 新增测试覆盖 PII 脱敏、Schema 校验、SlashCommandParser、TaskStatus、FakeModelGateway 和 RuntimeResponsePolicy。
- `lintDebug` 通过，无新增 lint 错误。
- Debug APK 和 Release 构建通过。
- Room schema 已生成：`app/schemas/com.github.kirer.agent.data.local.AgentDatabase/1.json`。

## 真机闭环

1. 输入 `M2 checkpoint test`：出现 USER_MESSAGE、TASK_CARD `CHECKPOINTED` 和“继续任务”按钮。
2. 强制停止并重新打开：相同任务卡、检查点和继续按钮仍在。
3. 点击继续任务：TASK_CARD 原地变为 `SUCCEEDED`，摘要为 `任务已完成（假网关）`，并追加助手消息。
4. `run-as` 拉取数据库并查询：
   - 检查点状态：`session_items=4`、`task_events=3`、`task_checkpoints=1`、`model_calls=1`。
   - 完成后：`session_items=5`、`task_events=5`、`task_checkpoints=1`、`model_calls=2`。
5. `/tasks` 显示 `M2 checkpoint test · SUCCEEDED · 任务已完成（假网关）`。
6. `/doctor` 显示设备、系统无障碍、通知监听、Shizuku、最近能力探测、VirtualDisplay 冻结和 Android 15 未验证。
7. 创建 `cancel test` 后输入 `second task`：显示“当前已有活动任务：cancel test...”，没有创建第二个任务。`/cancel` 后任务变为 `CANCELLED`。
8. seed `RUNNING` 后冷启动：出现 `TASK_RECOVERING` 事件并完成任务。
9. 对 `cancel test` 设置 `maxSteps=1` 并冷启动恢复：出现 `BUDGET_EXCEEDED`，任务为 `WAITING_USER`，界面显示“预算已达上限”。

## 需求验收

| 需求 | 结论 | 证据 |
| --- | --- | --- |
| M2-F-01 单会话时间线 | PASS | `m2-checkpoint.png`、`m2-complete.png` |
| M2-F-02 自然语言创建任务 | PASS | 真机流程 |
| M2-F-03 单活动任务拦截 | PASS | `ui-flow.txt` 第 7 项 |
| M2-F-04 斜杠指令确定性解析 | PASS | `SlashCommandParserTest` |
| M2-F-05 `/tasks` 和 `/cancel` | PASS | `ui-flow.txt`、`db-final.txt` |
| M2-F-06 `/doctor` 设备体检 | PASS | `m2-doctor.png` |
| M2-F-07 五个占位控制卡 | PASS by code，未逐个真机点击 | `SessionActionDispatcher` |
| M2-F-08 任务卡原地更新 | PASS | 一个 `TASK_CARD` 从 CHECKPOINTED 更新为 SUCCEEDED |
| M2-F-09 检查点与继续按钮 | PASS | `m2-checkpoint.png` |
| M2-F-10 继续后完成 | PASS | `m2-complete.png`、`db-complete.txt` |
| M2-F-11 `model_calls` 账本 | PASS | `db-complete.txt`：2 条调用，含 token 和延迟 |
| M2-F-12 PII 脱敏 | PASS | `PiiRedactorTest`；真实任务为无 PII 文本，redacted=false |
| M2-F-13 响应 Schema 和白名单 | PASS | `SchemaValidatorTest`、`RuntimeResponsePolicyTest` |
| M2-F-14 步骤预算熔断 | PASS | `db-budget.txt`、`WAITING_USER` 和 `BUDGET_EXCEEDED` |
| M2-F-15 重启持久化和 RUNNING 恢复 | PASS | `m2-after-restart.png`、`db-recovery.txt` |
| M2-N-01 Room 为事实来源 | PASS | UI 观察 Flow，`run-as` 数据库证据 |
| M2-N-02 事务写入 | PASS | 仓库使用 `withTransaction` |
| M2-N-03 单会话主界面 | PASS | 截图 |
| M2-N-04 不提交密钥和日志正文 | PASS | 无网络，无密钥，报告不含真实用户正文 |
| M2-N-05 构建、lint、真机 | PASS | 本文件 |
| M2-N-06 schema 导出和版本 1 | PASS | schema 文件 |

## 未验证或未实现

- 真实模型网络调用、Keystore 凭据和成本上限未实现。
- 审批、通知、GUI 执行、并发任务、Skill、记忆、导出仍未实现。
- `/approvals`、`/skills`、`/memory`、`/profiles`、`/export` 未逐个真机点击。
- `redacted=true` 的真实任务未单独走 UI，只由单元测试覆盖。
- Android 15 和 HyperOS 专项仍未验证。

## 证据

- [m2-start.png](evidence/m2-start.png)
- [m2-checkpoint.png](evidence/m2-checkpoint.png)
- [m2-after-restart.png](evidence/m2-after-restart.png)
- [m2-complete.png](evidence/m2-complete.png)
- [m2-doctor.png](evidence/m2-doctor.png)
- [m2-recovery.png](evidence/m2-recovery.png)
- [db-checkpoint.txt](evidence/db-checkpoint.txt)
- [db-complete.txt](evidence/db-complete.txt)
- [db-final.txt](evidence/db-final.txt)
- [db-recovery.txt](evidence/db-recovery.txt)
- [db-budget.txt](evidence/db-budget.txt)
- [ui-flow.txt](evidence/ui-flow.txt)
- [build.txt](evidence/build.txt)
