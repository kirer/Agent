# M4 实现记录

## 完成内容

- 新增 `execution` 包：`ExecutionContracts`、`AccessibilityDriver`、`EchoWindowTracker`、`TakeoverPolicy`。
- 新增主 manifest 的 `AgentAccessibilityService`，提供窗口快照和文本点击。
- `AgentApplication` 的 `AppContainer` 装配 `AccessibilityDriver`，通过 `SessionViewModel` 传给 dispatcher。
- `SessionActionDispatcher` 增加 debug-only `/m4probe`，输出 Driver 能力、节点数和验证结果。
- 新增 `adapter/AdapterRuleBundle.kt`：规则模型、JSON 解析、SHA-256 摘要、版本范围和 `RuleBundleHotLoader`。
- 新增 7 项单元测试，总数 21。

## 关键文件

- `app/src/main/java/com/github/kirer/agent/execution/ExecutionContracts.kt`
- `app/src/main/java/com/github/kirer/agent/execution/AccessibilityDriver.kt`
- `app/src/main/java/com/github/kirer/agent/execution/EchoWindowTracker.kt`
- `app/src/main/java/com/github/kirer/agent/execution/TakeoverPolicy.kt`
- `app/src/main/java/com/github/kirer/agent/accessibility/AgentAccessibilityService.kt`
- `app/src/main/java/com/github/kirer/agent/adapter/AdapterRuleBundle.kt`
- `app/src/main/AndroidManifest.xml`
- `app/src/main/java/com/github/kirer/agent/dispatcher/SessionActionDispatcher.kt`

## 实施步骤

1. 先写 M4 需求和设计。
2. 实现纯 Kotlin 契约、Echo、接管和规则包，再接入 `AgentAccessibilityService`。
3. 构建通过，单元测试 21 项通过。
4. 在小米 12 的设置中启用 `AgentAccessibilityService`；MIUI 风险提示需要勾选复选框后再次点击确定，第一次点击可能只勾选未提交。
5. 输入 `/m4probe` 验证：`driver=accessibility available=true`，`connected=true root=true`，`nodes=30 clickable=3`，`package=com.github.kirer.agent expectedTextFound=true`，`verify=true`。
6. 恢复原有 accessibility 设置，`restoredMatch=True`。

## 已知边界

- 没有真实第三方 App 适配器和真实 VLM。
- `AdapterRuleBundle` 的 signature 是 SHA-256 内容摘要占位，不是真正公钥签名。
- `EchoWindowTracker` 和规则包只有单元测试，未做真实触控时序测量。
- `AccessibilityDriver.execute` 的正向点击未用 M4 设备命令单独复测；M1 已验证同一无障碍点击路径。
