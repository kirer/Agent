# M3 高安全通知闭环需求

## 目标

在单会话内核上实现首个外部副作用闭环：发现带 RemoteInput 的通知，生成审批卡，用户点击批准后做派发前二次校验并发送回复，发送后进入待核对状态，支持 `RECONCILE_CARD` 确认。

## 范围

包含：

- 生产注册的 `AgentNotificationListenerService` 和 `NotificationDriver`。
- 活动通知的候选摘要、RemoteInput 动作识别和回复文本准备。
- `PolicyEngine` 风险分级和确定性策略：通知回复必须走真人卡片审批。
- 规范化审批哈希、一次性消费、过期和字段变化失效。
- 派发前二次校验：目标通知消失或指纹变化时立即中止。
- `APPROVAL_CARD` 的批准和拒绝按钮。
- `RECONCILE_CARD` 的已发送和未发送确认。
- 不支持 RemoteInput 时生成草稿并提示手动打开目标 App。
- `action_executions` 表和相关的恢复状态字段。
- `/notifications` 列出可回复候选；`/reply <index> <text>` 创建审批请求。

不包含：

- 第三方 App 的专门适配。
- 真实模型决策或自动选择回复。
- 无障碍 GUI 和通知栏操作。
- 多任务并发和 Skill。

## 功能需求

| ID | 需求 |
| --- | --- |
| M3-F-01 | 生产通知监听服务能够连接并统计活动通知 |
| M3-F-02 | `NotificationDriver` 返回通知候选、包名、动作数和 RemoteInput 能力 |
| M3-F-03 | `/notifications` 显示可回复候选列表，不展示敏感正文到报告 |
| M3-F-04 | `/reply <index> <text>` 生成 `APPROVAL_CARD` 和 `pending_approvals` 记录 |
| M3-F-05 | 规范化哈希包含包名、动作类型、目标指纹、排序规范化字段、附件哈希和策略版本 |
| M3-F-06 | 正文、目标、附件或策略版本任一变化旧审批哈希失效 |
| M3-F-07 | 批准只能来自卡片按钮路径，模型或文本不能提供有效批准 |
| M3-F-08 | 审批一次性消费，过期不可用 |
| M3-F-09 | 派发前重新读取通知并比较指纹，缺失或变化立即中止并显示 `RECONCILE_CARD` |
| M3-F-10 | 审批通过且复核通过后调用 RemoteInput 发送；成功派发进入 `DISPATCHED_UNKNOWN` |
| M3-F-11 | `RECONCILE_CARD` 支持已发送和未发送确认并更新 `action_executions` |
| M3-F-12 | 通知没有 RemoteInput 时生成草稿并给出手动打开目标 App 的降级提示 |
| M3-F-13 | 风险分级为 `EXTERNAL_LOW` 的通知回复必须审批，`READ` 不需审批，`FINANCIAL` 等转人工接管 |
| M3-F-14 | 所有派发和审批状态写入 `action_executions` 和 `pending_approvals` |

## 非功能需求

| ID | 需求 |
| --- | --- |
| M3-N-01 | 数据库版本 2 使用增量迁移，不丢失 M2 数据 |
| M3-N-02 | 审批日志不记录正文全文和凭据 |
| M3-N-03 | 不在批准前调用 `action.actionIntent.send` |
| M3-N-04 | 不把模型输出作为审批来源 |
| M3-N-05 | 构建、单元测试、Debug 和 Release 构建继续通过 |

## 验收条件

- `verify.ps1` 通过并新增策略、哈希和审批状态单元测试。
- 在小米 12 上启用通知监听后，`/notifications` 能识别本地带 RemoteInput 的测试通知。
- `/reply 0 <text>` 显示 `APPROVAL_CARD`，数据库有 `PENDING` 审批和 `PREPARED` 动作。
- 点击批准后执行派发前复核并发送，状态为 `DISPATCHED_UNKNOWN`，显示 `RECONCILE_CARD`。
- 本地测试接收器能确认收到 RemoteInput 回复文本，或明确记录发送未验证。
- 删除通知后批准时派发前复核中止，不调用发送，并显示 `RECONCILE_CARD`。
- 审批哈希变化测试证明旧审批失效。
- 迁移后 M2 的 `tasks`、`session_items` 和检查点数据仍在。
