# M4 前台 GUI Driver 与触控礼让设计

## ExecutionDriver 契约

```kotlin
interface ExecutionDriver {
    val id: String
    suspend fun probe(request: CapabilityProbe): DriverCapability
    suspend fun execute(action: ActionRequest): ActionResult
    suspend fun inspect(request: InspectRequest): ScreenSnapshot
    suspend fun verify(expectation: ActionExpectation): VerificationResult
    suspend fun pauseToCheckpoint(jobId: String): DriverCheckpoint?
    suspend fun cancel(actionId: String)
}
```

`AccessibilityDriver` 使用 `AgentAccessibilityService` 的当前窗口快照实现 `inspect`、`verify`、`probe`。`execute` 只支持 `CLICK_TEXT` 受控动作，后续 Gateway 需要先完成审批。`pauseToCheckpoint` 和 `cancel` 返回内存中的暂停/取消标记，不写持久化副作用。

## EchoWindowTracker

```kotlin
data class ObservedAccessibilityEvent(val type: Int, val windowId: Int?, val timestamp: Long)
enum class EchoDecision { ECHO, USER_INTERVENTION, IGNORED }
```

`EchoWindowTracker.register` 记录 actionId、targetWindowId、expectedEventTypes、startTs、endTs。`onEvent` 只把在时间窗内且窗口、事件类型都匹配的事件判为 `ECHO`；其他事件判为 `USER_INTERVENTION`。时间窗默认 1500ms。

用户介入时，`EchoWindowTracker` 返回 `USER_INTERVENTION`，同时把对应 actionId 加入 `interruptedActions`，调用方可立即停止后续动作。`PAUSED_BY_USER` 作为任务状态由 M4 的事件记录写入，真实锁释放留给 M5 的 `ResourceLockManager`。

## AdapterRuleBundle

```kotlin
data class AdapterRuleBundle(
    val id: String,
    val packageName: String,
    val minVersionCode: Int,
    val maxVersionCode: Int,
    val pageFingerprint: List<String>,
    val locators: List<RuleLocator>,
    val textPatterns: List<String>,
    val signature: String,
)
```

签名使用规范化 JSON 的 SHA-256 摘要占位，要求 `signature` 等于内容摘要。真实签名密钥与分发在后续阶段接入；M4 不伪造加密签名。

`RuleBundleHotLoader.stage` 先解析、校验必填字段、校验摘要、校验版本范围，全部通过才成为 staged。`commit` 仅把 staged 换为 current；`rollback` 丢弃 staged 或恢复到 previous。失败不改变 current。

`RuleBundleStore` 提供 `resolveForPackage(packageName, versionCode)`，超出范围返回 `OUT_OF_RANGE`，无适配返回 `NO_RULE`。

## AccessibilityDriver 与测试

`AgentAccessibilityService` 在主 manifest 注册，用户需在系统设置打开。与 M1 的 debug 探针服务分开，主服务可以在 Release 中存在。

`AccessibilityDriver.inspect` 调用 `AgentAccessibilityService.snapshotActiveWindow(expectedText)`；`execute(CLICK_TEXT)` 调用 `clickByText`；`verify` 检查 expectedTextFound。`probe` 返回当前无障碍是否连接和可读节点能力。

debug-only `/m4probe` 把 `AccessibilityDriver.probe` 和 `inspect` 结果转成控制卡，方便真机验证。该命令只用于调试，不进入生产业务流程。

## 接管与 VISION

`TakeoverDecider` 对 `FLAG_SECURE`、登录、验证码、支付关键词返回 `REQUIRE_TAKEOVER`；`VisionFallbackPolicy` 在 `visionEnabled=false` 时返回不可用说明，不产生伪造节点。`ControlCard` 支持 `TAKEOVER_CARD` 的文本渲染。
