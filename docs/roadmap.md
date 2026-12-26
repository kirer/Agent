# 分阶段路线图

本文描述阶段边界和退出条件。每个阶段的具体需求、设计、实现、验收和交接写在 `docs/phases/` 下的对应目录。

## 阶段状态

| 阶段 | 对应方案 | 目标 | 状态 |
| --- | --- | --- | --- |
| M0 | 新增工程基线 | 协作文档、Git、Gradle、Compose 和 Room 构建基线 | 已完成 |
| M1 | Phase 0 | 真机能力探针和设备能力矩阵 | 已完成 |
| M2 | Phase 1 | 严格单会话内核 MVP | 已完成 |
| M3 | Phase 2 | 高安全通知闭环 | 已完成 |
| M4 | Phase 3 | 前台 GUI Driver 与触控礼让 | 已完成 |
| M5 | Phase 4 | 并发调度、上下文隔离与记忆 | 已完成 |
| M6 | Phase 5 | 参数化 Skill 与诊断生态 | 已完成 |

状态在 [status.md](status.md) 维护。上表只说明阶段顺序。

## 依赖关系

```text
M0 ──> M1 ──> M2 ──> M3 ──> M5 ──> M6
                 └──> M4 ──┘
```

- M0 建立构建、文档和验证基线。M1 的设备结论影响 M2 的 `/doctor` 范围、M4 的 Driver 降级和 M6 的 VirtualDisplay 决策。
- M2 是后续所有阶段的共同数据与会话基础。
- M3 和 M4 主要触及 `policy/`、`execution/` 与 `adapter/`，M2 完成后可由不同 agent 在独立 worktree 中并行推进。共享的 Room schema 或 `session_items` 变更必须先合并到 `main`。
- M5 依赖 M2 的任务模型、M3 的审批与核对、M4 的触控礼让证据。
- M6 依赖 M2 的会话与卡片、M5 的隔离和记忆，以及 M1 的 VirtualDisplay 结论。

默认由当前 agent 顺序推进。并行只用于文件范围清楚、互不写同一文件的工作。

## M0 工程与协作基线

目标：让另一个 agent 或另一台电脑拿到仓库后，能读懂规则、复现构建并继续下一阶段。

交付：

- Git 仓库、`AGENTS.md`、文档地图、状态、路线图、追踪表、ADR、决策日志。
- 阶段文档模板和 M0 五类文档。
- Gradle wrapper、版本目录、JDK 17 工具链、compileSdk 36 与 targetSdk 35 配置。
- 单一 `:app` 模块的 Kotlin、Compose、Room 工程骨架。
- 应用名称 `Agent`、包名 `com.github.kirer.agent` 和单会话占位界面。
- 单元测试、lint、Debug APK、真机安装与启动证据。
- Windows 和 POSIX 验证脚本、CI 工作流草稿、环境手册。

退出条件：验证脚本在本机通过；APK 在连接的小米 12 上启动；M0 验收和交接文档完整；状态与决策日志更新并提交。

不包含：业务模型调用、真实通知回复、无障碍执行、审批流程和 Skill 引擎。

## M1 真机能力探针与设备能力矩阵

对应方案 Phase 0。目标是用可重复的探针确认设备实际能力，避免后续阶段在错误假设上开发。

交付：

- 探针入口和结果存储，结果不进入生产会话数据。
- 无障碍读树、点击、`FLAG_SECURE` 和 WebView 节点缺失探测。
- NotificationListener 与 RemoteInput 可用性探测。
- Shizuku 连接、权限和重连状态探测。
- 息屏、切后台、杀进程后的保活行为记录方法。
- VirtualDisplay 独立实验结论。未通过时冻结该路线。
- 每项能力的 PASS、FAIL、BLOCKED 或 UNVERIFIED 矩阵，附设备型号、Android 版本、构建号和证据。

退出条件：当前可用设备完成可执行探针；Android 15 和 HyperOS 专项项明确标注未验证；M2 到 M6 的能力依赖和降级策略有结论。

当前设备是小米 12，Android 13，MIUI 14。Android 15 和 HyperOS 专项项不能伪造为通过。

