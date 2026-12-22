# M3 验收记录

验证日期：2026-12-22
设备：Xiaomi 2201123C，Android 13，SDK 33，MIUI 14，构建号 `V14.0.22.12.5.DEV`

## 自动检查

```powershell
.\scripts\verify.ps1
.\gradlew.bat assembleRelease
```

- `verify.ps1` 退出码 0，`BUILD SUCCESSFUL`。
- 单元测试 14 项通过，失败 0，错误 0，跳过 0。
- 新增 `PolicyEngineTest` 和 `ApprovalCanonicalizerTest`，`SlashCommandParserTest` 增加 `/notifications`、`/reply`。
- `lintDebug` 通过，Debug 和 Release 构建成功。
- Room schema 版本 2 已生成：`app/schemas/com.github.kirer.agent.data.local.AgentDatabase/2.json`。

## 真机验证

1. 在 M2 数据库上安装 M3 APK：`user_version=2`，`session_items` 和 `tasks` 保留。
2. 启用 `AgentNotificationListenerService` 后，`/notifications` 显示 `0. com.github.kirer.agent · Agent M1 测试通知 · 动作 1 · RemoteInput 回复`。
3. `/reply 0 hello` 显示 `APPROVAL_CARD`，数据库 `pending_approvals` 为未消费，`action_executions` 为 `PREPARED` / `NONE`。
4. 点击 **批准并发送**：`files/m3-reply-received.txt` 内容为 `hello`；状态 `DISPATCHED_UNKNOWN` / `PENDING`；界面显示 `RECONCILE_CARD`。
5. 点击 **已发送**：状态 `CONFIRMED` / `CONFIRMED_SENT`。
6. TOCTOU：创建第二个审批后取消通知，再点击批准并发送。显示“派发前复核未通过，已中止：目标通知已不存在”，状态 `ABORTED` / `NEEDS_RECONCILIATION`；`m3-reply-received.txt` 在取消前删除，批准后不存在，未调用发送。
7. 无 RemoteInput 的纯文本动作通知：`/notifications` 列出“无 RemoteInput”，`/reply 0 fallback` 显示 `DRAFT_CARD` 和“打开目标 App”。
8. 测试后恢复设备原通知监听设置，清除测试通知。`device-settings.txt` 记录 `restoredMatch=True`。

## 需求验收

| 需求 | 结论 | 证据 |
| --- | --- | --- |
| M3-F-01 生产通知监听服务 | PASS | 设备启用后 `/notifications` 能读取候选 |
| M3-F-02 NotificationDriver 候选和 RemoteInput | PASS | `ui-flow.txt`、`db-approval.txt` |
| M3-F-03 `/notifications` | PASS | `ui-flow.txt` 第 1 项 |
| M3-F-04 `/reply` 生成审批和任务 | PASS | `m3-approval.png`、`db-approval.txt` |
| M3-F-05 规范化哈希字段 | PASS | `ApprovalCanonicalizerTest` |
| M3-F-06 字段变化旧审批失效 | PASS | `ApprovalCanonicalizerTest` |
| M3-F-07 只有 UI 卡片可批准 | PASS by code path + UI 实测；非 UI 来源未实机调用 | `ApprovalManager.approve` |
| M3-F-08 一次性消费和过期 | PASS by code path；`consumed_at` 在批准后写入 | `db-confirmed.txt` |
| M3-F-09 派发前 TOCTOU 中止 | PASS | `m3-toctou.png`、`db-toctou-aborted.txt` |
| M3-F-10 批准后 RemoteInput 发送进入 DISPATCHED_UNKNOWN | PASS | `reply-received.txt`、`db-dispatched.txt` |
| M3-F-11 RECONCILE_CARD 已发送/未发送 | PASS | `m3-reconcile.png`、`db-confirmed.txt` |
| M3-F-12 无 RemoteInput 草稿降级 | PASS | `m3-draft.png`、`ui-flow.txt` |
| M3-F-13 风险分级策略 | PASS | `PolicyEngineTest` |
| M3-F-14 action_executions 和 pending_approvals | PASS | `db-approval.txt`、`db-dispatched.txt` |
| M3-N-01 数据库版本 2 迁移 | PASS | `db-migration.txt` |
| M3-N-02 不记录正文全文和凭据 | PASS | DB 字段只含固定测试标题和回复文本 |
| M3-N-03 批准前不调用发送 | PASS | 批准前无回复文件；批准后才出现 `hello` |
| M3-N-04 模型输出不是批准来源 | PASS | `ApprovalSource` 和 `ApprovalManager` 代码 |
| M3-N-05 构建、单元测试、Debug 和 Release | PASS | `build.txt` |

## 未验证或未实现

- 真实第三方 App 的 RemoteInput 回复语义未验证，本地接收器只证明调用路径。
- `FINANCIAL`、`DESTRUCTIVE` 等风险没有执行器。
- 非 UI 来源的批准、过期和重复批准没有逐个真机点击，由代码和单元级约束覆盖。
- 无障碍 GUI 和触控礼让属于 M4，未实现。

## 证据

- [m3-approval.png](evidence/m3-approval.png)
- [m3-reconcile.png](evidence/m3-reconcile.png)
- [m3-toctou.png](evidence/m3-toctou.png)
- [m3-draft.png](evidence/m3-draft.png)
- [reply-received.txt](evidence/reply-received.txt)
- [db-approval.txt](evidence/db-approval.txt)
- [db-dispatched.txt](evidence/db-dispatched.txt)
- [db-confirmed.txt](evidence/db-confirmed.txt)
- [db-toctou-aborted.txt](evidence/db-toctou-aborted.txt)
- [db-migration.txt](evidence/db-migration.txt)
- [ui-flow.txt](evidence/ui-flow.txt)
- [device-settings.txt](evidence/device-settings.txt)
- [build.txt](evidence/build.txt)
