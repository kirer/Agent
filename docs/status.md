# 当前状态

## dsh-Go 借鉴项（已完成）

T01–T04、T06 由 Codex 完成并经中枢验收：89 项单测全过。详见[验收记录](phases/M25-app-search/ACCEPTANCE-dsh-go-borrow.md)与[分析](research/dsh-go-analysis.md)。
T07 按系统版本兼容（用户决定「都兼容」）：sdk>=35 且有 ADD_TRUSTED_DISPLAY 权限走严格 flags，其余走兼容组合（无焦点隔离）。小米 10 API31 与 HyperOS4 Android17 模拟器实测都能创建虚拟屏。

T09–T24：三档应用名单、每步确认走审批卡、空闲 3 分钟自动结束、TakeoverDecider 接管接线、job_traces 操作记录、资源锁调度器接线、真机冒烟、过时文案、对话字号设置 8–32、熄屏即停，以及一轮 codex-review 找出的 6 个问题（审批绑定具体动作、接管死锁、撤销后任务卡 RUNNING、手势审批生命周期、空闲与人工操作冲突、熄屏后滚动竞态）全部修复。127 项单测。全部已提交。

M24 应用列表菜单已安装。见[交接](phases/M24-access-menu/HANDOFF.md)。

## M23 历史状态
M23 统一应用访问权限已安装。见[交接](phases/M23-app-access/HANDOFF.md)。

## M22 历史状态

M22 权限整合已安装。见[交接](phases/M22-permissions/HANDOFF.md)。

## M21 历史状态

M21 规划、虚拟屏隔离与模型目录 4582341 已安装。见[验收](phases/M21-reliability/ACCEPTANCE.md)和[交接](phases/M21-reliability/HANDOFF.md)。

## M20 历史状态

M20 分层导航 b286d3f 已安装到小米 10。见[验收](phases/M20-navigation/ACCEPTANCE.md)与[交接](phases/M20-navigation/HANDOFF.md)。

## M19 历史状态

M19 单会话交互、动态清单和低风险技能复用已提交 6f03042。真机已更新，66 项单测通过。见 [验收](phases/M19-assistant/ACCEPTANCE.md) 与 [交接](phases/M19-assistant/HANDOFF.md)。

## M18 历史状态

M18 手动接管与网页 AUI 开发验证已通过，63 项单测、lint 和 Debug 构建通过；设备验收未执行，见 [交接](phases/M18-handoff/HANDOFF.md)。

## M17 历史状态
M17 自动执行、虚拟屏预览、过程与结论卡 80a5d95 已装小米 10。已验证百度搜索、主屏焦点与结构化结果。见 [交接](phases/M17-progress/HANDOFF.md)。

## M16 历史状态
M16 小米浏览器百度查询已在虚拟屏读取结果，见 [交接](phases/M16-browser/HANDOFF.md)。

## M15 历史状态

M15 会话连续性 55d8899 已通过真机问答追问和重试验证。[交接](phases/M15-context/HANDOFF.md)

## M14 历史状态

M14 会话与设置界面 de77237 和键盘修复 e29294f 已装到小米 10。49 项单测通过。语音识别、第三方 MCP 和跨应用虚拟屏仍待验证。见 [M14 交接](phases/M14-interface/HANDOFF.md)。

## M13 历史状态

M13 实现 ac5bd39，已完成小米 10 隔离端到端验收及真实模型问答。第三方服务与跨应用虚拟屏仍待验证。见 [M13 交接](phases/M13-assistant/HANDOFF.md)。

## M8 至 M12 历史状态

M8 至 M12 通用个人助理实现已提交 4f0f039。真实模型、模拟天气 MCP、Android 15 模拟器和本地构建通过，第三方应用及真机验收仍待完成。详见 [交接](phases/M8-M12/HANDOFF.md) 和 [验收](phases/M8-M12/ACCEPTANCE.md)。

## M7 历史状态

M7 手机个人助理首轮开发中。实现提交 442f7b3，已通过 JVM 测试和构建，设备安装受限。下一步和限制见 [M7 交接](phases/M7-assistant/HANDOFF.md)。下方为历史记录。

# M0 至 M6 历史状态

更新时间：2026-12-22

端到端纠正已完成：主会话发送“帮我搜下洗碗机价格”后，OrchestratorAgent 派 jobId 子任务，TaobaoPriceSubagent 在 displayId=16 虚拟屏经 Shizuku 打开淘宝，ADBKeyboard 输入“洗碗机”，视觉返回可见价格，任务 SUCCEEDED。见 `docs/production-hardening/ACCEPTANCE-e2e-taobao.md`。

生产化完善进行中：设置页、真实模型与视觉、模拟短信 RemoteInput、minSdk 24 兼容性、并行执行和真实 App 冒烟已完成；剩余安全与平台项见 docs/production-hardening/ACCEPTANCE.md。

