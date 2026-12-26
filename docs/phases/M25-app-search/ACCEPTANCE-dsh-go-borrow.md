# dsh-Go 借鉴项验收记录 · 2026-12-26

来源：[docs/research/dsh-go-analysis.md](../../research/dsh-go-analysis.md)。执行：Codex（多 Agent 调度器派发），中枢独立验收。任务均在 `.multi-agent/queue.json`（本地，不提交）。

## T01 虚拟屏 flags：按用途分档 + 严格解析 + 隐藏输入法

- 文件：`app/src/main/java/com/github/kirer/agent/execution/VirtualDisplaySession.kt`、`app/src/test/java/com/github/kirer/agent/execution/DisplayPurposeTest.kt`
- 内容：新增 `DisplayPurpose` 三档（TASK/MAINTENANCE/PROBE）；flag 逐个反射解析，任一失败抛 `displayUnsupported`，不静默降级；`setImePolicyHide` 反射调用，失败忽略；`displayId<=0` 或创建失败回滚并关闭 ImageReader；`start(purpose)` 新增，`start()` 默认按 `accessibleDisplay` 选档，保留一次性搜索的销毁保护。
- 验收：`./gradlew testDebugUnitTest` 通过（当时 78 项，0 失败）。

## T02 安全守卫 + 重连退避（独立组件）

- 文件：`execution/SafetyGuard.kt`、`execution/ReconnectBackoff.kt`、`execution/SafetyGuardTest.kt`、`execution/ReconnectBackoffTest.kt`
- 内容：SafetyGuard 复用 `PolicyEngine.evaluate` 与 `AppAccess.eligible`；锁屏/无效包/自定义禁用/内置保护未授权 → DENY；`allowProtected` 只解除内置保护，不覆盖自定义禁用。ReconnectBackoff：0.5→1→2→4→8 秒，最多 5 次；连续健康 10 秒清零；重复 `onConnected` 不重启窗口。
- 验收：全量 `testDebugUnitTest` 84 项，0 失败。

## T03 安全守卫接入虚拟屏执行链路

- 文件：`execution/VirtualDisplaySession.kt`、`policy/PolicyEngine.kt`、`execution/VirtualDisplayAccessTest.kt`
- 内容：`PolicyEngine` 新增 `ACTION_VIRTUAL_DISPLAY_CONTROL`（ALLOW/LOCAL_WRITE）；新增 `VirtualDisplayAccess` 门，`permitted()` 走 SafetyGuard（锁屏、未授权拒绝；内置保护 `com.android.systemui` 默认拒绝）；`launchWeb`/`launchPackage`/`gesture` 三处派发前经 `access.dispatch`。
- 验收：`./gradlew testDebugUnitTest --rerun-tasks` 87 项，0 失败。新增 3 条回归测试中 2 条在修复前复现了漏拦截（会话中途锁屏、普通授权放行受保护包）。

## T05 真机验证（2026-12-26 至 27）

小米 10（a93f43d8，Android 12 / API 31，targetSdk 35）。设备 base.apk 和本地 app-debug.apk 的 SHA-256 均为 `054ae27625fd428eac2d5a6eb7d50540108c520cfe1caffeb9f51387c744a2f7`。通过 JDWP 在已装应用进程内执行临时探针，未替换 APK、修改授权或放宽隐藏 API 限制。

### T01 创建失败，已定位 displayUnsupported

两轮调用 `VirtualDisplaySession.start(purpose)`，TASK、MAINTENANCE、PROBE 均返回 `IllegalStateException("displayUnsupported")`。首个原因是 `DisplayManager.getDeclaredField("VIRTUAL_DISPLAY_FLAG_SUPPORTS_TOUCH")` 抛出 `NoSuchFieldException`。同进程 logcat 显示 `max-target-o, reflection, denied`，确认系统限制反射访问。单独读取 TRUSTED 也被拒绝（`blocked,test-api, reflection, denied`），OWN_FOCUS 和 STEAL_TOP_FOCUS_DISABLED 也不可见。

严格解析在创建 ImageReader 和调用 createVirtualDisplay 前结束。未得到 displayId，未执行 setImePolicyHide，IME 隐藏未验证。复查 dumpsys display 无 AgentVirtualScreen。保留严格失败行为。

