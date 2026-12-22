# M3 交接

## 当前状态

- 阶段：M3 完成。
- 分支：`main`。
- 下一阶段：M4 前台 GUI Driver 与触控礼让。
- 远端：仍未配置。
- 最近实现提交：`5758d77`，`feat: add M3 notification approval and safety gate`。

## 已完成并验证

- 数据库版本 2 和 `action_executions`，M2 数据迁移保留。
- `AgentNotificationListenerService`、`NotificationDriver`、`PolicyEngine`、`ApprovalManager`。
- `/notifications`、`/reply`、`APPROVAL_CARD`、`RECONCILE_CARD`、`DRAFT_CARD`。
- 批准前无发送，批准后派发前复核通过才调用 RemoteInput；本地接收器收到 `hello`。
- 取消通知后批准触发 `ABORTED` / `NEEDS_RECONCILIATION`，未发送。
- 无 RemoteInput 通知生成草稿并显示打开目标 App 按钮。
- 14 项单元测试、Debug 和 Release 构建通过。

## 未验证或未实现

- 真实第三方 App RemoteInput 回复语义未验证，只用本地 `TestReplyReceiver` 验证调用。
- `FINANCIAL`、`DESTRUCTIVE` 风险只做策略单元测试，没有执行器。
- 非 UI 批准来源、过期和重复批准未逐条真机点击，由 `ApprovalSource` 和 `ApprovalManager` 代码约束。
- 无障碍 GUI 驱动、Echo 过滤、触控礼让、规则包热加载和 VISION 兜底属于 M4。
- Android 15 和 HyperOS 专项未验证。

## 设备状态

- 已恢复原通知监听设置，清除了 M1/M3 测试通知。
- `AgentNotificationListenerService` 和 `ProbeNotificationListenerService` 已从已允许列表中移除。
- 开发者选项 USB安装 仍开启。
- 安装的 Debug APK 是 M3 构建；数据库版本 2；`action_executions` 有 `CONFIRMED` 和 `ABORTED` 两条记录。

## 下一步

1. 创建 `docs/phases/M4-accessibility-driver/` 需求、设计和实现计划。
2. 实现 `AccessibilityDriver` 的 `probe`、`execute`、`inspect`、`verify`、`pauseToCheckpoint`、`cancel`。
3. 实现 `EchoWindowTracker`、可靠 `PAUSED_BY_USER`、前台锁释放、`AdapterRuleBundle` 和规则回滚。
4. 复用 M3 的审批、派发前复核和 `DISPATCHED_UNKNOWN` 规则。

## 复现命令

```powershell
.\scripts\verify.ps1
adb shell cmd notification allow_listener com.github.kirer.agent/com.github.kirer.agent.notification.AgentNotificationListenerService
adb shell am broadcast -n com.github.kirer.agent/.notification.TestNotificationReceiver -a com.github.kirer.agent.action.M3_POST_TEST_NOTIFICATION
```