第二轮：Keystore 记忆加密、/approvals 列表、continue/stop 控制词和红队单测完成；Echo 接线、/profiles、前台服务/WorkManager 等待后续。

第三轮：Echo→PAUSED_BY_USER 接线与 /doctor 打开设置按钮已接入；详见 docs/production-hardening/ACCEPTANCE-round3.md。

第四轮：WorkManager 维护任务已调度，/profiles 改为实际说明卡；详见 docs/production-hardening/ACCEPTANCE-round4.md。

第五轮：AgentForegroundService 已接入任务运行，设备出现 ServiceRecord；生产化完善完成，最终见 docs/production-hardening/ACCEPTANCE-round5.md。

M6 已完成，M0 到 M6 全部阶段交付完成。

M6 实现提交：`381db62`。

M5 实现提交：`7df4db3`。

## 历史阶段

M0 到 M6 全部阶段已完成。最终交付见 docs/final-acceptance.md。

## 已完成

- 本地 Git 仓库，`main` 分支。
- 根入口、文档地图、路线图、治理规则、架构基线、需求追踪表、ADR 和决策日志。
- M0 需求、设计、实现、验收和交接文档。
- Kotlin、Compose、Room 构建骨架，Gradle wrapper 和版本目录。
- 应用名 `Agent`，包名 `com.github.kirer.agent`，唯一 `MainActivity` 和单会话占位界面。
- 单元测试 2 项通过，`lintDebug` 通过，`assembleDebug` 通过。
- 小米 12 真机安装、冷启动、前台 Activity 和截图证据。
- M1 能力探针、能力矩阵、调试专用安全窗口和 WebView 探针。
- 无障碍读树、无障碍点击、通知监听和 RemoteInput 元数据在小米 12 上通过。
- 切后台和 10 秒息屏期间进程存活，强杀后进程结束。
- Release 构建排除探针组件。
- 单会话 Compose 时间线、Room 持久化、任务卡和检查点继续流程。
- 假网关 `ModelGateway`、PII 脱敏、Schema 校验、步骤预算和模型调用账本。
- `/tasks`、`/doctor`、`/cancel` 和占位控制卡。
- M3 的 `AgentNotificationListenerService`、`NotificationDriver`、`PolicyEngine`、`ApprovalManager`。
- `APPROVAL_CARD`、`RECONCILE_CARD`、`DRAFT_CARD` 和批准、拒绝、核对按钮。
- 数据库版本 2 和 `action_executions`，迁移保留 M2 数据。
- M4 的 `ExecutionDriver` 契约、`AccessibilityDriver`、`AgentAccessibilityService`。
- `EchoWindowTracker`、`AdapterRuleBundle`、`RuleBundleHotLoader`、`TakeoverDecider` 和 `VisionFallbackPolicy`。
- M5 的 `ResourceLockManager`、`DependencyScheduler`、`ContextAssembler` 和四层记忆。
- 多活动任务 `SELECTION_CARD`、`/memory` 管理和 `job_traces`。
- M6 的 `SkillValidator`、`SkillRunner`、`SkillDistiller`、`SkillHealing`、`skills` 表和 `/export`。

## 已验证