### T03 同一会话的派发前守卫通过

从同一个 VirtualDisplaySession 取得实际 VirtualDisplayAccess，使用已授权的 com.xunmeng.pinduoduo 调用 permitted 和 dispatch。派发动作仅计数，未启动目标应用。按休眠键后再唤醒并解除无密码锁屏，每次用 dumpsys window policy 核对 showing。

| 状态 | isKeyguardLocked | isDeviceLocked | permitted | dispatch 回调次数 |
| --- | --- | --- | --- | --- |
| 初始解锁 | false | false | true | 1 |
| 锁屏 | true | false | false | 0（check 抛出 IllegalStateException） |
| 恢复解锁 | false | false | true | 1 |

本机 secure=false，覆盖了仅 Keyguard 生效的路径。未覆盖凭据锁定。当前 diff 中 launchWeb、launchPackage 和 gesture 的外部派发均调用该守卫，因无可用虚拟屏，三条完整链路未实测。已移除临时探针文件和调试端口转发。

## T04 ReconnectBackoff 接入模型/网关重连

- 文件：`app/src/main/java/com/github/kirer/agent/orchestrator/OrchestratorAgent.kt`
- 内容：`model()` 改用 `completeWithBackoff(request)`，复用 `ReconnectBackoff`（0.5→1→2→4→8s，最多 5 次；成功后 `onConnected`，连续健康 10s 清零）；保留原瞬时错误判定（SocketTimeout / HTTP 429,500,502,503,504），401 与协程取消不重试；退避状态按实例共享，`synchronized` 保护。
- 验收：全量 `testDebugUnitTest --rerun-tasks` 87 项，0 失败。

## T06 Android 12 隐藏 API 兼容（后续）

- 文件：`execution/VirtualDisplaySession.kt`、`execution/DisplayPurposeTest.kt`
- 内容：`DisplayPurpose.platformFlags(sdk, resolve)`；API 31 用经真机 framework.jar 核实的 `SUPPORTS_TOUCH=64`、`TRUSTED=1024`、`DESTROY_CONTENT_ON_REMOVAL=256` 常量，其余必需 flag 仍严格反射；缺失时抛 `displayUnsupported` 并列出缺失项。`DisplayPurposeTest` 增至 5 例。
- 验收：全量 `testDebugUnitTest --rerun-tasks` 89 项，0 失败。

## T07 按系统版本兼容（用户已决定：都兼容）

- 文件：`execution/VirtualDisplaySession.kt`、`execution/DisplayPurposeTest.kt`
- 内容：`DisplayPurpose.platformFlags(sdk, canAddTrustedDisplay, resolve)`：`sdk >= 35` 且应用有 `ADD_TRUSTED_DISPLAY` 权限走原严格 flags；其余走兼容组合（`PUBLIC | OWN_CONTENT_ONLY` [+`DESTROY_CONTENT_ON_REMOVAL`=1 shl 8] [+`PRESENTATION`]）。
- 真机验证（用户确认「不同系统版本不同兼容都要可用」后）：
  - 小米 10 / Android 12 API 31：三档成功创建 displayId 16、17、18。
  - HyperOS 4 模拟器 / Android 17 API 37（`emulator-5580`，M610BB）：严格路径创建 9、10、11；模拟无权限的兼容路径 12、13、14。
  - 两台释放后均无残留 `AgentVirtualScreen`。
- 验收：全量 `testDebugUnitTest --rerun-tasks` 89 项 0 失败；Debug APK 可构建。
- 未验证：模拟器拒绝装 debug APK（`INSTALL_FAILED_USER_RESTRICTED`），API 37 普通应用身份未安装实测；虚拟屏内完整搜索/派发、IME 隐藏未验。兼容路径没有焦点隔离（用户接受此代价）。

## T08 小米 10 兼容路径复测（2026-12-27）

Android 12 / API 31，已解锁。设备 base.apk 与本地 app-debug.apk 的 SHA-256 均为 `95d667a6d64d4888b380d117e33ab1b388a4835ad2d51d37b531261c7a106358`。通过 JDWP 在已装应用进程中调用实际会话方法，未修改授权或隐藏 API 限制。两轮均设置 `accessibleDisplay=true`、`captureFrames=false`，由 `start()` 选择 MAINTENANCE 兼容组合。

