# M2 交接

## 当前状态

- 阶段：M2 完成。
- 分支：`main`。
- 下一阶段：M3 高安全通知闭环。
- 远端：仍未配置。
- 最近实现提交：`ae318ce`，`feat: add M2 single-session core and persistence`。

## 已完成并验证

- 单会话 Compose 时间线、输入框、四类 SessionItem 渲染。
- Room 版本 1 六张表、schema 导出和数据库查询验证。
- 确定性斜杠指令 `/tasks`、`/doctor`、`/cancel` 和占位控制卡。
- 假网关闭环：`CHECKPOINTED` -> `SUCCEEDED`。
- 强制停止后检查点持久化，继续任务完成。
- 单活动任务拦截和 `/cancel`。
- `RUNNING` 恢复路径出现 `TASK_RECOVERING` 并完成。
- 步骤预算超限进入 `WAITING_USER` 和 `BUDGET_EXCEEDED`。
- 11 项单元测试、Debug 构建和 Release 构建通过。

## 未验证或未实现

- 真实模型网络调用和 Keystore 凭据只在后续阶段做。
- `/approvals`、`/skills`、`/memory`、`/profiles`、`/export` 是占位卡。
- `pending_approvals` 表没有审批业务逻辑。
- 审批、通知回复、GUI 执行、并发多任务、Skill 和记忆未实现。
- Android 15 和 HyperOS 专项未验证。

## 当前设备

- 设备上已安装 M2 Debug APK，数据库包含 `M2 checkpoint test` 为 `SUCCEEDED`，`cancel test` 为 `WAITING_USER`（预算测试后的状态）。
- 设备原有无障碍和通知监听设置已恢复。M2 `/doctor` 显示通知监听未授权。
- USB安装 仍开启。

## 下一步

1. 创建 `docs/phases/M3-notification-approval/` 需求、设计、实现、验收和交接文档。
2. 实现 NotificationDriver（RemoteInput 探测和回复）、PolicyEngine、风险分级和注入门禁。
3. 实现 ApprovalManager 规范化审批哈希、一次性消费、过期和派发前 TOCTOU。
4. 实现 `APPROVAL_CARD`、`RECONCILE_CARD` 和不支持 RemoteInput 时的草稿降级。
5. M3 的 RemoteInput 测试需要重新启用探针通知监听或实现正式 NotificationListenerService，注意 MIUI 的授权和重绑定行为。

## 复现命令

```powershell
$env:GRADLE_OPTS='-Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=7890 -Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=7890'
.\scripts\verify.ps1
adb shell run-as com.github.kirer.agent cat databases/agent.db > $env:TEMP\agent.db
```
