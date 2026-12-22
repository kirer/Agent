# ADR-0009 通知审批与派发边界

- 状态：已接受
- 日期：2026-12-22
- 阶段：M3

## 背景

M3 要让通知回复成为第一个有外部副作用的闭环。系统通知正文是不可信输入，RemoteInput 发送不可撤销。审批、哈希和派发前复核必须在代码中完成，不能靠模型或提示词。

## 决定

- `AgentNotificationListenerService` 在主 manifest 注册，用户需在系统通知监听设置中授权。`NotificationDriver` 只读取活动通知的内存摘要，不把正文写入数据库。
- `PolicyEngine` 对 `NOTIFICATION_REPLY` 固定返回 `REQUIRE_APPROVAL` 和 `EXTERNAL_LOW`，模型不能改变决策。
- 审批指纹包含通知 key、包名、动作索引、动作标题和 RemoteInput resultKey；规范化哈希包含包名、动作类型、目标指纹、排序规范化字段、附件哈希和策略版本。
- 只有 `ApprovalSource.UI_CARD` 能批准。`ApprovalManager.approve` 拒绝来自 `MODEL` 或 `SYSTEM` 的批准来源。
- 批准消费一次性审批，并在真正调用 `actionIntent.send` 前重新读取通知。通知不存在或指纹变化时 `ABORTED`，显示 `RECONCILE_CARD`，不调用发送。
- 发送成功后状态固定为 `DISPATCHED_UNKNOWN`，不自动重放。用户需要点击“已发送”或“未发送”完成核对。
- 无 RemoteInput 的通知生成 `DRAFT_CARD`，显示草稿和“打开目标 App”按钮。
- 数据库版本 2 增加 `action_executions`；M2 数据在迁移后保留。

## 后果

- M4 必须复用同一个派发前复核和 `DISPATCHED_UNKNOWN` 不重放规则。
- 真实第三方 App 的 RemoteInput 回复语义仍需单独验证；M3 只验证本地测试通知接收器。
- 审批卡按钮后的业务逻辑全部在 `ApprovalManager` 和 `NotificationDriver`，UI 只做事件转发。