**IME 隐藏调用失败。** 每轮创建后对同一 displayId 再调用一次 `setImePolicyHide`，均得到 `NoSuchMethodException: android.view.IWindowManager.setDisplayImePolicy [int, int]`。同进程 logcat 每轮两次记录 `IWindowManager;->setDisplayImePolicy(II)V (blocked, reflection, denied)`。系统在反射查找时拒绝访问，未执行策略写入。`start()` 按设计用 `runCatching` 忽略异常，创建成功不能证明 IME 已隐藏。未触发输入框验证默认键盘行为。

**虚拟屏派发通过。** 两轮启动前均无拼多多活动记录。`launchPackage("com.xunmeng.pinduoduo")` 经授权检查、Shizuku 和前后落屏检查均返回成功（Unit）。独立检查 `dumpsys activity activities`，00:28:51 与 00:29:05 两轮的 MainFrameActivity 分别仅在 Display #19（t709）和 #20（t710），主屏 #0 均无该活动。每轮 `stop()` 后均无 AgentVirtualScreen 或目标活动残留，主屏焦点为 MIUI 桌面。调试端口转发已移除。

## T09 三档应用名单落地（2026-12-27）

- 文件：`data/settings/AppSettings.kt`（`AppRule`/`AppRules`/`appRules` 持久化）、`execution/SafetyGuard.kt`（`confirmEach` 参数）、`execution/VirtualDisplaySession.kt`（VirtualDisplayAccess 读 rules）、`ui/settings/AppAccessPage.kt`（三档设置 + 放宽二次确认）、两个测试。
- 内容：每个 App 可设 **不碰 / 每步确认 / 照常**；可对内置保护名单按包 `allowProtected`；`VirtualDisplayAccess` 把 `customDenied`/`allowProtected`/`confirmEach` 真正传进 `SafetyGuard`。
- 验收：93 项单测（+4）0 失败，lintDebug、assembleDebug 通过。未真机验 UI。

## T10 「每步确认」经会话审批卡（2026-12-27）

- 文件：`execution/VirtualDisplaySession.kt`、`policy/ApprovalManager.kt`（`requestDisplayStep`）、`ui/session/{Progress,SessionViewModel,SingleSessionScreen}.kt`、`VirtualDisplayAccessTest.kt`。
- 内容：`permitted()` 不再把 `REQUIRE_APPROVAL` 折叠成 false。设了「每步确认」的包：`permitted()` 走 `ApprovalManager.requestDisplayStep` 发审批卡，批准后单次放行并复核 displayId/target；新增 `waitingForStep` 状态。修前新增测试断言失败（复现），修后通过。
- 验收：96 项单测（+3）0 失败。未真机验审批卡点击链路。

## T11 空闲 3 分钟自动结束任务（2026-12-27）

- 文件：`runtime/TaskIdleTimeout.kt`（新）、`runtime/RuntimeManager.kt`、`runtime/VirtualSearch.kt`、`runtime/BrowserSearch.kt`、`orchestrator/OrchestratorAgent.kt`、`execution/VirtualDisplaySession.kt`、`runtime/TaskIdleTimeoutTest.kt`（新）
- 内容：`idleRemainingMs` 纯函数 + `TaskIdleTimeout` 协程上下文元素 + `recordTaskActivity()`；连续 180000ms 无活动结束任务，有效操作重置计时（模型响应/子任务进展/成功的虚拟屏操作/逐步审批通过；普通轮询不算），原 900000ms 总超时保留。
- 验收：101 项单测（+5）0 失败。未真机三分钟空闲实测。

## T12 TakeoverDecider 接进虚拟屏读取链路（2026-12-27）

