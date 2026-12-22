# 架构决策记录

ADR 记录会影响多个阶段或跨机器复现的选择。编号只增不减，历史决定不重写。新决定取代旧决定时新增 ADR，并写明 `Supersedes`。

| 编号 | 标题 | 状态 |
| --- | --- | --- |
| [ADR-0001](ADR-0001-technology-stack.md) | 技术与构建版本基线 | 已接受 |
| [ADR-0002](ADR-0002-sdk-baseline.md) | Android SDK 基线 | 已接受 |
| [ADR-0003](ADR-0003-single-module.md) | 初始使用单一 app 模块 | 已接受 |
| [ADR-0004](ADR-0004-reproducible-collaboration.md) | 跨电脑复现与协作文档 | 已接受 |
| [ADR-0005](ADR-0005-model-gateway-boundary.md) | 模型网关边界 | 已接受 |
| [ADR-0006](ADR-0006-compile-sdk-36.md) | 编译 SDK 使用 36 | 已接受，取代 ADR-0002 的 compileSdk 部分 |
| [ADR-0007](ADR-0007-capability-probe-boundaries.md) | 能力探针边界与阶段结论 | 已接受 |
| [ADR-0008](ADR-0008-single-session-mvp-boundaries.md) | 单会话 MVP 的数据与运行时边界 | 已接受 |
| [ADR-0009](ADR-0009-notification-approval-boundaries.md) | 通知审批与派发边界 | 已接受 |
| [ADR-0010](ADR-0010-accessibility-driver-boundaries.md) | 无障碍 Driver 与规则包边界 | 已接受 |
| [ADR-0011](ADR-0011-concurrency-context-memory.md) | 并发调度、轨迹隔离与记忆 | 已接受 |
| [ADR-0012](ADR-0012-skill-diagnostics-boundaries.md) | 参数化 Skill 与诊断导出边界 | 已接受 |

运行决策日志在 [decisions.tsv](decisions.tsv)。
