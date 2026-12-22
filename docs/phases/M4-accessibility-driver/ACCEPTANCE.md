# M4 验收记录

验证日期：2026-12-22
设备：Xiaomi 2201123C，Android 13，SDK 33，MIUI 14，构建号 `V14.0.22.12.5.DEV`

## 自动检查

- `verify.ps1` 退出码 0，`BUILD SUCCESSFUL`。
- 单元测试 21 项通过，失败 0，错误 0，跳过 0。
- 新增 `EchoWindowTrackerTest`、`AdapterRuleBundleTest`、`TakeoverPolicyTest`、`AccessibilityDriverTest`。
- Debug 和 Release 构建通过。

## 真机验证

在系统设置中开启 `AgentAccessibilityService` 后，debug-only `/m4probe` 输出：

- `driver=accessibility available=true`
- `connected=true root=true`
- `nodes=30 clickable=3`
- `package=com.github.kirer.agent expectedTextFound=true`
- `verify=true (nodes=30, expectedTextFound=true)`

测试后已恢复原无障碍设置，`device-settings.txt` 记录 `restoredMatch=True`。

## 需求验收

| 需求 | 结论 | 说明 |
| --- | --- | --- |
| M4-F-01 ExecutionDriver 契约 | PASS | `ExecutionContracts` 和 `AccessibilityDriver` |
| M4-F-02 生产无障碍服务 | PASS | `AgentAccessibilityService` 主 manifest |
| M4-F-03 inspect 节点数/可点击/文本 | PASS | `/m4probe`：nodes=30 clickable=3 |
| M4-F-04 execute 受控文本点击 | PASS by code/contract test；正向点击未单独设备验证 | `AccessibilityDriver.execute` |
| M4-F-05 verify | PASS | `/m4probe` verify=true |
| M4-F-06 Echo 匹配窗口/类型/时间 | PASS | `EchoWindowTrackerTest` |
| M4-F-07 非 Echo 用户介入 | PASS | `EchoWindowTrackerTest` 记录 interrupted |
| M4-F-08 规则包字段解析 | PASS | `AdapterRuleBundleTest` |
| M4-F-09 摘要/版本校验与失败保留旧版 | PASS | `AdapterRuleBundleTest` |
| M4-F-10 stage/commit/rollback | PASS | `AdapterRuleBundleTest` |
| M4-F-11 版本超范围返回 Invalid | PASS | `AdapterRuleBundleTest` |
| M4-F-12 TAKEOVER_CARD/接管判定 | PASS | `TakeoverPolicyTest`；UI 文本渲染代码存在 |
| M4-F-13 VISION 不伪造结果 | PASS | `VisionFallbackPolicy.describe(false)` |
| M4-F-14 `/m4probe` debug-only | PASS | 真机 `ui-flow.txt` |

## 未验证或未实现

- 真实第三方 App 适配器、真实 VLM 和真实规则包签名未实现。
- Echo 时序和触控礼让未做真机秒级测量，仅纯逻辑单测。
- `AccessibilityDriver.execute` 正向点击未在 M4 设备测试中重复；M1 已验证同一无障碍服务的点击。
- `PAUSED_BY_USER` 的持久化状态迁移和锁释放属于 M5 资源锁。

## 证据

- [m4-probe.png](evidence/m4-probe.png)
- [ui-flow.txt](evidence/ui-flow.txt)
- [build.txt](evidence/build.txt)
- [device-settings.txt](evidence/device-settings.txt)