- 文件：`execution/ScreenControl.kt`（`awaitTakeover`）、`execution/DisplayGuard.kt`、`runtime/VirtualSearch.kt`、`runtime/BrowserSearch.kt`、`execution/TakeoverPolicyTest.kt`
- 内容：`TakeoverDecider` 之前是死代码（从未被调用）。现于虚拟屏读取（搜索/导航/浏览器）后调用 `TakeoverDecider.decide`：命中登录/验证码/支付/CAPTCHA/FLAG_SECURE → 交还用户（`manual=true` + 提示文案），交还后重读。
- 验收：104 项单测（+3）0 失败。未真机端到端验。

## T13 job_traces 操作记录接上（2026-12-27）

- 文件：`orchestrator/OrchestratorAgent.kt`、`GraphTest.kt`
- 内容：`job_traces` 表之前从未被写入（`appendJobTrace` 无调用方）。现普通步骤与 WRITE 分支都写一条：只记操作类型固定摘要（处理文本/查询信息/操作应用/安排提醒/写入外部服务）+ 开始/跳过状态，**不含屏幕原文、输入参数**；TTL 24h。
- 验收：105 项单测（+1）0 失败。未真机 Room 读写验证。

## T14 资源锁调度器接上（2026-12-27，Codex 提交 1374c5a）

- 文件：`scheduler/ResourceLockManager.kt`、`orchestrator/OrchestratorAgent.kt`、`runtime/VirtualSearch.kt`、`AgentApplication.kt`、`ResourceLockManagerTest.kt`
- 内容：`tryAcquire`/`readyDependents` 之前没人调用 → 整个资源锁是死代码。现在 VirtualSearch 的私有 Mutex 换成 `ResourceLockManager`（`GUI_FOREGROUND`）；抢不到锁的任务进入 `WAITING_RESOURCE`，释放后 `readyDependents` FIFO 唤醒。
- 验收：107 项单测（+2）0 失败。

## T15 小米 10 真机冒烟（2026-12-27）

设备为 Mi 10（umi，a93f43d8，API 31）。初始工作区干净，HEAD 09a5227 相比 1374c5a 仅更新验收文档。默认仓库下 KSP 2.2.21-2.0.5 在线、离线均解析失败，使用本机已有的阿里云仓库初始化脚本和离线缓存后 assembleDebug 通过。用 sh 调用无执行位的 gradlew，未改工程配置。adb install -r 成功，MainActivity 冷启动 Status ok，耗时 2519 ms。本地与设备 base.apk 的 SHA-256 均为 `6986c18789318ea18f526841b7442a1a69b98f4c3d99884cd3d8d092855804fb`。强制重跑 testDebugUnitTest，107 项通过，失败、错误、跳过均为 0。

### T09 设置界面

从设置 → 权限管理 → 应用访问权限，首项原为「照常」。依次切换至「每步确认」「不碰」「照常」，每次均强制停止应用、冷启动、重新进入列表，三次回读均符合预期。恢复「照常」时出现「放宽应用限制？」并二次确认。未改授权开关。

发现非阻塞文案问题。选「每步确认」后，AppAccessPage.kt:188 固定显示「尚未接入逐步审批，自动操作将被拦截。」该分支只判断规则值，未反映已接入的审批逻辑。按冒烟范围保留源码。

### T10–T14 设备组件验证

临时测试包安装被 MIUI 拒绝（INSTALL_FAILED_USER_RESTRICTED）。改用 adb shell 的独立 app_process，加载设备上已安装的 base.apk 和临时测试 DEX。合成输入，Room 使用内存库，SQLite 兼容参数仅在探针进程内初始化。未操作第三方应用或真实审批。

