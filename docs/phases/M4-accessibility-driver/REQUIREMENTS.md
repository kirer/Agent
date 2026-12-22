# M4 前台 GUI Driver 与触控礼让需求

## 目标

建立可验证的前台 GUI 执行层：统一的 `ExecutionDriver` 契约、无障碍驱动、Echo 窗口过滤、可靠 `PAUSED_BY_USER`、规则包热加载和人工接管边界。

## 范围

包含：

- `ExecutionDriver` 接口：`probe`、`execute`、`inspect`、`verify`、`pauseToCheckpoint`、`cancel`。
- `AgentAccessibilityService` 和 `AccessibilityDriver`：读取当前窗口、受控点击、验证目标文本。
- `EchoWindowTracker`：区分 Agent 自身事件和用户介入。
- `PAUSED_BY_USER` 状态事件和前台执行业务暂停标记。
- `AdapterRuleBundle` 的数据模型、校验、版本范围、摘要完整性和热加载回滚。
- 页面指纹和稳定适配器接口，首个适配器使用受控测试包。
- `TAKEOVER_CARD` 的渲染和接管判定。
- `VisionFallbackPolicy` 的开关和不可用提示。

不包含：

- 真实第三方 App 的完整适配器实现。
- 真实 VLM 调用。
- 复杂的手势序列和跨 App 流程。
- 资源锁的完整实现（M5）。

## 功能需求

| ID | 需求 |
| --- | --- |
| M4-F-01 | 统一 `ExecutionDriver` 接口和结果模型 |
| M4-F-02 | 生产 `AgentAccessibilityService` 在主 manifest 注册 |
| M4-F-03 | `AccessibilityDriver.inspect` 返回节点数、可点击数和目标文本是否可见 |
| M4-F-04 | `AccessibilityDriver.execute` 支持受控文本点击并返回结果 |
| M4-F-05 | `AccessibilityDriver.verify` 在目标文本存在时返回通过 |
| M4-F-06 | `EchoWindowTracker` 只把匹配窗口、事件类型和时间窗的事件认作自身事件 |
| M4-F-07 | 非 Echo 事件产生 `USER_INTERVENTION` 判定并记录 `PAUSED_BY_USER` 意图 |
| M4-F-08 | `AdapterRuleBundle` 解析 page fingerprint、locators、regex、版本范围 |
| M4-F-09 | 规则包校验摘要、Schema 和版本范围；失败时保持旧版本 |
| M4-F-10 | 规则包热加载支持 stage、commit、rollback |
| M4-F-11 | 版本超出范围或规则过期返回降级或人工接管 |
| M4-F-12 | `TAKEOVER_CARD` 可显示，敏感状态要求人工接管 |
| M4-F-13 | VISION 兜底策略在不可用时明确提示，不伪造结果 |
| M4-F-14 | 提供 debug-only `/m4probe` 输出无障碍 Driver 探测结果 |

## 非功能需求

| ID | 需求 |
| --- | --- |
| M4-N-01 | 不改变 M2/M3 既有状态机和审批哈希 |
| M4-N-02 | Driver 不绕过审批：M4 只提供执行原语和验证，不把模型输出直接接到 Driver |
| M4-N-03 | 规则包解析和校验不依赖网络 |
| M4-N-04 | 规则包回滚不破坏 active 规则 |
| M4-N-05 | 构建、单元测试、Debug 和 Release 构建继续通过 |

## 验收条件

- 新增 `ExecutionDriverContractTest`、`EchoWindowTrackerTest`、`AdapterRuleBundleTest`。
- 真机无障碍服务启用后 `/m4probe` 返回节点数、可点击数和目标文本检查结果。
- 单元测试证明 Echo 事件和用户事件分流正确。
- 规则包摘要错误、版本不支持和回滚行为有单元测试。
- 不破坏 M2/M3 已有测试。
