# M25 交接

## 当前状态

应用搜索（ADR-0025）与 dsh-Go 借鉴项（T01–T66）均已完成并提交。179 项单测通过，lintDebug、assembleDebug 通过；小米 10（a93f43d8，Android 12）冷启动冒烟通过。

- 应用搜索：指定已授权应用的公开查询（AppQuery/VirtualSearch/BrowserSearch/ExecutionRisk）。
- dsh-Go 借鉴：虚拟屏严格 flags + 按版本/权限兼容、SafetyGuard、ReconnectBackoff、三档应用名单（不碰/每步确认/照常）、每步确认走审批卡、空闲 3 分钟自动结束、熄屏即停、TakeoverDecider 接管、job_traces 操作记录、资源锁调度器、对话字号 8–32、技能三次不灵自动停用，以及多轮审查修复的隐私/一致性/竞态问题。
- 证据与逐项验收：[ACCEPTANCE-dsh-go-borrow.md](ACCEPTANCE-dsh-go-borrow.md)；分析：[docs/research/dsh-go-analysis.md](../../research/dsh-go-analysis.md)；决策：ADR-0025、ADR-0026。

## 已验证

- `./gradlew testDebugUnitTest`：179 项通过（需本机离线仓库镜像；Maven Central 直连 TLS 失败）。
- `lintDebug`、`assembleDebug` 通过。
- 小米 10 真机：虚拟屏三档创建（displayId 16–20）、launchPackage 派发、锁屏守卫、T19/T20/T21 两轮组件复测；T42–T66 只做冷启动冒烟（2129ms）。

## 未验证

- T09–T66 大部分为单测/组件级验证；审批卡点击、通知真实派发、Keystore 加解密、熄屏时序等未逐项真机端到端验证。
- 虚拟屏 IME 隐藏在 Android 12 被隐藏 API 拒绝（已知限制）。
- 兼容路径（旧系统）没有焦点隔离。
- 内置保护名单只有 `com.android.systemui`；自定义禁用名单与「保护应用授权」的设置入口已做（T09），但未真机验。

## 下一步

- 继续按审查发现收敛；真机逐项验证 T42–T66。
- 在支持焦点标志的新系统上复测严格路径。
