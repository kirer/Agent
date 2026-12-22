# M4 交接

## 当前状态

- 阶段：M4 完成。
- 分支：`main`。
- 下一阶段：M5 并发调度、上下文隔离与记忆。
- 最近实现提交：`0b80e65`，`feat: add M4 accessibility driver and touch guard`。

## 已完成并验证

- 统一 `ExecutionDriver` 契约和 `AccessibilityDriver`。
- `AgentAccessibilityService` 主 manifest 注册，`/m4probe` 真机读取 30 个节点、3 个可点击节点、文本验证通过。
- `EchoWindowTracker`、`AdapterRuleBundle`、`RuleBundleHotLoader`、`TakeoverDecider`、`VisionFallbackPolicy`。
- 21 项单元测试、Debug 和 Release 构建通过。

## 未验证或未实现

- 真实第三方 App 适配器、真实 VLM、真实公钥签名。
- Echo 与用户触控的毫秒级真机测量。
- `AccessibilityDriver.execute` 正向点击未单独设备复测。
- `PAUSED_BY_USER` 状态迁移和锁释放属 M5。
- Android 15 和 HyperOS 专项未验证。

## 设备状态

- 已恢复原无障碍设置，只有原始 `SelectToSpeakService` 启用。
- 测试后未新增应留在设备的服务授权。
- USB安装 仍开启。
- 安装 Debug APK；数据库版本 2，含 M3 的 action_executions。

## 下一步

1. 创建 `docs/phases/M5-concurrency-memory/` 需求、设计和实现计划。
2. 实现多任务指代消解选择卡、`ResourceLockManager`、等待态放锁和 `dependsOnJobId` 唤醒。
3. 实现 `job_traces` 隔离和 TTL、四层记忆和 `/memory` 卡片。
4. 将 Echo 用户介入接到 `PAUSED_BY_USER` 和 `GUI_FOREGROUND` 锁释放。

## 复现命令

```powershell
.\scripts\verify.ps1
```
