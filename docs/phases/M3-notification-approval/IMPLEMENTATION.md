# M3 实现记录

## 完成内容

- 新增 `policy` 包：`RiskLevel`、`PolicyDecision`、`DispatchState`、`ReconcileStatus`、`ApprovalSource`、`PolicyEngine`、`ApprovalCanonicalizer`、`ApprovalManager`。
- 新增 `notification` 包：`AgentNotificationListenerService`、`NotificationDriver`、`NotificationModels`、`TestReplyReceiver`、`TestNotificationReceiver`。
- 数据库版本升到 2，新增 `action_executions` 表和 `ApprovalDao`，加入 `MIGRATION_1_2`。
- `AgentRepository` 增加审批和动作执行读写。
- `SessionActionDispatcher` 增加 `/notifications`、`/reply <index> <text>`、批准、拒绝和核对动作。
- `SessionViewModel` 增加 approve、reject、resolveReconciliation。
- `SessionPayloads.ControlCardPayload` 增加 `approvalId`、`reconcileId`、`packageName`。
- `SingleSessionScreen` 的 `ControlCard` 渲染 `APPROVAL_CARD`、`RECONCILE_CARD`、`DRAFT_CARD` 按钮。
- 修改 M1 测试通知的 PendingIntent 指向本地 `TestReplyReceiver`，用于验证 RemoteInput 回复文本。
- 增加 3 项 M3 单元测试，总测试数 14。

## 关键文件

```text
app/src/main/java/com/github/kirer/agent/
├── policy/PolicyModels.kt
├── policy/PolicyEngine.kt
├── policy/ApprovalCanonicalizer.kt
├── policy/ApprovalManager.kt
├── notification/NotificationModels.kt
├── notification/AgentNotificationListenerService.kt
├── notification/NotificationDriver.kt
├── notification/TestReplyReceiver.kt
├── notification/TestNotificationReceiver.kt
├── data/local/Entities.kt
├── data/local/Converters.kt
├── data/local/Daos.kt
├── data/local/AgentDatabase.kt
├── dispatcher/SessionActionDispatcher.kt
└── ui/session/SingleSessionScreen.kt
```

## 实施步骤

1. 先写 M3 需求与设计，再实现数据结构、策略和通知驱动。
2. 把数据库升到版本 2。用 M2 真实设备数据库安装 M3 APK，首次启动无崩溃，`PRAGMA user_version=2`，`tasks` 和 `session_items` 数据保留。
3. 首次编译失败：`appendControlCard` 转调 `SessionPayloads.controlCard` 时未转发新增可选参数。给仓库方法补上 `approvalId`、`reconcileId`、`packageName` 参数后构建通过。
4. 启用 `AgentNotificationListenerService`，使用调试广播发布 M1 测试通知。用 `/notifications` 看到候选 `0. com.github.kirer.agent · Agent M1 测试通知 · 动作 1 · RemoteInput 回复`。
5. `/reply 0 hello` 生成 `APPROVAL_CARD` 和数据库 `PENDING` / `PREPARED` 记录。
6. 点击批准并发送：审批一次性消费，派发前复核通过，RemoteInput 回复被 `TestReplyReceiver` 接收为 `hello`，状态 `DISPATCHED_UNKNOWN`，显示 `RECONCILE_CARD`。点击已发送后 `CONFIRMED` / `CONFIRMED_SENT`。
7. TOCTOU：创建审批后取消通知，再点击批准并发送。派发前复核发现通知不存在，`ABORTED` / `NEEDS_RECONCILIATION`，回复文件不存在，未调用发送。
8. 无 RemoteInput 的纯文本动作通知通过 `/notifications` 列出并 `/reply 0 fallback` 生成 `DRAFT_CARD` 和打开目标 App 按钮。
9. 恢复设备原通知监听设置，清除测试通知。14 项单元测试、Debug 和 Release 构建通过。

## 已知边界

- 真实第三方 App 的 RemoteInput 语义未验证；M3 的设备证据来自本地 TestReplyReceiver。
- `FINANCIAL`、`DESTRUCTIVE` 风险只做了策略单元测试，没有执行实现。
- `ApprovalManager` 的 `ApprovalSource` 限制和过期逻辑由代码路径保证，非 UI 来源未做真机调用。
- 通知候选摘要只按包名和标题列出，不把正文写入数据库。
