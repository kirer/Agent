# ADR-0010 无障碍 Driver 与规则包边界

- 状态：已接受
- 日期：2026-12-22
- 阶段：M4

## 背景

M4 需要把前台 GUI 执行变成可验证的原语：读树、受控点击、Echo 过滤、规则包和人工接管。真实第三方 App 形态和 VLM 能力在 M4 不可用，边界需要明确。

## 决定

- 新增主 manifest 的 `AgentAccessibilityService` 和 `AccessibilityDriver`，接口按 `ExecutionDriver` 契约实现。`execute` 只支持 `CLICK_TEXT`，上层必须先经过 M3 的策略和审批；Driver 本身不负责授权。
- `EchoWindowTracker` 是纯 Kotlin 逻辑：只有窗口 id、事件类型和 1500ms 时间窗同时匹配才判为 `ECHO`；其他非空窗口事件为 `USER_INTERVENTION` 并记录 actionId。
- `EchoWindowTracker` 只产生判定，`PAUSED_BY_USER` 的持久化状态和锁释放由调用方/M5 资源锁处理。M4 不新增任务状态迁移。
- `AdapterRuleBundle` 使用 SHA-256 内容摘要占位作为签名，不接受真实密钥。`RuleBundleHotLoader` 只有 stage 校验通过后才能 commit，rollback 丢弃 staged。
- M4 没有真实第三方 App 适配器，规则包和降级以受控测试数据和单元测试为准。
- `TakeoverDecider` 对 `FLAG_SECURE`、登录、验证码、支付返回接管原因；`VisionFallbackPolicy` 不调用 VLM，只报告开关状态。
- `AccessibilityDriver.inspect` 的设备证据通过 debug-only `/m4probe` 产生。探针命令不进入 Release 业务路径。

## 后果

- M5 可以把 `EchoWindowTracker.USER_INTERVENTION` 接到 `PAUSED_BY_USER` 状态和资源锁释放。
- 真实签名密钥、真实规则包分发和第三方 App 适配器留待后续。
- 节点树缺失时的 VISION 能力仍未验证，不能宣称可用。