| 项目 | 真机操作与结果 |
| --- | --- |
| T10 每步确认 | 给模拟已授权包设置 confirmEach，VirtualDisplayAccess 返回 REQUIRE_APPROVAL。authorize 回调调用 requestDisplayStep，观察到 APPROVAL_CARD，标题为「每步确认」，含 step: 标识和虚拟屏 42。请求仍在等待，取消测试协程。 |
| T11 空闲超时 | TaskIdleTimeout.run 执行 181 秒无活动等待，实测 180025 ms 返回 null。另用可控时钟验证第 179999 ms 记录活动可重置，达到 180000 ms 后记录活动不能复活。 |
| T12 接管与交还 | 登录、验证码、支付、captcha 和安全窗口分别命中 LOGIN、OTP、PAYMENT、CAPTCHA、FLAG_SECURE。ScreenControl.awaitTakeover 挂起并置 manual，handBack 后恢复、清空提示，generation 累计增加 5。普通文本未触发。 |
| T13 job_traces | Step.startTrace 经 AgentRepository 写入 Room 再按 jobId 读回，SCREEN、WRITE 和跳过的 LOOKUP 均与原记录相同。核对固定摘要及跳过状态。SCREEN 有效期 86400000 ms，模拟超过到期点 1 ms 后清理 1 条。 |
| T14 资源锁 | 创建运行中的父任务和 3 个子任务，协程竞争 GUI_FOREGROUND，每次转换均写入 Room 并回读。1 持锁时 2、3 依次 WAITING_RESOURCE，1 退出后 2 恢复 RUNNING 并独占执行，2 退出后 3 恢复 RUNNING 并执行。 |

未覆盖实际任务的卡片渲染、真人点击与单次放行、空闲结束后的任务状态、真实窗口交还重读、生产库落盘和多应用并发操作。

## 还不完成

- 小米 10 未验证 gesture 和完整搜索，IME 隐藏策略写入受系统限制。API 37 未验证派发和 IME。
- 内置保护名单目前只有 `com.android.systemui`，其余需产品确认。
- T10 真人审批卡点击链路仍待验证。

## T16 修正过时提示（2026-12-27）

- 文件：`ui/settings/AppAccessPage.kt`
- T10 已接入每步确认审批卡，设置页文案仍说「尚未接入逐步审批」，改为「每步自动操作前，请在会话中的审批卡片上确认。」
- 验收：107 项单测通过。

## T17 对话字号设置（2026-12-27）

- 文件：`data/settings/AppSettings.kt`（ChatTextSize）、`ui/session/SingleSessionScreen.kt`（LocalChatFontSize）、`ui/settings/SettingsPages.kt`、`SettingsActivity.kt`、`MainActivity.kt`、`ChatTextSizeTest.kt`
- 内容：设置里可调「主题与字号」8–32、默认 16；先应用系统非线性缩放再乘比例；越界拒绝。
- 验收：109 项单测（+2）0 失败。

## T18 熄屏即停（2026-12-27）

- 文件：`runtime/ScreenOff.kt`（新）、`runtime/RuntimeManager.kt`、`AgentApplication.kt`、`ScreenOffTest.kt`（新）
- 内容：新增 ACTION_SCREEN_OFF 广播监听 + isInteractive 初查；熄屏取消运行中任务，任务卡显示「屏幕已关闭，任务已自动结束。」
- 验收：113 项单测（+4）0 失败。未真机验。

## T19–T21 codex-review 的 P1 修复（2026-12-27）

一次 codex-review（base 816a99f..e533e59）找出 3 个 P1 + 3 个 P2：

- **T19**（c44eae4）：每步审批原本只写固定「cycle」文案。新增 `execution/DisplayStep.kt` 绑定具体动作/窗口/控件/参数摘要，批准后刷新复核目标。115 项单测。
- **T20**：主动接管与自动接管并发死锁（gate 被占 + awaitTakeover 等交还，UI busy 禁用交还按钮）。ScreenControl 改用 CompletableDeferred cycle + generation 统一 enterManual()。117 项单测。
- **T21**：改应用规则 → revoke → 虚拟屏关闭 → CancellationException 向上 → RuntimeManager 重抛但没转终态，任务卡 RUNNING。新增 runScreenTask 事务性 CANCELLED 清理。120 项单测。

还剩 P2 3 个（人工手势审批因返回会话失效、空闲超时与手动操作冲突、熄屏取消不能保证阻止后续滚动）。

## T22–T24 codex-review 的 P2 修复（2026-12-27）

- **T22**（8df0b00）：手势审批由 ScreenControl 持有协程（不再跟随 TaskActivity 组合生命周期），返回会话后审批仍有效。122 项单测。
- **T23**（62a9514）：人工手势协程继承任务 TaskIdleTimeout；人工接管/审批等待期间暂停空闲计时。125 项单测。
- **T24**（3f6182d）：实际派发前复核协程状态/屏幕交互状态/当前授权。127 项单测。

