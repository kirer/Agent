# 状态机基线

本文固定状态名称和关键迁移。实现时可以增加原因字段，不得静默增加绕过门禁的迁移。

## 任务状态

```text
QUEUED
  -> RUNNING
RUNNING
  -> WAITING_RESOURCE
  -> WAITING_USER
  -> PAUSED_BY_USER
  -> CHECKPOINTED
  -> RECOVERING
  -> NEEDS_RECONCILIATION
  -> SUCCEEDED
  -> FAILED
  -> CANCELLED
```

终态为 `SUCCEEDED`、`FAILED`、`CANCELLED`。等待态包括 `WAITING_RESOURCE`、`WAITING_USER`、`PAUSED_BY_USER`、`NEEDS_RECONCILIATION`、`CHECKPOINTED`。进入等待态时立即释放 `GUI_FOREGROUND` 和 `NOTIFICATION_REPLY` 锁。

恢复顺序：应用重启后读取非终态任务和 `DISPATCHED_UNKNOWN` 的动作，调用 `verify` 核对真实外部状态。确认成功则推进，确认未发生则从安全检查点继续，无法确认则进入 `NEEDS_RECONCILIATION` 并显示 `RECONCILE_CARD`。

## 动作派发状态

```text
PREPARED -> DISPATCHED_UNKNOWN -> CONFIRMED
                              -> FAILED
```

`PREPARED` 在动作落库后生成。执行前必须有有效的审批或策略豁免。进入 `DISPATCHED_UNKNOWN` 表示动作可能已经产生外部副作用但尚未核对。`CONFIRMED` 和 `FAILED` 必须来自 Driver 的验证或用户核对。未知状态不得再次派发。

## 审批状态

| 状态 | 含义 | 允许操作 |
| --- | --- | --- |
| `PENDING` | 等待用户点击确认卡片 | 查看、批准、拒绝、过期 |
| `CONSUMED` | 已被一次 UI 动作消费 | 只能用于绑定的动作 |
| `EXPIRED` | 超过 `expires_at` | 不可使用 |
| `INVALIDATED` | 字段、附件、策略或目标变化 | 不可使用，需要重新审批 |
| `REJECTED` | 用户拒绝 | 不可使用 |

审批哈希和 UI 动作必须绑定。模型输出、文本消息和通知不能生成有效审批。

## 风险等级

| 等级 | 示例 | 默认处理 |
| --- | --- | --- |
| `READ` | 读取已授权通知或页面 | 敏感正文上云前检查隐私开关 |
| `LOCAL_WRITE` | 草稿、本地笔记、Skill 草稿 | 本地策略允许 |
| `EXTERNAL_LOW` | 发送普通消息或邮件 | 逐次卡片确认 |
| `FINANCIAL` | 下单、转账、支付 | 准备到待支付页，最终支付人工接管 |
| `DESTRUCTIVE` | 删除消息、邮件或数据 | 二次确认卡片 |
| `SECURITY` | 登录、验证码、2FA、账号安全修改 | 强制人工接管，屏蔽日志和截图 |

## Skill 生命周期

```text
TRACE_CAPTURED -> DISTILLING -> DRAFT -> STATIC_VALIDATION
  -> DRY_RUN_TEST -> USER_APPROVAL -> ACTIVE -> MONITORING
MONITORING -> NEEDS_HEAL
MONITORING -> SUSPENDED
```

有副作用的 Skill 在试跑时必须停在最终提交步骤之前。自愈只能生成新的定位器候选，不能改变任务目标或降低风险等级。副作用步骤变更后重新经过策略和审批。

## 锁与唤醒

- 资源：`GUI_FOREGROUND`、`VIRTUAL_DISPLAY:<id>`、`NOTIFICATION_REPLY:<key>`、`NETWORK`、`MEMORY_WRITE`。
- 等待态必须释放前台锁。
- 只在最终点击或发送的短临界区持有不可抢占的前台锁。
- `dependsOnJobId` 指向的任务终结后，由调度器显式唤醒下游。
