# 架构基线

本文记录 v4 方案的工程边界和实现顺序。具体类名和接口在对应阶段设计文档中定稿。

## 设计约束

- 单会话。所有用户可见状态都从 `session_items` 的 `sessionId = "main"` 时间线派生。
- 单一事实来源是 Room。状态和审计事件先写库，再通过 Flow 推给 UI。
- 模型只产生建议和结构化请求。外部动作由确定性网关、策略和审批链执行。
- 任务执行轨迹与主会话上下文物理隔离。`job_traces` 原文不进入主会话 Prompt。
- 设备能力未知时降级或转人工接管，不假设系统 API 可用。

## 分层

| 层 | 建议包 | 职责 | 主要阶段 |
| --- | --- | --- | --- |
| 会话界面 | `ui/session` | 唯一会话页、StickyDock、ChipBar、内联卡片渲染 | M2 |
| 编排 | `orchestrator` | 意图路由、焦点解析、斜杠指令、摘要装配 | M2、M5 |
| 动作分发 | `dispatcher` | 确定性处理卡片按钮和用户动作 | M2、M3 |
| 模型 | `model` | `ModelGateway`、分级路由、脱敏、Schema 校验、预算 | M2 |
| 策略与审批 | `policy` | 风险分级、注入门禁、规范化审批、复核 | M3 |
| 调度 | `scheduler` | 优先级、资源锁、依赖、恢复 | M2、M5 |
| 运行时 | `runtime` | 按 `jobId` 隔离的 `RuntimeInstance` | M2、M5 |
| 执行网关 | `execution` | 派发前检查、Driver 注册、Echo 过滤 | M3、M4 |
| 适配器 | `adapter` | 稳定骨架和可热更规则包 | M4 |
| Skill | `skill` | 参数化技能、试跑、审批和自愈 | M6 |
| 记忆 | `memory` | 四层记忆、上下文装配和压缩 | M2、M5 |
| 诊断 | `diagnostics` | `/doctor`、脱敏导出 | M2、M6 |
| 数据 | `data` | Room 数据库、仓库和延迟 Worker | M2 起 |

## 请求流

```text
用户输入
  ├─ 以 / 开头：SlashCommands 确定性处理，不调用模型
  └─ 自然语言：IntentRouter 解析焦点和任务
        └─ OrchestratorAgent 产生摘要或结构化请求
              └─ RuntimeInstance 读取本任务轨迹
                    └─ ExecutionGateway
                          ├─ 注入门禁
                          ├─ PolicyEngine
                          ├─ ApprovalManager
                          ├─ 资源锁
                          ├─ 派发前复核
                          └─ ExecutionDriver
                                └─ verify 或 reconcile
                                      └─ Room 事件与 Flow 更新卡片
```

任何一步不能确认时，任务进入 `NEEDS_RECONCILIATION` 或等待态，不重放有副作用的动作。

## 上下文装配

主会话只接收以下内容：

- 系统硬规则。
- 单会话滚动摘要。
- 最近 N 条精简用户和助手消息。
- 活跃或挂起任务的一句话状态。
- 相关域记忆。
- 当前用户消息。

运行时只接收本 `jobId` 的任务目标、轨迹滑窗、相关 Profile、Skill 和标记为不可信的外部观察。模型调用写入 `model_calls`，记录模型、输入输出 Token、延迟和预算结果。

## 安全边界

外部文本统一封装为 `UntrustedPayload(source, packageName, content)`。策略检查是代码，不是提示词。模型不能直接拿到 Driver 或数据库写权限。审批与派发使用同一个规范化哈希输入。审批对象、正文、金额、附件、策略版本任一变化都使旧审批失效。最终副作用动作前重新采集目标指纹。

凭据只通过 Android Keystore 或本机安全存储读取。日志、诊断包和提交不得包含密钥、验证码、正文和令牌。

## 构建结构

M0 只建立 `:app` 模块。包边界先稳定，等出现明确的复用或独立构建需求后再拆模块。拆模块需要 ADR，说明构建时间、所有权和依赖方向的变化。

构建使用 Gradle wrapper、版本目录、JDK 17 工具链、`compileSdk 36`、`targetSdk 35`、`minSdk 33`。具体版本见 [ADR-0001](../decisions/ADR-0001-technology-stack.md)、[ADR-0002](../decisions/ADR-0002-sdk-baseline.md) 和 [ADR-0006](../decisions/ADR-0006-compile-sdk-36.md)。

## 模型接入

`ModelGateway` 在 M2 定义。生产实现通过可配置的 OpenAI 兼容端点和密钥接入。测试使用确定性假网关。当前环境只有一个模型，角色由职责划分，不是不同模型。需要跨模型多样性的流程必须标注限制或跳过，不能编造。

## 阶段落地

- M0：构建骨架、应用身份、单会话占位界面和验证基线。
- M1：设备能力探针，结论写入能力矩阵。
- M2 到 M6：按 [roadmap.md](../roadmap.md) 推进，每个阶段在阶段文档中记录实际接口和文件。
