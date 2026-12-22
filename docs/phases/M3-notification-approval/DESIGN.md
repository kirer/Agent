# M3 通知闭环与审批设计

## 数据形状

新增 `action_executions`：

```kotlin
enum class DispatchState { PREPARED, DISPATCHED_UNKNOWN, CONFIRMED, FAILED, ABORTED }
enum class ReconcileStatus { NONE, PENDING, CONFIRMED_SENT, CONFIRMED_NOT_SENT }

data class ActionExecutionEntity(
    val actionId: String,
    val jobId: String,
    val idempotencyKey: String,
    val riskLevel: RiskLevel,
    val actionType: String,
    val dispatchState: DispatchState,
    val packageName: String?,
    val notificationKey: String?,
    val actionIndex: Int?,
    val canonicalFieldsJson: String,
    val attachmentHashesJson: String,
    val approvalId: String?,
    val precheckFingerprint: String?,
    val reconcileStatus: ReconcileStatus,
    val resultDetail: String?,
    val createdAt: Long,
    val updatedAt: Long,
)
```

数据库版本升到 2，迁移增加表。`pending_approvals` 继续复用版本 1 字段。

## 审批规范化

`CanonicalApprovalPayload` 包含 `packageName`、`actionType`、`targetFingerprint`、`fields: Map<String, String>`、`attachmentHashes: List<String>`、`policyVersion`。

规范化步骤：

1. 所有文本做 NFC。
2. 折叠空白并 trim。
3. 字段按 key 字典序排序。
4. 附件哈希按字典序排序。
5. 按固定顺序拼接后用 SHA-256 得 `canonicalPayloadHash`。

`targetFingerprint` 是通知 key、包名、动作索引、动作标题和 RemoteInput result key 的规范化 SHA-256。

## 风险和策略

`RiskLevel`：`READ`、`LOCAL_WRITE`、`EXTERNAL_LOW`、`FINANCIAL`、`DESTRUCTIVE`、`SECURITY`。

`PolicyEngine.evaluate(actionType)`：

- 通知回复：`REQUIRE_APPROVAL`，风险 `EXTERNAL_LOW`。
- 读取通知摘要：`ALLOW`。
- 支付、转账、登录和验证码：`REQUIRE_TAKEOVER`。
- 删除类：`REQUIRE_APPROVAL`。
- 未知动作：`DENY`。

`ApprovalSource` 只有 `UI_CARD` 能创建有效批准。其他来源被拒绝。

## 审批流

1. `/notifications` 读取 `NotificationDriver.listReplyable()`，写入 `INLINE_CONTROL_CARD`，列出索引、包名、标题和 RemoteInput 动作数。
2. `/reply index text` 读取候选，如果无 RemoteInput 生成 `DRAFT_CARD` 并提示手动打开目标 App。否则创建 `ActionExecutionEntity`（`PREPARED`）和 `PendingApprovalEntity`（`PENDING`），写入 `APPROVAL_CARD`。卡中包含审批 ID、通知标题、包名、回复文本、风险等级和过期时间。
3. 用户点击 **批准并发送**：仅此路径调用 `ApprovalManager.approve`，比较当前 payload 的规范化哈希与存储值。过期、已消费或哈希不一致时拒绝，并更新动作。
4. 派发前复核：重新读取通知，计算当前 `targetFingerprint`，与 `precheckFingerprint` 比较。通知缺失或指纹变化时中止，`dispatchState=ABORTED`，写 `RECONCILE_CARD`。
5. 复核通过后调用 `NotificationDriver.dispatchReply`，写入 `DISPATCHED_UNKNOWN`，写 `RECONCILE_CARD`。
6. `RECONCILE_CARD` 的 **已发送** 或 **未发送** 更新 `reconcileStatus` 和最终状态。未确认的 `DISPATCHED_UNKNOWN` 永远不自动重放。
7. 用户点击 **拒绝** 时审批变为拒绝，动作状态 `FAILED`，不发送。

## 通知驱动

`AgentNotificationListenerService` 在主 manifest 注册，用户需在系统通知监听设置中授权。

`NotificationDriver` 读取 `activeNotifications`，按 key 建立候选：

- `key`、`packageName`、`title`、`text`、`actionCount`
- 每个动作的 `title`、`hasRemoteInput`、`resultKey`、`actionIndex`

候选只在内存中，不写入数据库敏感正文。审批字段只保存标题摘要和回复文本。

派发使用 `RemoteInput.addResultsToIntent(action.remoteInputs, intent, bundle)`，然后 `action.actionIntent.send(context, 0, intent)`。需要 `FLAG_MUTABLE` PendingIntent，M1 已验证。

## UI 卡片

`ControlCardPayload` 增加可选 `approvalId`、`reconcileId` 和 `packageName`。`ControlCard` 按 `kind` 渲染：

- `APPROVAL_CARD`：显示内容并渲染 批准并发送 / 拒绝 按钮。
- `RECONCILE_CARD`：渲染 已发送 / 未发送 / 去 App 查看 按钮。
- `DRAFT_CARD`：显示草稿和“打开目标 App”按钮。

按钮回调进入 `SessionViewModel`，通过 `SessionAction.ApproveAction` 等分发到 `ApprovalManager`。模型输出无法直接构造 UI 回调。

## 测试与恢复

- 单元测试覆盖规范化哈希稳定性、字段变化失效、策略风险分级和审批状态规则。
- 真机使用 M1 本地测试通知（RemoteInput）和目标调试接收器验证回复文本收到。
- 删除通知后再批准验证派发前复核中止。
- 迁移测试：在 M2 数据库上启动版本 2，M2 的任务和会话仍在。