- Windows 11 环境：JDK 17、Android SDK platform 36、build-tools 36.0.0、Gradle wrapper 8.13。
- `.\scripts\verify.ps1` 退出码 0，`BUILD SUCCESSFUL`。
- APK 包名 `com.github.kirer.agent`，应用标签 `Agent`，版本 `0.1.0`，`compileSdk 36`，`targetSdk 35`。
- 小米 12，型号 `2201123C`，Android 13，MIUI 14，构建号 `V14.0.22.12.5.DEV`。
- 设备冷启动 `Status: ok`，前台 Activity 为 `com.github.kirer.agent/.MainActivity`。
- 无障碍读取节点树 49 个节点，点击目标计数 `3->4`。
- 通知监听活动通知 13 条，动作 1 个，RemoteInput 动作 1 个。
- WebView 测试文本可读，节点 16 个，可点击节点 1 个。
- `DisplayManager.createVirtualDisplay` 创建私有 320x240 虚拟屏成功并释放。
- `scripts/probe-keepalive.ps1` 在 HOME、10 秒息屏和亮屏后 PID 不变；强杀后 PID 为空。
- 探针结束后已恢复设备原有无障碍和通知监听设置。
- 单会话真机闭环：`M2 checkpoint test` 创建后为 `CHECKPOINTED`，强制停止并重开后仍保留，点击继续后 `SUCCEEDED`。
- Room 行数：初始检查点状态 `session_items=4 task_events=3 task_checkpoints=1 model_calls=1`；完成后 `session_items=5 task_events=5 task_checkpoints=1 model_calls=2`。
- `/tasks` 显示 `M2 checkpoint test · SUCCEEDED · 任务已完成（假网关）`。
- `/doctor` 输出当前设备、无障碍、通知监听、Shizuku、能力摘要和未验证项。
- 第二个自然语言输入被单活动任务规则拦截；`/cancel` 将 `cancel test` 设为 `CANCELLED`。
- seed RUNNING 后启动恢复出现 `TASK_RECOVERING` 并完成任务。
- 11 项单元测试通过，Debug 和 Release 构建通过。
- 通知监听和 RemoteInput 元数据通过 `/notifications` 和 `/reply 0 hello` 进入审批卡。
- 点击批准并发送后 `DISPATCHED_UNKNOWN`，本地回复接收器收到 `hello`，点已发送后 `CONFIRMED`。
- TOCTOU：取消通知后批准，状态 `ABORTED`，reconcile `NEEDS_RECONCILIATION`，不产生回复。
- 无 RemoteInput 的测试通知进入 `DRAFT_CARD` 并显示打开目标 App 按钮。
- 14 项单元测试通过，Debug 和 Release 构建通过。
- `/m4probe` 真机输出：`driver=accessibility available=true`、`connected=true root=true`、`nodes=30 clickable=3`、`package=com.github.kirer.agent expectedTextFound=true`、`verify=true`。
- 21 项单元测试通过，Debug 和 Release 构建通过。
- M5 真机：`task one` CHECKPOINTED 后输入 `cancel` 出现 2 个选项的选择卡；点击 `取消：task one` 后只有该任务 CANCELLED。
- `/memory add note1` 保存成功，`/memory` 显示 `4c4affaa · SEMANTIC · user · note1`，`/memory forget 4` 删除。
- 26 项单元测试通过，Debug 和 Release 构建通过。
- M6 真机：`/skills demo` 创建 SKILL_CARD，DRY_RUN executed=[0,1] blockedAt=2；批准后 ACTIVE。
- `/export` 生成 `agent-diagnostics-latest.json`（937 字节），敏感扫描通过。
- 31 项单元测试通过，Debug 和 Release 构建通过。

## 未验证或已知限制

- Android 15 和 HyperOS 专项能力未验证。当前只有 Android 13、MIUI 14 设备。
- Shizuku 未安装，标记 BLOCKED。
- Android 13 上 `FLAG_SECURE` 自动识别未验证。截图被阻断，但无障碍树仍可读。
- 真实第三方通知回复发送未验证，M1 只验证 RemoteInput 元数据。
- WebView 节点可读只代表当前测试页面和系统 WebView 版本，不代表所有 WebView、Flutter 或 Canvas 页面。
- GitHub Actions 工作流尚未在远端运行。
- POSIX 脚本已通过 Git sh 语法检查，尚未在 macOS 或 Linux 实机运行。
- Room 只有依赖和构建接线，业务 schema 与迁移在 M2 落地。
- 真实模型网络调用未实现。当前只有 DSH 路由，Android 应用后续使用可配置端点和假网关测试。
- 远端 Git 仓库尚未配置。
- `/approvals`、`/skills`、`/memory`、`/profiles`、`/export` 仍为占位卡。
- 审批、通知和 GUI 执行尚未实现，属于 M3 到 M6。
- M3 只验证本地测试通知的 RemoteInput 回复，真实第三方 App 回复未验证。
- `FINANCIAL`、`DESTRUCTIVE` 等高风险动作只有策略单元测试，没有执行实现。
- M4 的 Echo 判定和规则包回滚只有单元测试，没有真实用户触控时序测量。
- 规则包签名是 SHA-256 内容摘要占位，不是真实公钥签名。
- 没有真实第三方 App 适配器；VISION 未接入真实 VLM。
- M5 的步骤仍由 Mutex 串行，不是并行执行；Echo 用户介入尚未接到 `PAUSED_BY_USER`。
- 记忆的 `sensitive` 字段已预留，Keystore 加密未实现。

## 下一步

全阶段交付完成。未完成的方案全量生产验收项见 docs/final-acceptance.md。

## 复现命令

```powershell
.\scripts\check-env.ps1
.\scripts\verify.ps1
adb install -r app\build\outputs\apk\debug\app-debug.apk
adb shell am start -W -n com.github.kirer.agent/.MainActivity
```

证据见 [M6 ACCEPTANCE.md](phases/M6-skill-diagnostics/ACCEPTANCE.md)、[M5 ACCEPTANCE.md](phases/M5-concurrency-memory/ACCEPTANCE.md)、[M4 ACCEPTANCE.md](phases/M4-accessibility-driver/ACCEPTANCE.md)、[M3 ACCEPTANCE.md](phases/M3-notification-approval/ACCEPTANCE.md)、[M2 ACCEPTANCE.md](phases/M2-single-session-mvp/ACCEPTANCE.md)、[M1 ACCEPTANCE.md](phases/M1-capability-probes/ACCEPTANCE.md) 和 [M0 ACCEPTANCE.md](phases/M0-engineering-baseline/ACCEPTANCE.md)。
