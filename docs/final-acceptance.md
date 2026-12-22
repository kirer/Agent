# 项目最终验收

日期：2026-12-22
应用：Agent，包名 `com.github.kirer.agent`

> 更正说明（2026-12-22 晚）：本文件此前把“阶段级交付”写成“生产化完善完成”，是错误结论。用户指出主 Agent 没有真正派 Subagent 在虚拟屏操作淘宝；随后已完成纠正并记录在 `docs/production-hardening/ACCEPTANCE-e2e-taobao.md`。本文其余“未完成项”保留作历史记录，不构成已验收的端到端能力声明。

## 阶段完成

M0 到 M6 全部完成，每阶段都有需求、设计、实现、验收、交接文档，且主分支有对应提交与设备证据。

| 阶段 | 主题 | 状态 | 实现提交 |
| --- | --- | --- | --- |
| M0 | 工程与协作基线 | 完成 | `f9f75b7` |
| M1 | 真机能力探针 | 完成 | `6338c94` |
| M2 | 单会话内核 MVP | 完成 | `ae318ce` |
| M3 | 高安全通知闭环 | 完成 | `5758d77` |
| M4 | 前台 GUI Driver 与触控礼让 | 完成 | `0b80e65` |
| M5 | 并发调度、上下文隔离与记忆 | 完成 | `7df4db3` |
| M6 | 参数化 Skill 与诊断生态 | 完成 | `381db62` |

## 自动化证据

- 单元测试：31 项通过。
- `scripts/verify.ps1`：成功。
- Debug 与 Release 构建：成功。
- Room schema：版本 4，历史 1、2、3、4 均有 schema 文件。
- Git：主分支提交历史完整，工作区干净，远端未配置。

## 方案验收指标对照（阶段级）

| 指标 | 状态 | 说明 |
| --- | --- | --- |
| 严格单会话 | 阶段级达成 | 唯一 SingleSessionScreen，无业务二级页 |
| 指代消解 | 部分验证 | `取消` 多任务选择卡真机通过，其他控制词未覆盖 |
| 上下文隔离 | 设计+单测 | ContextAssembler 单测；未接真实模型 |
| 间接注入防护 | 设计+部分单测 | 策略与审批结构存在；未做完整红队 |
| 授权与 TOCTOU | 真机验证 | 通知回复审批、取消通知后 ABORTED |
| 锁与触控礼让 | 单元验证 | 资源锁和依赖单测；Echo 未接 PAUSED_BY_USER |
| 恢复与幂等 | 真机验证 | 检查点持久化、RUNNING 恢复、DISPATCHED_UNKNOWN |
| 隐私与预算 | 单测+设备 | PII 脱敏、预算、脱敏导出 |
| Skill 安全 | 单测+设备 | Validator、DRY_RUN 停最终提交、SKILL_CARD |
| 平台体检 | 真机 | `/doctor` 展示设备状态和未验证项 |

**结论**：M0–M6 阶段开发与文档交付完成。上述“部分验证/设计”项不是方案全量生产级验收通过；剩余工作已写入对应阶段 ACCEPTANCE 的未验证项与交接。

## 明确未完成

- 真实模型网络调用和 Keystore 凭据管理。
- 真实第三方 App RemoteInput 回复和 GUI 适配器。
- 真实 VLM / 公钥签名 / 云端同步。
- Android 15 与 HyperOS 真机专项验证。
- 并行执行和 Echo 用户介入到 PAUSED_BY_USER 的接线。
- Keystore 记忆加密与生产级 Skill 回放。

## 交接入口

- [AGENTS.md](../AGENTS.md)
- [docs/status.md](status.md)
- [docs/roadmap.md](roadmap.md)
- [docs/decisions/decisions.tsv](decisions/decisions.tsv)