codex-review 的 6 个问题（3 P1 + 3 P2）全部修完。单测 113 → 127。

## T25–T27 第二轮 codex-review 修复（2026-12-27）

- **T25**（0b5d4a1）：T19 审批后未重查页面敏感状态（等待审批期间新增登录/支付提示），现派发前重新扫描，命中转人工接管并废弃审批。
- **T26**（3dddfac）：T22 手势用 CoroutineStart.UNDISPATCHED 可能在 UI 线程跑 Shizuku 阻塞调用；改同步 tryLock 后正常调度 IO。
- **T27**（a5162e0）：手势派发仍存在熄屏竞态；手势协程绑定任务 Job，派发前复核任务存活/屏幕状态/人工控制权。

单测 127 → 132。

## T28 小米 10 真机冒烟（2026-12-27）

通过。HEAD `018b8a0`（含 T27 `a5162e0`），开始时暂存区和工作区均无差异。gradlew 无执行位，改用 `sh gradlew --offline -I /tmp/aliyun.init.gradle.kts testDebugUnitTest --rerun assembleDebug`，沿用本机仓库配置和缓存。构建成功，XML 汇总 132 项，失败、错误、跳过均为 0。

Mi 10（umi，API 31）执行 `adb -d install -r` 返回 Success。本地 debug APK 与设备 base.apk 的 SHA-256 均为 `b5d7b935e550a8c27d2f6ee63ead42d8c0a8a99b01e93d602edf19e45972bbb2`。强停后用 `am start -W` 启动 MainActivity，Status ok，LaunchState COLD，TotalTime 2158 ms，随后确认 MainActivity 为 resumed。

在手机独立 app_process 加载已安装的 base.apk 和临时测试 DEX，使用合成输入和 Room 内存库。以下断言连续两轮通过，每轮限时 8 秒。

| 项目 | 复现条件与每轮实测 |
| --- | --- |
| T19 审批绑定 | requestDisplayStep 生成待审批卡，含输入动作、控件、窗口 7 和输入摘要，无输入原文。取消等待后独立测试 DisplayStep.dispatch，授权回调固定通过，分别改变目标指纹、输入、动作，3 次均抛 StepInvalid，目标不变时模拟执行 1 次。 |
| T20 接管死锁 | begin 持有执行权，主动 take 挂起，再触发 Login 自动接管。交还前主动请求已完成，自动请求仍等待。handBack 后自动请求完成，manual=false，generation=1。100/100 次通过。 |
| T21 取消后状态 | 内存库父任务进入 RUNNING，在 runScreenTask → GraphRunner 中关闭 ScreenControl 再 begin，捕获 Display closed 取消异常。回读父任务和唯一对应任务卡均为 CANCELLED，卡片无 RUNNING 或内部异常信息。 |

未复现三个旧故障。MIUI 初始化独立探针时报告 theme_compatibility.xml 缺失（ENOENT），两轮均继续完成。已清理设备临时 DEX。未点击真实审批、操作第三方应用或从设置撤权，未覆盖完整 UI 链路及 T22–T27 的独立真机场景。

## T29–T30 第三轮 codex-review 修复（2026-12-27）

- **T29**：T25 的 recheckPage 在 Shizuku 权限丢失时 SecureWindow.onDisplay() 返回 false 会放行 → 改为检查失败阻止派发。133 项单测。
- **T30**（ec3311a）：审批后触发人工接管 → awaitTakeover 返回 true → 抛 StepInvalid → 任务直接失败。新增 ReobserveAfterTakeover 信号，交还后废弃旧审批重观察。133 项单测。

## T31–T32 第四轮 codex-review 修复（2026-12-27）

- **T31**：浏览器交还后观察循环没统一用 ScreenRoute.safe()，敏感页（确认订单/转账）可能继续提取 → ScreenControl.awaitTakeover() 统一判定。133 项单测。
- **T32**（4ca4ba1）：T29 无条件要 Shizuku 权限误伤 Debug 自有测试应用 → 仅 Debug + 本应用包名完全匹配才豁免；跨应用严格阻断。135 项单测。

## T33 第五轮 codex-review 修复（2026-12-27）