## M2 单会话内核 MVP

对应方案 Phase 1。目标是最小闭环：一个会话、一个任务、可恢复的检查点、可验证的模型边界。

交付：

- `SingleSessionScreen`、`session_items` 唯一时间线和四类 `SessionItem` 的基础渲染。
- `SessionActionDispatcher` 处理卡片按钮和斜杠指令。
- `/tasks`、`/approvals`、`/skills`、`/memory`、`/profiles`、`/doctor`、`/export`、`/cancel` 的确定性入口。
- `/doctor` 体检卡，先展示当前设备可探测项和未验证项。
- `ModelGateway`、PII 脱敏、结构化输出校验、预算熔断和 `model_calls` 记录。
- Room 的任务、事件、检查点、审批和会话表，迁移策略。
- 单个 `RuntimeInstance`，不并发多任务。
- 假网关用于测试，真实端点通过安全配置接入。

退出条件：单会话可创建任务、展示状态、恢复检查点、完成一次假网关闭环；模型输出不能绕过策略层；验收指标中的单会话、预算、脱敏、恢复基础项有证据。

## M3 高安全通知闭环

对应方案 Phase 2。目标是把“读取通知并回复”做成可审批、可复核、可恢复的第一个真实业务闭环。

交付：

- `NotificationDriver`，包括 RemoteInput 探测和回复能力。
- `PolicyEngine`、风险分级和确定性注入门禁。
- `ApprovalManager`，规范化字段、SHA-256 审批哈希、一次性消费、过期和策略版本。
- `APPROVAL_CARD`、派发前二次校验、`RECONCILE_CARD`。
- 不支持 RemoteInput 时生成草稿并提供跳转目标 App 的降级路径。
- 审批对象、正文、附件或策略变化后旧审批失效。

退出条件：外部消息中的恶意文本不能触发未授权工具或修改审批对象；修改任一受保护字段后旧审批失效；派发前目标窗口变化时中止；不支持 RemoteInput 时走降级路径。

## M4 前台 GUI Driver 与触控礼让

对应方案 Phase 3。目标是让通用前台操作可控、可暂停、可恢复，并防止 Agent 误把自己的事件当成用户操作。

交付：

- `AccessibilityDriver` 和统一 `ExecutionDriver` 的 `verify`、`pauseToCheckpoint`、`cancel`。
- `EchoWindowTracker`，可靠区分 Agent 自身事件和用户介入。
- `PAUSED_BY_USER` 状态、毫秒级冻结待发动作和释放 `GUI_FOREGROUND` 锁。
- `AdapterRuleBundle` 的 Schema、签名、版本范围、原子替换和失败回滚。
- 首个目标 App 的稳定适配器和页面指纹，过期时降级到语义文本、视觉锚点或人工接管。
- `TAKEOVER_CARD`，处理 `FLAG_SECURE`、登录、验证码和支付。
- VISION 兜底开关和不可用时的明确提示。

退出条件：Agent 自身点击不误暂停；真实用户触控能冻结；审批后窗口切换能中止；规则包过期或失败回滚不盲点；敏感页面转人工接管。

## M5 并发调度、上下文隔离与记忆

对应方案 Phase 4。目标是支持多个挂起任务而不串上下文、不误指代、不跨等待态持锁。

交付：

- 双任务以上的指代消解和选择卡。模糊指令不执行。
- `ResourceLockManager`，`GUI_FOREGROUND`、`VIRTUAL_DISPLAY`、`NOTIFICATION_REPLY`、`NETWORK`、`MEMORY_WRITE`。
- 等待态强制放锁，`dependsOnJobId` 依赖唤醒。
- `job_traces` 独立滑窗、TTL 清理和主会话装配隔离。
- 四层记忆、加密敏感字段、`/memory` 管理卡。
- 崩溃恢复和 `DISPATCHED_UNKNOWN` 核对。
- 前台服务合规与 WorkManager 延迟任务边界。

退出条件：并发两个挂起任务时“取消”触发选择卡；主会话上下文不含原始节点树；等待态不持有前台锁；依赖任务能唤醒；重启不丢卡片且不盲目重放。

## M6 参数化 Skill 与诊断生态

对应方案 Phase 5。目标是让重复任务可以安全沉淀、试跑、审批和诊断。

交付：

- `SkillStore`、`SkillValidator`、`SkillRunner`、`SkillDistiller`。
- 参数化 `inputSchema`、`outputBindings`、`dryRunStopStep`。
- `TRACE_CAPTURED` 到 `ACTIVE`、`MONITORING`、`NEEDS_HEAL`、`SUSPENDED` 的生命周期。
- 副作用 Skill 的试跑停在最终提交之前。
- `SKILL_CARD` 审批、版本管理、单步定位器自愈候选。
- `/export` 脱敏诊断包。
- 根据 M1 结论决定是否重启 VirtualDisplay。

退出条件：有副作用 Skill 在 DRY_RUN 下绝不提交；App 版本超出范围自动停用；自愈不改变任务目标或降低风险；导出包不含验证码、正文、令牌或密钥。

## 贯穿约束

- 每阶段先文档后代码，先验证后进入下一阶段。
- 当前只有单模型，不制造跨模型结论。
- 每个阶段都要更新状态、追踪表、决策日志和交接。
- Android 15 和 HyperOS 专项项在缺少目标设备时保持未验证。

## M7 手机个人助理

见 [首轮需求](phases/M7-assistant/REQUIREMENTS.md)。退出条件为真实设备完成问答、MCP 与虚拟屏两条查询路径、暂停恢复、记忆召回和 Skill 复用。

## M8 至 M12 通用助理

[阶段范围](phases/M8-M12/REQUIREMENTS.md) 与 [验收边界](phases/M8-M12/HANDOFF.md)。真实设备和外部能力在取得证据后关闭。

## M13 受控写入和学习

见 [阶段需求](phases/M13-assistant/REQUIREMENTS.md) 与 [验收](phases/M13-assistant/ACCEPTANCE.md)。

## M14 单会话与设置界面

[需求](phases/M14-interface/REQUIREMENTS.md) · [设备验收](phases/M14-interface/ACCEPTANCE.md)

## M15 会话连续性

见 [需求](phases/M15-context/REQUIREMENTS.md)。

## M16 浏览器
[需求](phases/M16-browser/REQUIREMENTS.md)

## M17 自动执行与过程卡

见 [设计](phases/M17-progress/DESIGN.md)。

## M18 人工接管与网页 AUI

见 [需求](phases/M18-handoff/REQUIREMENTS.md) 与 [验收](phases/M18-handoff/ACCEPTANCE.md)。

## M19 会话交互与技能复用

见 [需求](phases/M19-assistant/REQUIREMENTS.md) 与 [设计](phases/M19-assistant/DESIGN.md)。

## M20 单会话、任务详情及设置子页

见[需求](phases/M20-navigation/REQUIREMENTS.md)与[设计](phases/M20-navigation/DESIGN.md)。

## M21 规划与虚拟屏稳定性、模型目录

见[需求](phases/M21-reliability/REQUIREMENTS.md)和[设计](phases/M21-reliability/DESIGN.md)。

## M22 权限整合

见[设计](phases/M22-permissions/DESIGN.md)。

## M23 应用访问权限

见[设计](phases/M23-app-access/DESIGN.md)。

## M24 应用列表菜单

见[设计](phases/M24-access-menu/DESIGN.md)。

## M25 应用搜索与 dsh-Go 借鉴

应用搜索（指定应用公开查询，ADR-0025）与 dsh-Go 借鉴项（虚拟屏严格 flags 与按版本兼容、安全守卫、重连退避、三档应用名单、每步确认审批卡、空闲超时、熄屏即停、TakeoverDecider 接管、job_traces、资源锁调度器、对话字号、技能失败停用，以及多轮审查修复的隐私/一致性/竞态问题）。见[验收](phases/M25-app-search/ACCEPTANCE-dsh-go-borrow.md)与[分析](research/dsh-go-analysis.md)。