- VirtualDisplayAccessTest 无条件断言 BuildConfig.DEBUG 为真 → 按 BUILD_TYPE 验证 Debug 放行、Release 拒绝；testDebugUnitTest 与 testReleaseUnitTest 各 135 通过（7b5e66e）。

## T34 技能 failStreak 三次不灵自动停用（2026-12-27）

- failStreak 之前从没被增加过。现技能执行计划带技能身份，任务结束回写 failStreak（与主任务终态同一 Room 事务）；连续三次失败 → SUSPENDED；成功/重新启用清零；暂停后禁止自动复用。137 项单测。

## T35–T37 T34 codex-review 修复（2026-12-27）

- **T35**（e4ae117）：超时/异常时 AssistantResult 无 plan → 技能失败漏计。执行开始时独立保留技能身份，异常结束仍计数。138 项单测。
- **T36**（c32cd63）：direct 分支优先于 reuse 丢技能身份 → 内容一致时继承。139 项单测。
- **T37**（c409e83）：旧检查点没有 skillId → 升级后跳过暂停检查。身份不明的旧检查点拒绝恢复。140 项单测。

## T38 连续重试绕过旧检查点（2026-12-27）

- T37 只读上一轮检查点，第一次重试失败没保存 → 再次重试走直接搜索/重新规划。现沿重试链找最近有效计划检查点（到原始任务为止），继续身份校验（6f12c7e）。142 项单测。

## T39 重试链状态校验（2026-12-27）

- retryCheckpoint 只查目标文本不看任务状态，连续重试可越过 WAITING_USER 等不可重试状态。现统一校验整条重试链。143 项单测。

## T42–T44 memory/notification/diagnostics 审查的 P1 修复（2026-12-27）

一次 executor 只读审查（7 个未碰过的模块）发现 3 P1 + 6 P2 + 3 P3：

- **T42**：/memory 解密后明文写进历史卡片，forget 后仍可读 → 卡片只存记忆 ID，显示时动态读有效记录；清理旧明文卡片。145 项单测。
- **T43**：通知审批未绑定实际目标（指纹缺标题/会话身份）→ 绑定标题/内容/会话标识/发布时间/PendingIntent 身份，同一份最新快照校验+派发。148 项单测。
- **T44**：自动偏好提取把敏感内容标 sensitive=false 进模型 → 整句白名单 + 召回时重新检查。150 项单测。

## T45–T50 审查的 P2 修复（2026-12-27）

- **T45**（e7f8241）：通知标题/回复正文多处明文 → Keystore AES-GCM 加密审批载荷，历史卡只留摘要，消费时清理，旧明文清理。155 项单测。
- **T46**（416c187）：通知监听读全部正文 → 前置过滤，列表不读正文，正文摘要仅在选中时算。157 项单测。
- **T47**（debb072）：通知候选索引不稳定 → 绑定快照的 2 分钟一次性 ID。160 项单测。
- **T48**（49a29d7）：任意 RemoteInput 当文本回复 → 只接受自由文本，其余降级草稿。162 项单测。
- **T49**（4585b46）：手动偏好无条件参与召回 → 要求主题匹配，仅完整匹配的回复风格可跨任务。165 项单测。
- **T50**：诊断导出主线程 IO → Dispatchers.IO + 原子写 + 错误卡。169 项单测。

还剩 P3 三个（单条异常通知导致候选全失、体检未查服务连接状态、诊断导出含设备信息的脱敏声明）。

## T51–T53 审查的 P3 修复（2026-12-27）

- **T51**（23547fa）：单条异常通知导致全部候选消失 → 逐条隔离；区分监听断开/读取失败/空列表。172 项单测。
- **T52**（9a143c4）：DoctorChecker 只查通知授权 → 区分未授权/已授权未连接/已连接。173 项单测。
- **T53**（b99e412）：脱敏声明与实际字段不一致 → 明确披露设备信息与精确时间。174 项单测。

memory/notification/diagnostics 审查的 12 个问题（3 P1 + 6 P2 + 3 P3）全部修完。单测 150 → 174。

## T54–T56 第二轮模块审查的 P1 修复（2026-12-27）

一次 executor 只读审查（model/dispatcher/data/accessibility/probe/background）发现 3 P1 + 6 P2 + 4 P3。

- **T54**（2d7897b，Codex）：默认模型地址 HTTP → 默认强制 HTTPS；仅 Debug 可对白名单显式授权明文。177 项单测。
- **T55**（中枢自己做，Codex 额度用完）：审批后模型配置仍可变 → ModelRequest 加 configSnapshot；网关优先用快照；OrchestratorAgent 按 jobId 存快照并传给子任务。178 项单测。
- **T56**（中枢自己做）：PII 脱敏漏验证码/密码/API key 变体、先截断后脱敏 → 补规则 + 先脱敏再截断。179 项单测。

剩余：6 P2（响应体无上限、Token 预算可失效、取消后提醒仍触发、MCP 写入提前核对卡、已中止通知仍可标已发送、取消模型请求不能断 IO）+ 4 P3（/approvals 显示过期、通知核对卡仍可点、探针误报、无障碍文本点击缺窗口约束）。

## T57–T62 第二轮模块审查的 P2 修复（2026-12-27，Codex 额度用完，中枢自己做的）

- **T57**：模型响应 readText 无上限 → 逐块读，超 4M 字符抛「模型响应过大」。
- **T58**：Token 预算并发可绕过 + usage 缺失按 0 计 → 加锁预留 1400 token；usage 缺失按字符估算、负数视为缺失。
- **T59**：取消主任务后提醒子任务仍触发 → ReminderWorker 检查父任务 CANCELLED 不投递。
- **T60**：MCP 写入提前显示核对卡 → in-flight 标记；进行中不恢复（>2 分钟残留按未知）；finally 里 endWrite 后再显示。
- **T61**：ABORTED 仍可标「已发送」 → reconcileOnce 禁止 ABORTED→CONFIRMED。
- **T62**：取消模型请求不能断 IO → watcher 协程取消时 disconnect。

单测 179 项全过。剩 4 个 P3。

## T63–T66 第二轮模块审查的 P3 修复（2026-12-27，中枢自己做）

- **T63**：/approvals 显示过期审批 → 过滤 expiresAt>now。
- **T64**：核对完成后卡片按钮仍可点 → reconcileOnce 后把 reconcile 卡转为消息。
- **T65**：通知探针读失败仍报 PASS → 要求 error==null 才 PASS。
- **T66**：无障碍文本点击缺窗口约束 → 可校验包名 + 唯一匹配 + 找到目标后才注册回声窗口。

第二轮模块审查的 13 个问题（3 P1 + 6 P2 + 4 P3）全部修完。单测 179。

## T42–T66 真机冒烟（2026-12-27 03:38）

最新 Debug APK 覆盖安装到小米 10（a93f43d8）成功，冷启动 Status ok 2129ms，进程存活，logcat 无本应用 FATAL/Exception。未逐项真机复验 T42–T66 的行为（多为组件/单测覆盖）。


## 联调发现① 自动记忆开关拆分（2026-12-27 03:53，中枢自做）

- 问题：设置 → 记忆只有「提取偏好」一个开关，关闭后既停止提取也停止回忆自动偏好（文档写的是「关闭后停用自动偏好检索」），用户无法「只提取不用在回答里」，也无法「已经提取过、只是暂时不让回答参考」。另外子任务和续跑拿到的是调用瞬间的开关值。
- 改动：`AppSettings` 新增 `autoRecallUse`（键 `auto_recall_use`，默认 true，兼容已有用户），`autoRecall` 仍是总管提取的开关；`OrchestratorAgent` 取 `autoRecall && autoRecallUse`；设置页记忆面板改为两个开关「提取偏好」「回答时参考偏好」。文档同步。
- 验证：179 项单测全过，0 失败；lintDebug、assembleDebug 通过。小米 10（a93f43d8）覆盖安装后：设置 → 记忆页显示两个独立开关；关掉两个后重启 App，两开关状态保持关闭（SharedPreferences 持久化）；再打开两个恢复默认；冷启动 Status ok 843ms，崩溃日志无本应用记录。
- 说明：这是小修单（无新增单测，逻辑仅一行 `&&` + 偏好读写），未跑 codex-review。
