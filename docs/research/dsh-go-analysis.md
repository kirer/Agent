# dsh-Go 项目深度分析与借鉴手册

> 研究对象：[ccch1mneyyy/dsh-Go](https://github.com/ccch1mneyyy/dsh-Go)（AGPL-3.0，核心；`sdk/` 与 `examples/` 为 MIT）
> 分析基线：`main` @ `9a2c6fe`（2026-12-25），本地克隆位于 `/Users/kirer/projects/data/dsh-Go`
> 阅读范围：README、AGENTS.md、docs/architecture.md、docs/design/*、docs/guide/zh/*、Android Kotlin 源码、Flutter Dart 源码
> 文档性质：**外部项目调研 / 可借鉴点清单**，不修改本项目任何既有代码与需求源。

## 0. 一页看懂：这是个什么项目

| 维度 | 结论 |
|---|---|
| 定位 | DeepSeek Harness（DSH）的**第三方移动/桌面客户端**，把 Claude Code、Codex、Antigravity、Gemini CLI、OpenCode、Qwen Code、Goose、Pi 及自定义 ACP Agent 也装进同一个 App |
| 技术栈 | **Flutter（Dart）UI + 纯 Dart 客户端包 + 补丁版 DSH 引擎（Node）**；Android 用 Kotlin（PRoot/direct/tawcroot）、iOS 用 Swift（NodeMobile）、鸿蒙用 ArkTS（同进程 N-API Node）、桌面用 C++/Swift/GTK |
| 仓库体量 | 约 12,948 个文件；`app/` 7,906、`runtime/` 2,310、`packages/` 1,306；`app/lib/ui` 1,016 个 Dart 文件 |
| 版本节奏 | 2026-10-25 建库，两个月内到 `v2.3.3`（12-23），提交 `#4374`；更新极密集，几乎每天发版 |
| 许可证 | 核心 AGPL-3.0；`sdk/`、`examples/` MIT；品牌与素材不在 AGPL 内（`ASSETS.md`） |
| 社区 | 7.8 万+ star、3.2 千+ fork、2,180 open issues；**不接受外部 PR**（`.github/workflows/pr-gate.yml` 自动关闭） |

### 0.1 仓库顶层地图（按职责）

| 路径 | 职责 | 对「我项目」的参考价值 |
|---|---|---|
| `app/lib/` | Flutter 共享界面、状态、领域（Dart） | ★★★★★ UI/状态分层、设计系统 |
| `app/android/` | Kotlin 原生宿主：PRoot、手机操控、无障碍、Shizuku/ADB/root、Skydive | ★★★★★ 虚拟屏、特权通道、H.264 流 |
| `app/ios/` `app/ohos/` `app/windows/` `app/macos/` `app/linux/` | 其它端原生宿主 | ★★★ 跨端通道矩阵 |
| `packages/dsh_client/` | 纯 Dart DSH Web API 客户端（RPC/mux/事件/Transcript） | ★★★★ 协议客户端分层 |
| `packages/dsh_remote/` | 远程传输栈（Relay WS、WebRTC、Noise IK、SSH） | ★★★ 远程连接 |
| `packages/dsh_tavern/` | SillyTavern 兼容纯 Dart 酒馆引擎 | ★★ 角色扮演 |
| `packages/dartssh2/` | vendored SSH 客户端 | ★★ |
| `runtime/` | DSH 运行时构建、锁定、直启、补丁 | ★★★ 引擎生命周期 |
| `runtime/bridge/dsh-go-bridge/` | App ↔ 引擎 HTTP/WS 桥（`/dsh-go/v1/*`） | ★★★★ 桥接协议 |
| `runtime/agent-host/` | 独立外部 agent 进程（自有端口/鉴权/数据目录） | ★★★ 多后端 |
| `runtime/media/dsh-media/` | 捆绑媒体生成插件 | ★★ |
| `runtime/patches/` | 上游 DSH 补丁链（series + pins.json） | ★★★ 引擎补丁治理 |
| `sdk/plugin-kit/` | 原生插件作者 SDK（schema、校验器、视图解析、测试宿主） | ★★★★ 插件体系 |
| `market/` `services/share-worker/` | 插件市场目录、Cloudflare Worker | ★★★ 市场/托管 |
| `docs/` | 架构地图、设计规范、用户指南（中英）、插件/宠物指南 | ★★★★★ **文档组织范式** |
| `tooling/` | 跨端打包、发布、门禁、文档检查 | ★★ |

### 0.2 六条核心数据流（提炼自 `docs/architecture.md` §2）

1. **对话流**：UI → `ChatState` → `DshClient.prompt`；下行 `$events` 经 `DshMux` → `DshClient.watch()` → `ChatTranscript.apply()` → `ChatState` → `ChatList` + `ChatRowsCache`。
2. **原生插件流**：宿主插件按 `sdk/plugin-kit` 注册 → bridge `/dsh-go/v1/{capabilities,inventory,occupancy,contributions,views,invoke,assets,stream,...}` → `app/lib/plugins/native/` 与 `seams/` → `ui/chat/dsh_ui/` 渲染。
3. **手机操控流**：引擎发出 MCP 工具调用 → 三端分叉执行并按任务所有者结算，**失败结果不自动跨路线重放**；Android 走 `PhoneCore/PhoneTasks` → **`SafetyGate`（最终审批门）** → `a11y/`（无障碍+OCR）/ `background/`（Shizuku/ADB 虚拟屏）/ `shell/`。
4. **伙伴/门廊/鲸屿流**：`companion_agent_state` + `app/lib/companion/` ↔ bridge `/dsh-go/v1/companion/*` ↔ Worker 盲信箱。
5. **多主机与远程流**：`hosts_state` + `connection_state` 统一收口到 `activeConnectionProvider`；隧道按「一次调用/订阅/可重读只读」分开。
6. **语音/媒体 & 本地引擎生命周期**：原生层是唯一事实源（Android `RuntimeController.kt`、iOS `EngineChannel.swift`、OHOS `RuntimeController.ets`），Dart 仅镜像 `dsh/runtime/events`。

### 0.3 对 Agent 项目最值得先看的三件事

- **安全门是单一真源**：手机操控所有动作最终过 `SafetyGate`；Skydive 另有 `SkydiveSafetyGuard` 复用同一套 `SafetyRules`。
- **特权通道显式化**：五种通道 `off / shizuku / sui / root / adb`，推荐只是提示，**必须用户选择才变更状态**。
- **虚拟屏不是「隐藏窗口」而是真 `VirtualDisplay`**：带严格 flags、IME HIDE、防焦点窃取、专属 H.264 编码与令牌鉴权流。

---

## 1. 虚拟屏（后台屏 / 不打扰虚拟屏）与 Skydive 实时控屏

这是项目**最近更新的重点**（2026-12-22 `d54cf99`「Skydive 实验室进主线」、12-23 `da15c4d`「保存操控权限并加入后台屏悬浮预览」）。需要先厘清两个容易混淆的概念：

| 概念 | 是什么 | 关键代码 |
|---|---|---|
| **虚拟屏 / 后台屏 / 不打扰虚拟屏** | Android `VirtualDisplay`：应用跑在一块**屏幕外的独立显示屏**上，用户照常用主屏；由 Shizuku/Sui/root/自连 ADB 特权通道创建 | `app/android/.../phone/background/PrivilegedDisplayCore.kt`、`BackgroundDisplay.kt`、`BackgroundDisplayPurpose.kt` |
| **Skydive** | 实时「看屏控屏」：把所选屏幕（后台虚拟屏 / 主屏）以 H.264 共享给**远端实时模型**（ChatGPT 实时接口），模型发回点击/滑动/标注/语音指令，本地执行 | `app/android/.../phone/skydive/SkydiveController.kt`（2,787 行）等 40 个文件 |

Skydive 的三种操控方式（`SkydiveCaptureMode`，Dart 侧 `app/lib/phone/skydive/skydive_channel.dart:23-25`，Kotlin 侧 `SkydiveController.kt:2764-2766`）：

| 模式 | 采集 | 注入 | 是否需要特权通道 | 说明 |
|---|---|---|---|---|
| `background_virtual`（后台屏） | 独立 `VirtualDisplay` + 硬件 H.264 | 特权 InputManager 打到该 displayId | 是（Shizuku/ADB/Root） | 不打扰，用户照常用主屏；**默认** |
| `main_privileged`（主屏） | App 侧 `MediaProjection` | 特权 `InputManager` 打 `Display.DEFAULT_DISPLAY` | 是 | 操作眼前的屏幕 |
| `main_a11y`（主屏·无障碍） | App 侧 `MediaProjection` | 无障碍服务 | 否（需无障碍） | 也是眼前屏幕，不用 Shizuku |

### 1.1 虚拟屏是怎么被「造」出来的（核心）

`PrivilegedDisplayCore.kt` 的 `createDisplay()`（约 880-935 行）：

1. 尺寸：`shortSide = request.getInt(SHORT_SIDE, 720).coerceIn(360, 1080)`，`aspectW/ASPECT_H` 默认 9:20；也可用 `VIEWPORT_PRESET` 预设；`BackgroundPolicy.displaySize(...)` 计算宽高。
2. 先 `ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)`，挂到 `pendingReader`，失败即回滚。
3. **flags 逐个反射解析**（`DisplayManager.VIRTUAL_DISPLAY_FLAG_*`），任何一个解析失败直接 `Fault("displayUnsupported")`——**绝不在旧 ROM 上静默造一个抢焦点的屏**；且**故意不请求 `SECURE`**，让受保护内容保持受保护。
4. `displays.createVirtualDisplay("dsh-background", w, h, 320, ir.surface, flags)`；`displayId <= DEFAULT_DISPLAY` 判不支持。
5. `setImePolicyHide(displayId)`：**把虚拟屏的输入法藏起来，不抢主屏键盘**。
6. 异常时 `display.release()` + `reader.close()` 清理，避免占住下一次打开。

flag 组合在 `BackgroundDisplayPurpose.kt`（全文件 14 行）：

```kotlin
fun flags(resolve: (String) -> Int): Int {
    val common = listOf("PUBLIC", "OWN_CONTENT_ONLY", "SUPPORTS_TOUCH", "TRUSTED", "OWN_FOCUS",
        "STEAL_TOP_FOCUS_DISABLED").fold(0) { bits, name -> bits or resolve(name) }
    if (this == TASK) return common
    val maintenance = common or resolve("DESTROY_CONTENT_ON_REMOVAL")
    return if (this == INPUT_PROBE) maintenance or resolve("PRESENTATION") else maintenance
}
```

- `PUBLIC` + `OWN_CONTENT_ONLY` + `SUPPORTS_TOUCH` + `TRUSTED` + `OWN_FOCUS` + `STEAL_TOP_FOCUS_DISABLED`：只承载自己的任务、可触摸、有自己焦点、**不偷主屏焦点**。
- 三种用途枚举：`TASK`（任务内容要扛住意外移除）、`INPUT_PROBE`（输入探测，带 `PRESENTATION`）、`TARGET_SELF_CHECK`（维护类，可丢弃，带 `DESTROY_CONTENT_ON_REMOVAL`）。
- 借鉴点：**按用途分 flag，而不是一套 flag 打天下**；维护屏用 `DESTROY_CONTENT_ON_REMOVAL` 保证可丢弃。

### 1.2 虚拟屏的驱动层（BackgroundDisplay）

`BackgroundDisplay.kt`（1,602 行）是后台屏的 `PhoneDriver`（屏幕 id `b<n>`）：

- 文件头注释写明契约：**「UI 选择绝不路由操作」**（`UI selection never routes operations`），所有调用由桥串行化，**从不重试已派发动作**。
- 通过 `BackgroundDisplayIo<PrivilegedChannel>` 持有资源与 `ownerToken`；`BackgroundControl` 清理时封存 driver 并保留资源直到释放被确认（`BackgroundDisplayRelease.kt`）。
- 配套：`BackgroundCoordinateBaseline.kt` / `BackgroundCoordinateTarget.kt` / `BackgroundCoordinates.kt`（坐标基线）、`BackgroundTargetMatch.kt`、`BackgroundTree.kt`（控件树）、`BackgroundLocalOcr.kt`（本地 OCR）、`BackgroundPreview*.kt`（预览流）、`BackgroundPolicy.kt`（视口/策略）。

### 1.3 虚拟屏的实时视频流（Skydive 的「屏」）

`SkydiveStreamSession.kt`（1,554 行）是跑在**特权进程（shell/root uid）**里的 Skydive 会话，不进入 OwnerScopes、不碰普通任务屏锁。文件头注释说明两种特权模式：

- `background_virtual`：**专用 `VirtualDisplay` + 硬件 H.264 `MediaCodec`**，把 Annex-B 帧经**双栈链路**（抽象 `LocalServerSocket` + `127.0.0.1` TCP 兜底 SELinux EACCES）送出，**一次性 32 字节常量时间令牌鉴权**。
- `main_privileged`：不分配虚拟屏/编码器（视频来自 App 侧 `MediaProjection`），直接向 `Display.DEFAULT_DISPLAY` 注入 `InputManager` / `IClipboard` / ATMS 操作。

可调参数（`SkydiveController.kt:2802-2809`）：`DEFAULT_FPS=20`、`DEFAULT_BITRATE=2_500_000`、`DEFAULT_ONCE_MAX_DURATION_SEC=180`、`DISCONNECT_GRACE_MS=7000`、`CONFIRM_TIMEOUT_MS=60000`、`ICE_GATHER_TIMEOUT_MS=5000`、`MAX_VIDEO_FRAME_BYTES=8MB`、`DEFAULT_MAX_LONG_EDGE=1056`；`SkydiveStreamSession` 里 `fps` 限 `[5,60]`、`bitrate` 限 `[400k, 12M]`。

还有 `SkydiveShellSettings.kt`：解决 **shell 身份 `app_process` 没有 AMS 记录导致 `Settings` 查询抛 SecurityException** 的 ROM 兼容补丁——用反射走 `getContentProviderExternal("settings")` 的 provider 安装/释放，只在特定堆栈命中时兜底，并明确注释「失败的尝试已释放编码器与屏，**绝不重放输入或启动应用**」。

### 1.4 Skydive 的协议与命令集

`SkydiveProtocol.kt`（1,106 行）定义一切：

- 握手：`SkydiveHandshakeClient`，`DEFAULT_SD_URL = "https://chatgpt.com/realtime/sd"`，`User-Agent: DSH-Go/<版本> (Android) SkydiveEvents/1`；模型 `sd-fast` / `sd-ultrafast`；`resolveModel()` 校验 slug 正则 `^[a-z0-9][a-z0-9_-]{0,63}$`。
- 凭据 `SkydiveCredentials` 的 `toString()` **脱敏**（`accessToken=<redacted>`），类注释声明：**token 只在内存里用于握手，绝不写日志/落盘/回显**。
- `SkydiveCoord` 支持**绝对 / 相对 / 标量**三种坐标，`SkydivePoint`/`SkydiveSize`。
- `SkydiveCommand` 覆盖极广：`Move/Click/Drag/Release/Scroll/Sleep/Press/Text/Stop/Wait/Fling/Pinch/LongPress/Gesture/LaunchApp/TapText`；**标注系列** `DrawRect/DrawCircle/DrawArc/DrawAngle/DrawLine/DrawPolyline/DrawPlatter/DrawLabel/DrawInk/ClearAnnotations`；**任务生命周期** `Confirm/CancelConfirmation/Hangup/TaskActivate/TaskFinish/TaskDismiss`。
- 服务端事件 `SkydiveServerEvent`：`SessionCreated/InputAccepted/ComputerCommands/ComputerLabelUpdated/AudioClear/SafetyStarted/SafetyFinished/TelemetryReport/Error/SessionClosed`。
- 结果回执 `SkydiveCommandResult(status, timestamp, code)`：`succeeded` / `failed`。
- 约束：`MAX_TEXT_CHARS=512`、`MAX_ERASER_POINTS=512`。

### 1.5 SkydiveController：端到端编排

`SkydiveController.kt`（2,787 行）类注释即规格：

- `probe`：连通性自检（`/realtime/sd` + ICE + `skydive_v1` + `session.created` + RTT）。
- `startSession`（:444）/ `runOnceTask`（:596，一次性任务）/ `sendInstruction`（:646，追加指令）/ `handoffToMain`（:685，后台屏转主屏接管）。
- 三个 setup：`setupBackgroundVirtual`（:856）、`setupMainPrivileged`（:900）、`setupMainA11y`（:936）。
- `executeCommandBatch`（:1653）：每批命令先 `checkActionSafety`（:1958）过 `SkydiveSafetyGuard`，再 `dispatchResolvedAction`（:2009）→ `injectAction`（:2058）。
- 生命周期：`handleServerEvent`（:1465）、`scheduleDisconnectGrace` / `handleTransportDisconnect` / `runReconnectWorker`（:1282-1365）、`startTelemetryAndWatchdog`（:2158）、`registerScreenOffReceiver`（:2289，熄屏即停）。
- 安全暂停：`handleSafetyBlock`（:2321）、`emitSafety`（:2566）。
- 阶段常量（:2768-2774）：`idle/starting/connecting/reconnecting/streaming/paused_safety/stopping`。

`StartParams`（:63-93）里所有用户可控开关：`captureMode / speed / model / reasoning / once / maxDurationSec / initialPackage / allowSettings / liveGrants / uiContext / voiceEnabled / voicePlayback / drawingEnabled / overlayEnabled / pointerEnabled / pointerGlides / taskCancellation`。

**「一次性任务只接收文字，不继承 liveGrants；后台任务限定虚拟屏，按 requestId 取消」**（见 `docs/architecture.md` §3 垂线表）。

### 1.6 重连退避

`SkydiveReconnect.kt` 的 `ReconnectBackoff`：默认 `500ms → 1s → 2s → 4s → 8s`，最多 5 次；**连续健康 10s 后计数清零**，让长会话保持韧性；进入 `DISCONNECTED` 立即清健康时钟。

### 1.7 标注 / HUD / 语音（体验层）

| 文件 | 作用 |
|---|---|
| `SkydiveAnnotationOverlay.kt`（1,178 行）+ `SkydiveAnnotationCanvas.kt` + `SkydiveAnnotationStore` | 屏幕标注：页面放多少个都行；纯 Kotlin 状态/几何引擎与视图分离，颜色解析、坐标映射、橡皮擦命中、流式预览更新可在 JVM 单测 |
| `SkydivePen.kt` / `SkydiveInk.kt` / `SkydiveStrokePreview.kt` | 笔迹绘制 |
| `SkydiveHudOverlay.kt`（808 行）/ `SkydiveHudIsland.kt` / `SkydiveHudParts.kt` / `SkydiveHudFocus.kt` | 悬浮岛 HUD |
| `SkydiveSpeech.kt` / `SkydiveSpeechBubble.kt` / `SkydiveSpeechFlow.kt` / `SkydiveWords.kt` | 实时语音、字幕气泡、语音流 |
| `SkydivePointerView.kt` / `SkydivePointerMotion.kt` / `SkydiveSpring.kt` | 指针动画：**「丝滑优先 / 速度优先」**两种，丝滑时触摸等指针滑到再落点 |
| `SkydiveCallouts.kt` | 语音/动作提示 |
| `SkydivePreview.kt` / `SkydivePreviewWindow.kt` / `SkydiveProjectionActivity.kt` / `SkydiveProjectionService.kt` | 后台屏悬浮预览（复用 H.264 流，优先悬浮窗、无权限回退页内纹理） |
| `SkydiveScreenFeedback.kt` / `SkydiveTaskReport.kt` / `SkydiveUiAssist.kt` | 反馈、任务报告、智能界面辅助（复用 `a11y/TreeCapture` + `ScreenFormat`，**虚拟屏不回退到主屏**） |

### 1.8 Skydive 的安全不变量（值得照搬）

`SkydiveSafetyGuard.kt` 头注释：**纯 Kotlin 安全守卫，复用 `SafetyRules.DEFAULT_DENY / SYSTEM_PACKAGES / OWN_PACKAGE` 与实时 `PhonePolicies`，不修改 `SafetyGate`**。

- `Verdict.Allow / Verdict.Block(rule, reason, packageName, pauseSession)`。
- `checkEnvironment(isLocked, topPackage, allowSettings)`：锁屏直接拦，提示「设备已锁屏，已拦截操控并等待人工解锁」。
- `checkPackage`：自身包默认受保护（除非 liveGrants 含 `ownApp` 或解锁项）；**内置保护名单的授权绝不覆盖自定义禁用**（`if (pkg in DEFAULT_DENY) !allowProtectedApps else pkg in policies.denyPackages`）。
- `liveGrants` 四项：`ownApp / systemUi / protectedApps / secretFields`（Dart `SkydiveGrant`，`skydive_channel.dart:40`），即时保存、下次实时会话生效；**单次任务不继承**。
- `consecutiveSmallIdrs` 帧监控：连续过小关键帧视为异常。
- `blockedLaunchPackages(allowSettings)`：把禁用包传给特权进程，启动前再拦一次。

### 1.9 本节能直接借鉴到 Agent 项目的点

1. **虚拟屏 flag 分用途 + 反射严格解析**（`BackgroundDisplayPurpose.kt`）：给 Agent 的 `displayId=16` 虚拟屏补 `STEAL_TOP_FOCUS_DISABLED`、`setImePolicyHide`，并加「解析失败即不支持」的硬失败。
2. **特权进程与 App 进程隔离的视频/注入会话**（`SkydiveStreamSession.kt`）：Agent 的 Shizuku 虚拟屏若要做实时预览，可参考「专用 VirtualDisplay + MediaCodec + 抽象 socket + 一次性令牌」。
3. **安全守卫复用而非重写**：Agent 已有 `SafetyGate`，可照搬 `SkydiveSafetyGuard`「复用同一套 `SafetyRules`、只加 verdict」的做法，避免两套规则漂移。
4. **重连退避 + 健康重置**：`ReconnectBackoff` 的「连续健康 10s 清零」可直接移植到 Agent 的模型/网关重连。
5. **令牌绝不落日志**：`SkydiveCredentials.toString()` 脱敏 + 类注释写死不变量，可直接作为 Agent 凭据类的范式。

---

## 2. 手机操控：所有设置项逐条拆解

> 权威用户文档：[docs/guide/zh/04-phone-control.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/docs/guide/zh/04-phone-control.md)；设计规范：[docs/design/phone-control.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/docs/design/phone-control.md)；运行时契约：[docs/design/phone-runtime.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/docs/design/phone-runtime.md)。
> UI 主入口：`app/lib/ui/phone/phone_control_screen.dart`（1,263 行）；状态：`app/lib/state/phone_state.dart`（643 行）。

### 2.1 总开关与准备（首次开启流程）

- **页面顶部开关**：第一次弹出「读取哪些内容、发给谁」说明，点**同意并开启**；开关时**运行中的引擎会重启**，正在生成的回复会中断。
- **准备**：无障碍服务（`去开启` → 系统无障碍里打开「DSH 手机操控」；侧载 App 打不开时提供「无障碍开关点不动？」按品牌教程，见 `restricted_settings_guide.dart`）、通知权限（确认卡与停止按钮要用）。
- **读一下当前屏幕**：自检读取，**不发模型**。
- 相关 UI：`phone_disclosure_sheet.dart`（同意说明）、`phone_widgets.dart`、`phone_self_check_panel.dart` / `phone_trace_self_check_panel.dart`（检查面板）。

### 2.2 自动恢复无障碍

- 位于**更多设置**，开启需「授权并开启」；可用 Shizuku/Sui/root/自连 ADB 或把命令复制到电脑执行一次。
- 只在**手机操控开关开启且系统已授权**时尝试恢复；只改 DSH Go 自己的服务项，保留其它无障碍服务。
- 明确拒绝、通道未完成、请求已响应但权限仍未取得，**显示不同说明**；被系统强停后必须手动重开 App；持续失败**退避重试最长约 10 分钟**。
- 代码：`app/lib/ui/phone/a11y_restore_sheet.dart`。

### 2.3 Android Shell（独立授权，默认关）

- 运行的是手机 Android `sh`，**不是 Ubuntu bash**，不要求无障碍/后台屏/Android 14。
- 通道：Shizuku（实际可能是 shell UID 2000 或 root UID 0，**以页面和每次确认显示的身份为准**）或**自连 ADB**（无线调试配对码六位 + 配对端口；**配对码不保存、不写日志**；不连其它设备）。
- 每次执行前原生卡片确认**完整命令与实际身份**：`允许一次 / 本轮允许 / 取消`；**屏幕操作的免确认和「始终允许」都不适用**，下一轮重新逐条确认；**系统授权≠允许任意命令；应用名单不能限制所有 Shell 行为**。
- 限额：默认期限 30s、最多 60s；命令最多 2048 UTF-8 字节；文本输出合计最多 64 KiB（超出截断）；返回实际退出码、stdout、stderr 与超时/取消状态；无交互终端/二进制传输/持久后台任务；不继承 Ubuntu 路径与环境。
- 停止：取消命令；关闭手机操控/结束任务/熄屏/引擎退出都会失效；尝试终止进程组，但**不能撤销已改数据**；超时/断线/结果不明先核实，**不自动重试或切后端重放**。
- 代码：`app/lib/ui/phone/android_shell_page.dart`。

### 2.4 任务进行中的规则

- 保持亮屏、解锁；**熄屏会停止任务**。
- 密码、验证码、付款、系统设置**默认交还用户**；屏幕出现**需要你来操作**，完成后点**继续**；卡片标题写明原因（如「密码和验证码需要你来输入」）。
- **连续 3 分钟没有新操作 → 任务自动结束**。
- 定闹钟、建日程、导航、分享这类**不需要打开无障碍**。

### 2.5 悬浮条（悬浮岛）全部设置

三档形态（`docs/design/phone-control.md` §1）：

| 形态 | 尺寸 / 行为 |
|---|---|
| **胶囊** | 高 48dp，宽自适应 `[120, min(屏宽-24, 400)]` 按 8dp 取整；默认顶部居中，距状态栏/导航栏/键盘/确认卡 ≥12dp；含应用图标、两行进度、暂停与返回键 |
| **卡片** | 点胶囊文字展开；先从停靠点往两边撑到最大宽，再上半屏向下、下半屏向上长（头部不动）；收起反过来先收高再收窄；含免确认状态、思考摘要、最近步骤、插话框、停止键；超高滚动 |
| **小球** | 直径 48dp + 四周 10dp 阴影；顶部收起停中上，侧边贴边，闲置 3s 半藏出屏边，记住拖放侧与高度 |

- **避让**：任何应用键盘或底部确认卡弹出时，胶囊 240ms 平移到其上方 12dp（不越过状态栏下 12dp），收起归位。
- **操作**：按住胶囊拖动换位置，拖出左右边缘收成小球；暂停后变继续，**按住 1 秒画圈直接停止**；小球按住 1 秒停止；3 秒不碰变淡。
- **系统灵动岛**：小米超级岛、ColorOS 流体云、荣耀 MagicOS 在允许通知+打开实时活动+授予灵动岛权限时，默认用系统灵动岛替代悬浮条（展开含暂停与停止手机操控）；关掉「用系统灵动岛显示」可看步骤卡片。
- **后台屏小窗**：不打扰模式运行且打开「实时查看后台屏」时，以侧边**只读小窗**代替悬浮条（无边缘光带）；点画面切大小、拖动换边、点最小化收成小球（按住 1 秒停止）。

「更多设置 → 悬浮条」里的开关（`app/lib/state/phone_overlay_prefs.dart`，页面 `phone_control_screen.dart:833-839`）：

| 设置 | 默认 | 说明 |
|---|---|---|
| **闲置时不透明度** | 70% | 小球 3 秒不碰变淡程度，30%–100%；胶囊/卡片/等你处理时不淡化 |
| **屏幕边缘光效** | 开 | 关掉后操作时屏幕四周不再亮光带（`EdgeBeam.kt`） |
| **闲置时自动收起** | 关 | 卡片几秒不碰收胶囊、胶囊再闲置几秒收小球；需要确认时自动展开 |
| **用系统灵动岛显示** | 开 | 仅系统灵动岛机型可用；缺任一条件照常用悬浮条 |
| **完成后返回 DSH Go** | 开 | 本轮结束 App 在后台时尝试回到对话；系统限制时从通知返回 |

> 无论怎么设置，本轮回复结束时悬浮条都会关闭。代码：`app/android/.../phone/a11y/ControlOverlay.kt`、`EdgeBeam.kt`、`EdgeBeamModel.kt`、`IslandStage.kt`、`OverlayCapsule.kt`、`OverlayModel.kt`、`OverlayPrefs.kt`、`OverlayScreen.kt`、`TreeCapture.kt`。

### 2.6 停止（四个入口，只停本轮）

1. 按住悬浮条暂停键 1 秒，或按住小球 1 秒，或卡片里的**停止**；
2. 手机操控页「正在操作手机」卡上的**停止**；
3. 通知栏引擎通知上的**停止手机操控**（同通知的**停止引擎**会停整个引擎）；
4. 确认卡上的**取消**只作废那一条，**不停止本轮**。

停止只停本轮：本轮剩余动作不再执行，**下一轮自动恢复并重新确认授权**，无需到设置里重开手机操控。

### 2.7 确认方式（三档）

`设置 › 手机操控 › 确认方式`：

| 档位 | 行为 |
|---|---|
| **每次都询问**（默认） | 进入新 App、真正发消息/删内容/付款前先问（普通搜索提交不重复弹窗） |
| **本任务免确认** | 本轮只问一次；确认卡选**本轮允许**后本轮直接执行；**空闲 30 分钟授权过期** |
| **始终免确认** | 从不询问；开启前再确认一次 |

确认卡与通知栏固定三档：**允许一次**（只此一步）/ **本轮允许**（同 App 同类动作本轮不再问，下一轮重问）/ **取消**（只作废这条）。**确认卡 30 秒不选按取消处理**。首次启动勾选手机操控后会先选一次「关键步骤先问我」或「全程自动」。

> 硬规则（不受确认方式影响）：系统设置与权限页、密码与验证码、DSH Go 自身由用户操作（除非在「解除限制」开启）；「不碰」名单在应用名单调整。

### 2.8 始终允许（一个总开关 + App 列表，默认关）

- 关→开先显示警告：「开启后 DSH 可不再询问就把内容发到这些应用，发出后无法撤回。」点**确认开启**才生效；关掉只需点一下。
- 添加应用按包名；**系统设置页、密码和验证码、支付框、「不碰」名单这些硬规则仍然拦**。
- 代码：`app/lib/ui/phone/always_allow_page.dart`。

### 2.9 后台确认与返回

- 需要确认时优先显示卡片；卡片不可用尝试发通知或回到 App；提示在系统设置允许「手机操控通知和弹出提醒」，部分机型有「后台弹出界面」权限。
- 任务完成未自动返回 → 点通知**任务完成 · 查看结果**；通知/后台弹出被拦则手动打开。
- 代码：`app/lib/ui/phone/phone_background_guide.dart`。

### 2.10 应用名单（逐 App 三档）

`设置 › 手机操控 › 应用名单`，每个 App 选 **不碰 / 每一步都确认 / 照常**：

- 支付、银行、券商类**默认不碰**；微信**默认每一步都确认**；没列出的照常，敏感操作仍先问。
- 放宽规则需确认**我知道风险，仍然修改**；可按包名添加。
- 代码：`app/lib/ui/phone/app_rules_page.dart`；规则 `app/lib/state/phone_state.dart`。

### 2.11 解除限制（三项，默认全关）

| 项 | 含义 |
|---|---|
| **系统设置** | 含权限页、安装器、安全中心、通知栏 |
| **密码和验证码** | 填密码/验证码/支付密码；操作记录只显示 `••••`，**不记内容** |
| **DSH Go 自身** | 在 App 内点按和输入 |

- 开启任一项先开说明页，**按住「我了解风险，开启」约 1.5 秒**才生效（`hold_to_confirm.dart`）；关闭只需点一下；**任务进行中不能开启**。
- 开启后页面显示**已解除限制**，悬浮条那行前多一把小锁。
- 银行/支付类不在这里，在应用名单调整。
- 代码：`app/lib/ui/phone/phone_unlock_page.dart`。

### 2.12 手机技能学习（从做过的事里学）

- 形态：自然语言五节文档（**入口 / 步骤 / 易错点 / 完成判据 / 交还时机**，参数写 `<参数>`），命名 `phone-<短名>`，**不是脆弱的步骤宏**（文字草稿与确定性回放骨架分离）。
- 触发：任务正常结束且**至少三步操作被接受**；起草与生效**分离**：任务结束在对话弹卡 + 列表「待确认」；用户收下→「试用」→办成一次→「常用」；**最近五次可评价使用里三次不灵自动停用**并提示；恢复技能重新计失败。
- 不添新草稿的情形：中途接管、拒绝确认、停止、本次已照着一份技能办成。
- 起草模型只读**目标原话、最终回答、抽象动作清单（不含屏幕文字/图像/坐标，输入用占位符）与已有技能简介**；写入前再检查敏感词，遮盖引号内的值、成组数字、金额。
- 草稿可跨重启保留，**最多 20 份、30 天后过期**；可**收下 / 改一改 / 不要**；更新已有技能时查看增删行；原技能被改过需重新核对。
- 上下文常驻**最多 40 条匹配技能摘要**，按需读全文；指定技能用 `/phone-find-item`。
- 稳定跑通的技能可生成**带参数回放脚本**（技能详情 → 回放脚本）。
- 归责边界：**仅读过技能并在目标 App 实际执行才计成败**；模型/网络/额度故障不归咎于技能。
- 导入手机技能：单个 UTF-8 `.md`；`phone-` 小写英文短名、标题、描述、触发条件、适用包名、五节正文；确认前核对适用应用与脱敏正文；同名不覆盖；导入不启动任务、不装回放、不改确认规则。
- 代码：`app/lib/ui/phone/phone_skills_page.dart`、`phone_skill_detail_page.dart`、`phone_skill_script_page.dart`、`phone_skill_chat.dart`；原生 `PhoneSkillDrafter.kt`；提示词 `app/android/app/src/main/assets/phone/skill_draft.md`；评测 `docs/phone-eval/`。

### 2.13 操作记录与更多设置

- **最近操作**：记下每一步、**不含屏幕内容**；点「全部记录」查看；**只保存到 App 关闭为止**。代码 `action_log_page.dart`、`trace/phone_trace_page.dart`。
- **快速操控**：可选一个更快模型（低思考档）专职拆解每步屏幕操作，主模型只做目标规划；主模型够快时关掉更省时。代码 `phone_operator_model_picker.dart`。
- **自动点掉弹窗**：等待页面时自动点掉已记住的「跳过/以后再说/我知道了」等（`phone_control_screen.dart:151`）。
- **检查手机操控**：状态与开始/取消/清理；详细范围、逐项结果、刷新、报告导出收在「技术详情」；**未运行的项目不计为通过**；只开页面不会开始检查。
- **文字识别**：只显示开关 + 一句数据说明；**本机识别**（MlKitLocalOcr），结果可能发给模型，SDK 收集统计；点「隐私详情」看完整 Google SDK 说明、关闭后行为、Remote 扫码共用边界；**关闭不会卸载 SDK**。代码 `screen_text_sheet.dart`、`a11y/MlKitLocalOcr`。

### 2.14 不打扰模式（后台屏）

- **需要 Android 14（API 34）及以上**；默认只显示 Shizuku 和自连 ADB，Root/Sui 在「更多连接方式」。
- 点开一种方式**只显示当前下一步**；打开页面/展开选项不会授权或切换连接；**连接错误始终外显，不随选项折叠**。
- 连接保持（默认关）：关时重启 App/手机后需重新启用；开时才在断线/重开 App/重启后尝试恢复（root 会再次申请授权，Shizuku/Sui 用已有授权，自连 ADB 用已有配对）。
- 折叠选项不改授权与保持设置。代码 `dnd_mode_page.dart`、`background_preview.dart`。

### 2.15 特权通道五种显式选择

`docs/design/phone-control.md` §4（推荐仅作提示，**必须用户选择才变更状态**；虚拟屏仍需 API 34+）：

| `privileged.mode` | 兼容旧 `background.mode` | 适用条件与边界 |
|---|---|---|
| `off` | `off`（`ready:false`） | 关闭后台通道 |
| `shizuku` | `shizuku` | Shizuku 共享 API 存活且获授权（**不仅判包名**） |
| `sui` | `shizuku` | Magisk/KernelSU 的 Sui 模块提供共享 API，无需装 Shizuku App |
| `root` | 对应模式 | 显式准备或开启「保持 root 通道」；**默认不自动 `su`**，probe 校验 `uid=0` 与协议版本 |
| `adb` | 对应模式 | 无线调试自配对与 `adbd` 连接，启动同一特权服务 |

原生实现：`app/android/.../phone/background/` 下 `ShizukuStarter.kt`、`ShizukuStatus.kt`、`RootStarter.kt`、`RootProcess.kt`、`RootStatus.kt`、`AdbStarter.kt`、`AdbPairingNotification.kt`、`AdbKeyStore.kt`、`AdbEndpoint.kt`、`PrivilegedChannel.kt`、`PrivilegedKeepJob.kt`、`PrivilegedKeepState.kt`。

### 2.16 本节能直接借鉴到 Agent 项目的点

1. **三档确认 + 三档应用名单**是 Agent 现有「单会话卡片审批」的细化方向：把「允许一次/本轮允许/取消」与「不碰/每步确认/照常」落成数据模型，而不是散落在 UI。
2. **「解除限制」按住 1.5 秒确认** + 任务中禁止开启，是低成本、高感知的风险闸门，可移植到 Agent 设置页。
3. **技能学习五节文档 + 待确认/试用/常用三态 + 三次不灵自动停用**，比「记录宏」更稳，可参考做 Agent 的低风险技能复用（Agent 已有 M19 低风险技能复用）。
4. **操作记录不含屏幕内容、仅保留到 App 关闭**：隐私默认值可照搬。
5. **特权通道五选一且推荐不自动切换**：Agent 目前主要走 Shizuku，可补 `off/sui/root/adb` 的显式选择与 probe 校验。

---

## 3. 插件、连接器与 MCP

> 用户文档：[docs/guide/zh/08-plugins.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/docs/guide/zh/08-plugins.md)；设计：[docs/design/native-plugins-protocol.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/docs/design/native-plugins-protocol.md)、[native-plugins-views.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/docs/design/native-plugins-views.md)、[plugin-seams.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/docs/design/plugin-seams.md)、[plugin-config.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/docs/design/plugin-config.md)。

### 3.1 三层体系

| 层 | 代码位置 | 说明 |
|---|---|---|
| **原生插件 SDK** | `sdk/plugin-kit/`（schema、校验器、视图解析 JS 孪生、测试宿主、技能真源） | 作者按契约注册；`sdk/` 为 MIT |
| **桥接路由** | `runtime/bridge/dsh-go-bridge/lib/index.js` + `lib/native/{routes,core,manifest,surfaces-v15,themes,hooks-runtime,storage,attachment-runtime,prompt-runtime,canvas-route}.js` | `/dsh-go/v1/{capabilities,inventory,occupancy,contributions,views,invoke,assets,stream,media,files,plugin-config,mentions/query,fence/render,hooks/*,attachments,canvas,storage}`，统一错误 `{error:{code,message}}` |
| **App 消费** | `app/lib/plugins/native/`、`app/lib/plugins/seams/`、`app/lib/ui/plugins/` | `cordis / dsh_ui_panel / pet / schema_config` 适配器 + `seat_planner`；渲染于 `ui/chat/dsh_ui/` 与 `ui/plugins/`（含 `islands/` WebView 沙箱） |

### 3.2 原生插件的「座位」（Seams）

插件可以出现在这些位置（用户文档 §「插件的原生界面」）：

- **输入框按钮**（胶囊，点按只填输入框或执行动作，**不直接发送**）；
- **状态条**（胶囊上方一行实时信息，多插件轮流显示）；
- **消息菜单**（长按回答，按插件分组）；
- **面板**（对话详情「插件」页签 + 「全部功能」插件分组）；
- **加号面板**；**对话操作**（右侧栏「信息」）；**回合尾注**。

- 插件详情可分别关掉某个位置；「原生界面」看运行状态与问题。
- **首次读取输入框、剪贴板或某条回复时先问，选「允许」才读，且只在你点按时读**；允许后不能单独撤回，可关位置或停用。
- 原生界面需主机带 dsh-go 桥接；**Remote 连接时不显示**。
- 代码：`app/lib/ui/plugins/seats/`（`plugin_seat_page.dart`、`seat_island.dart`、`seat_links.dart`、`seat_probe.dart`、`session_plugins_tab.dart`、`plugin_seam_controls.dart`、`plugin_settings_tiles.dart`）、`app/lib/plugins/seams/nativeCoveredSlots` 去重、`app/lib/ui/plugins/native/*`（`composer_capsules.dart`、`composer_strip.dart`、`message_plugin_menu.dart`、`native_panel.dart`、`native_before_send_guard.dart` 等）。

### 3.3 插件配置（Schema 读写）

- `app/lib/state/plugin_config/` + `app/lib/ui/plugins/config/`（`plugin_config_entries.dart`、`plugin_config_layout.dart`、`plugin_config_page.dart`、`plugin_config_save_bar.dart`）。
- App 内直接渲染开关/选项/文本/数字；有些选好即生效，有些显示**未保存**→点**保存**→**已生效**才算完成；只能网页版编辑的项标「在网页版编辑此项」。
- 锁定/只读/断连时不可改。
- 桥：`runtime/bridge/dsh-go-bridge/lib/plugin-config.js`；客户端 `packages/dsh_client/lib/src/plugin_config_api.dart`。
- 设计：[plugin-config.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/docs/design/plugin-config.md)。

### 3.4 插件市场（双视图）

- **DSH Go 市场**（默认）：官方市场收录，可按全部/官方/适配 DSH Go 筛选；官方目录**本地缓存 6 小时**，下拉可立即重新验证；底部有「提交插件」。
- **社区目录**：默认接入 DSH Market Pro（MIT，第三方），带国内镜像兜底与本地缓存，含 npm 与 Git 来源；可一键切 dshfind（全量 npm）。两视图互不阻塞、各自独立加载。
- 排序：默认 / 热门 / 最多安装 / 最多赞 / 最新；分类 + 多选标签；详情含适配能力（原生入口/原生卡片/媒体生成/原生设置页）、风险标记、口碑短签（每项最多选 2）、最低 App 版本、截图、双语介绍。
- **安装前核对 npm 注册表摘要**，校验不可用或不一致则停止，**不先卸载旧版本**；安装前切主机/连接变化取消原确认。
- 首次进市场先弹**风险提示与免责声明**（`market_disclaimer.dart`），同意后才进。
- 代码：`app/lib/ui/plugins/market_tab.dart`、`market_widgets.dart`、`engagement_widgets.dart`、`plugin_detail_sheet.dart`、`installed_tab.dart`、`plugin_actions.dart`、`plugin_load_status.dart`；目录源 `market/`（`scripts/check.mjs`、`schema/plugin.schema.json`）；服务端 `services/share-worker/src/market.ts`。

### 3.5 安装 / 更新 / 卸载 / 本地导入

- **安装**：按钮写明「安装到…（本机或主机名）」；需重启时本机可选**重启引擎**或**稍后**；构建脚本被拦时出现**允许构建脚本并重试**（看清包列表）。
- **更新**：先卸旧再装新；新版没装上时处于未安装可重试；运行中引擎需重启才用上新版。
- **卸载**：确认后 **4 秒内可撤销**；切出 App 立即卸载；**插件数据与设置保留**；官方组件只能开关不能卸载。
- **从本地导入（仅 Android）**：`npm pack` 的 `.tgz`，`package.json` 必须声明 `dsh.bundle`；**不支持 ZIP 或目录**；压缩包 ≤32 MB、解压 ≤128 MB；**同名拒绝，不覆盖**；iOS 无此入口；Remote 不上传手机里的包。
- 代码：`app/lib/state/plugins_state.dart`、`app/lib/state/plugins/`、`app/lib/ui/plugins/plugin_reload_action.dart`。

### 3.6 连接器（官方 7 个）

`app/lib/ui/plugins/official_connectors.dart:24-31`：

| 枚举 | id | 包名 |
|---|---|---|
| `feishu` | `feishu` | `@deepseek-ai/dsh-feishu` |
| `wecom` | `wecom` | `@deepseek-ai/dsh-wecom` |
| `dingtalk` | `dingtalk` | `@deepseek-ai/dsh-dingtalk` |
| `tencentMeeting` | `tencent-meeting` | `@deepseek-ai/dsh-tencent-meeting` |
| `notion` | `notion` | `@deepseek-ai/dsh-notion` |
| `tencentDocs` | `tencent-docs` | `@deepseek-ai/dsh-tencent-docs` |
| `linear` | `linear` | `@deepseek-ai/dsh-linear` |

- 连接器是 **DSH 0.3 官方发布的 bundle**；未安装时卡片给「安装」，装上后给开关（开关仍在「DSH 官方」插件组管理），开启后提示连接账号。
- **账号登录在原生界面里完成**，去掉了连接器的网页版入口（提交 `cd53f08`）；行显示在「账号」下。
- 宿主 DSH 没有 Connectors bundle 时整个卡片不显示。
- 代码：`app/lib/ui/plugins/official_connectors.dart`、`connector_accounts.dart`、`connectors_page.dart`；客户端 `packages/dsh_client/lib/src/connectors_api.dart`。

### 3.7 连接器与 MCP 总览页

- 入口：`设置 › 插件 › 已安装` 页签里的**连接器与 MCP**。
- 集中查看：官方连接器登录账号 + 当前主机 MCP 服务器状态（**已连接及工具数 / 连接中 / 需要授权 / 缺少凭据 / 已停止 / 出错**）。
- 更多操作：**测试连接**、**重启**；官方连接器启停开关在「DSH 官方」组。
- 代码：`app/lib/ui/plugins/connectors_page.dart`、`connector_accounts.dart`、`app/lib/ui/plugins/mcp/mcp_probe.dart`。

### 3.8 自定义 MCP 服务器（原生管理）

- 代码：`app/lib/state/custom_mcp_state.dart`、`app/lib/ui/plugins/mcp/`（`mcp_server_form_page.dart`、`mcp_server_advanced_page.dart`、`mcp_advanced_fields.dart`、`mcp_import_sheet.dart`、`custom_mcp_errors.dart`）。
- 客户端 API：`packages/dsh_client/lib/src/custom_mcp_api.dart`；主机设置里的 MCP：`packages/dsh_client/lib/src/mcp_servers_api.dart` + `app/lib/state/mcp_host_servers_state.dart` + `mcp_host_server_form_page.dart`（走桥的 `mcp-server-*` 行例外）。
- **高级项**（`mcp_advanced_fields.dart` 头注释）：工具如何加载、超时、如何重连、OAuth 服务器超时。单位换算：秒 → 毫秒，上限 `2147483647`（宿主最长计时器），空值=用宿主默认；`_ms()` 返回 `-1`（非正数）/`-2`（超长）分别给不同错误文案。主机设置里的服务器把这些写进 entry；自定义服务器**只写用户改过的项**（清空子项逐项 unset，回到浅色提示的值，提交 `419597e`）。
- **从 Codex / Claude Code 导入**（`mcp_import_sheet.dart` 头注释）：读 Codex `config.toml` 与 Claude Code `.claude.json`（**由 Host 读取**），一次一个文件；默认勾选「可导入的全部，除 local-scope 与源里关闭的」；**大小写/`-`/`_` 只差的名字最多选一个**（会共用凭据引用）；**导入只写名字与 URL 或命令，其余之后设置**。

### 3.9 插件的安全与工程约束（AGENTS.md 摘录）

- 改 SDK/桥/视图后跑完整生成链：`gen-types.mjs → sync-bridge.mjs → sync-messages.mjs → gen-parity.mjs → gen-controls-parity.mjs → sync-skill.mjs`，`(cd sdk/plugin-kit && npm test)` 统一防过期。
- `market/vendor/native-schema/` 与 SDK 逐字节同步；`sdk/plugin-kit` 同步 `app/assets/skills/dsh-go-plugin/`。
- 新增 Bridge 路由须同步 `index.js`（分派 + `CAPABILITIES`）、`docs/design/bridge-contract.md` 与 `packages/dsh_client/`。
- 凭据禁录/禁显/禁入库；诊断包外发人工复核。

### 3.10 本节能直接借鉴到 Agent 项目的点

1. **「座位/插槽」模型**（`seams` + `nativeCoveredSlots` 去重）：比「插件页面」更轻，可让 Agent 的工具/技能以胶囊、状态条、消息菜单出现。
2. **MCP 导入 Codex/Claude Code 配置**：Agent 若要接第三方 MCP，可直接参考 `mcp_import_sheet.dart` 的去重与「只写名字+URL」策略。
3. **MCP 高级项的单位换算与错误码**（`-1/-2`、上限 2147483647）：可直接移植的表单校验范式。
4. **插件配置「未保存/已生效」二态** + 逐项 unset 回默认，避免「改了一半」的脏状态。
5. **安装前核对摘要、同名拒绝覆盖、卸载 4 秒可撤销**：三条约定的成本极低，体验与安全收益高。

---

## 4. 主题、字号、外观与动效

> 用户文档：[docs/guide/zh/09-appearance.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/docs/guide/zh/09-appearance.md)、[docs/guide/zh/10-settings.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/docs/guide/zh/10-settings.md)；
> 设计：[docs/design/theme-packs.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/docs/design/theme-packs.md)、[docs/design/libraries-fx.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/docs/design/libraries-fx.md)、[docs/design/polish-guide.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/docs/design/polish-guide.md)。
> 代码：`app/lib/themes/`（accent/oklch/palette/surfaces/semantic_colors/theme_pack/theme_pack_validator/theme_library/theme_contrast_guard/plugin_theme_mapper）、`app/lib/ui/theme/`（app_theme/typography/backdrop/glass/motion/page_transitions/shapes/squircle 等）、`app/lib/ui/settings/appearance/`。

### 4.1 主题（明暗 + 配色 + 图标 + 启动画面 + 壁纸）

**明暗**：浅色 / 深色 / 跟随系统（默认）。

**配色**：6 个预设 + 自定义 + 跟随壁纸（Android 12+）。`app/lib/themes/accent.dart:127-263`：

| 预设 | id | seed |
|---|---|---|
| 雾蓝（默认） | `mist` | `#4B67B4` |
| 黛青 | `daiqing` | — |
| 暮紫 | `dusk` | — |
| 松石 | `turquoise` | — |
| 琥珀 | `amber` | — |
| 石墨 | `graphite` | — |

`AppAccent` 类注释（`accent.dart:15-39`）给出**完整推导规则**，非常值得借鉴：

- 以 **OKLCH** 为统一尺子：DeepSeek 品牌蓝 `#4D6BFE` 是 OKLCH(0.59, 0.22, 270)，饱和度顶格、大面积刺眼；默认 `mist` 保留色相 267°、彩度压到 0.125、明度 0.53，白字对比度 5.39。
- 其余每套**只换色相和彩度，明度沿用**；表格列出各角色（seed/pressed/container/onContainer/bubble/glow/seedDark/...）的 L 与彩度倍率。
- 浅色主色上用白字（≥4.5），深色主色上用同色相深墨字（≥7）。
- 中性色：雾蓝的中性色阶原样转到 `tintHue`，彩度乘 `tintChroma`，**明度不动 → 各级文字对比度不随配色变**。
- `haze`：页面左下角那团光，配主色的邻近色。
- **每套预设都在 `test/theme/palette_contrast_test.dart` 逐条验对比度**；`theme_contrast_guard.dart` 有 `minOnSurface=3.0`、`minText=4.5`。

**功能图标**：扁平双色 / 极简几何 / 玻璃渐变（`tile_style_picker.dart`）。

**桌面图标**：雾蓝 / 夜幕 / 霜白 / 墨；更换成功提示「回到桌面后更新」；Android 与鸿蒙还提供**图片快捷方式**（选图、拖动/双指缩放、起名、添加到桌面）。代码 `app_icon_picker.dart`、`icon_shortcut_sheet.dart`、`dsh/launcher_icon` 通道。

**启动画面**：默认约 4 秒小鲸鱼跃水动画（系统「减少动画」时只显示静止图标）；自定义支持图片、动图（≤8 MB）或视频（≤30 MB），冷启动播一遍、轻点跳过；可设适配方式（填满可调整位置）、背景色、预览、播放声音（静音/振动时不响）。代码 `launch_screen_section.dart`。

**壁纸**：默认或自定义，用于首页/对话/抽屉；图片（PNG/JPEG/WebP/GIF ≤15 MB）或 MP4（≤30 MB，鸿蒙暂不支持）；可调整位置、模糊，浅色提亮、深色压暗（**各自记住**）；开启自定义壁纸时气泡、卡片、行内代码、表格表头**自动柔化融合**；视频默认静音循环，可调视频声音；关闭「播放视频」或开减少动效/轻量模式时只显示首帧；切后台自动暂停；**切回默认时原壁纸保留**。代码 `wallpaper_section.dart`、`app/lib/ui/wallpaper/`。

### 4.2 主题包（theme.json，schema 1）

`docs/design/theme-packs.md` 是给主题作者看的完整字段表（解析规则以 `app/lib/themes/theme_pack.dart` 为准，投稿用同一套字段与范围 `services/share-worker/src/workshop-pack.ts`）：

- **只有 `schema`、`id`、`name` 必填**；其余可省，省了就是 App 默认。
- **写错整包拒绝**：不认识的字段、越界数值、拼错枚举都不静默忽略。
- 颜色 `#RRGGBB` / `#AARRGGBB`；长度 dp；倍率相对默认；双语短文本 `{"zh":…,"en":…}`。
- 包结构：zip，`theme.json` 在顶层或一层文件夹；素材与它平铺。图片 `.png/.webp/.gif` ≤8 MB、每边 ≤4096、宽×高 ≤约 419 万像素（1440×2900 可以、1440×3200 不行）；字体 `.ttf/.otf` ≤16 MB、最多 4 个（四个字体角色）；**素材合计 ≤32 MB、`theme.json` ≤128 KB**；文件名限字母数字 `._-`、≤80 字符、不带路径；**只放引用到的文件**（投稿多出会被拒）。
- 分区：`palette`（seed/seedDark/tintHue 0–360/tintChroma 0–2/glowOpacity 0–1/light/dark 令牌）、`surfaces`、`typography`、`shapes`、`components`、`emptyState`；`extends` 内置主题 id 只改几处。
- 令牌覆盖极细：`backdropTop/Bottom`、`glowPrimary/Secondary`、`patternInk`、`surface/onSurface/onSurfaceVariant/textTertiary`、`outline/outlineVariant`、`primary/onPrimary/primaryContainer`、`cardFill/chromeFill/sheetFill/hairline`、`userBubble/onUserBubble/userBubbleBorder`、`assistantBubble/onAssistantBubble/assistantBorder`、`rule`、`link`、`heading`、`inlineCodeBg/Fg`、`codeWellBg/Header/Fg/Border`、`syntaxKeyword/String/...`。
- 校验器：`theme_pack_validator.dart`；导入异常 `ThemeImportException` / `ThemeImportProblem`（`theme_library.dart:23-33`）。

**主题工作室**（`app/lib/ui/settings/appearance/theme_studio_*.dart`）：背景渐变与纹理、浮起表面预设、渐变用户气泡、玻璃助手卡片、渐隐分割线、气泡最大宽度、撤销、模板、随机配色与和谐调色；支持导入/导出 `.zip`。

**创意工坊**：浏览、**临时预览**、安装社区主题包；支持「应用到全 App 试看」，点结束预览或关闭自动还原且**不留临时文件**；满意可直接安装；可投稿。

### 4.3 对话字号（最具体的字号设置）

`app/lib/ui/settings/chat_text_size_tile.dart`（124 行）+ `app/lib/state/settings_state.dart:159-165`：

- `ChatTextSize.base = 16.0`，`min = 8`，`max = 32`，`isValidScale(scale)` 校验 `scale ∈ [0.5, 2]`。
- 输入 8–32 的数字（如 `12.5`），正则 `^\d+(?:\.\d+)?$`，非法时显示范围错误；**预览**后点保存；**恢复默认**回到 16（旧版「小」=14.4）。
- 预览按 `MediaQuery.textScalerOf(context).scale(ChatTextSize.base)` 先应用系统缩放（**系统缩放可能是非线性的**），再乘草稿比例，`TextScaler.noScaling` 固定。
- 对话内容仍跟随系统字体缩放，**不影响顶栏和输入框**。
- 键：`settingsProvider.chatTextScale`。

其他字号/排版相关：`app/lib/ui/theme/typography.dart`（303 行，`AppType.chatBody(context)` 等语义样式）；`app/lib/ui/settings/reply_prefs_page.dart`（「完成后收起过程」：默认开，回答完成思考与工具收成一行；模型思考时思考块固定高度显示最近三行）。

### 4.4 外观其它项（设置首页「外观」分组）

- **主题**、**对话字号**、**完成后收起过程**、**宠物**（见 06-pets.md）。
- 系统层：`app.dart` 的 `_themesFor` **缓存 7 键**（改主题维度须同步扩键）；`app/lib/ui/theme/theme_reveal.dart`（主题切换揭示动画）；`app/lib/ui/theme/backdrop.dart`（背景光晕/纹理）。

### 4.5 动效与性能（与主题耦合）

`docs/guide/zh/10-settings.md` 性能页：**自动 / 完整 / 轻量**；玻璃模糊、界面动效、灵动动效、动效细节（渐进边缘模糊、思考文字扫光、文字乱序出场、弹出工具栏动效）；刷新率（自动/最高/系统）。代码：`app/lib/ui/settings/performance_page.dart`、`app/lib/ui/fx/`、`app/lib/performance/refresh_rate.dart`、`app/shaders/fx/`。

**触感/音效**：触感反馈、回复输出时轻震、界面音效与启动音默认开启；不同状态（完成/待确认/提问/出错）各有震动节奏与提示音；Android 跟媒体音量，iPhone 跟铃声音量，静音/振动不响；系统关触摸振动时 App 触感一般随之关闭。代码 `app/lib/feel/`、提交 `1c33efc`「常用控件补齐触感，按马达档位区分细碎震动」、`f7cc408`「滚动数字边缘渐隐，加载完成打勾带音效和震动」。

**桌宠**：Deepy 与鲸鱼娘（打字/开心/睡觉/通知等 GIF），可跟随到主屏；`docs/design/pets.md`、`app/lib/pets/`、`app/android/.../pet/`。

### 4.6 本节能直接借鉴到 Agent 项目的点

1. **OKLCH 统一推导 + 逐预设对比度单测**：Agent 若要做主题色，直接照 `accent.dart` 的「只换色相彩度、明度沿用、中性色只转色相」规则，文字对比度不随配色漂移。
2. **对话字号 8–32、base 16、系统非线性缩放先应用再乘比例**：Agent 的「字号设置」可直接照这个模型，避免与系统字体缩放叠加出错。
3. **主题包「写错整包拒绝」+ 素材体积/像素上限 + 只放引用文件**：若 Agent 要支持主题包/壁纸，校验器可直接借鉴。
4. **壁纸浅色提亮/深色压暗各自记住 + 切回默认保留原壁纸**：细节体验，成本低。
5. **「完成后收起过程」默认开 + 思考块固定三行**：Agent 的单会话卡片流可直接采用。

---

## 5. 其它值得一看的亮点

### 5.1 多 Agent 后端（Claude Code / Codex / ACP）

- `runtime/agent-host/` 是**独立外部 agent 进程**：自己的端口、鉴权、`~/.dsh-go/agents` 数据目录，DSH 是可选对端。手机本机的 hub 挂在桥里，电脑上是独立主机，同机只有一种。
- `docs/design/multi-backend-agents.md` 讲清所有权与顺序约束：**会话由主机持有**，观察者断线只 detach；`key` 定位后端会话、`instanceId` 区分每次 live 实例；**先订阅并缓冲事件，再读 history，用最大 seq 作水位 H 接缝**；输入登记先于派发（`clientMessageId` + 内容指纹，同 ID 换内容报冲突）；**取消携带 `instanceId` 和 `turnToken`**，过期目标记 skipped。
- 后端列表：Claude Code、Codex、Antigravity、Gemini CLI、OpenCode、Qwen Code、Goose、Pi、自定义 ACP。
- **模型渠道**（`app/lib/ui/remote/model_channels_page.dart` 等）：一次填 API Key 跨兼容 agent 共享；直连与 `127.0.0.1` 四协议互转网关并存；独立探测本机 OAuth 且不覆写 OAuth 凭据；**首字节前 Failover**。
- **`ask_dsh` MCP**：外部 agent 开会话时借出 stdio MCP 服务，审批在 DSH Go 里做。

### 5.2 Agent Hive（蜂巢）

`docs/design/agent-hive.md`：Claude、Codex、DSH 等地位相同，同一主机/手机电脑之间可互相提问、留言、进群协作；**无固定中心、无总管 Agent**。

- 五层：流（`lib/hive/feed.js`、`node.js`）/ 交谈（`agents/peers.js`、`peer-tools.js`、`peer-server.js`）/ 设备之间（`agents/neighbours.js`、`peer-bodies.js`）/ 群（`hive/room.js`、`agents/rooms.js`、`room-sync.js`、`room-view.js`）/ 界面（`app/lib/ui/hive/`、`peer_message.dart`）。
- **五种帧**：`['node', id, seq, links, boot]`、`['open', ch, feed, {...}]`、`['data', ch, entries, {head, epoch, floor}]`、`['ack', ch, epoch, done]`、`['close', ch]`；条目 `[位置, 内容, 备注?]`，`x: k` 取代该键以前所有条目（慢读者只收有用的）；按 UTF-8 字节数算在途预算。
- `runtime/agent-host` 与 `runtime/bridge/dsh-go-bridge` 的蜂巢代码**必须逐字节相同**。
- 群：`Split work`（共享任务板）/ `Think independently`；**逐席位权限**；一个队列集中处理等你确认的命令。
- 提交 `c33f6cf`：同后端多实例成员、逐席位模型/思考深度/工作区配置；`823f6fb` 修中继回卷流控死锁。

### 5.3 伙伴小屋 / 门廊 / 鲸屿 / 酒馆

- 全屏 Live2D 伙伴小屋（记忆留手机）；门廊串门与明信片；3D 鲸屿盒庭；SillyTavern 兼容酒馆（`packages/dsh_tavern/`，零本机运行时也能用）。
- 「**她一直在**」：点她或点吐槽原地对话，吐槽和当时看到的内容带进对话与记忆（提交 `d54cf99`）。
- 设计：`docs/design/companion.md`、`companion-social.md`、`whale-island.md`、`roleplay.md`。

### 5.4 远程连接

- 三条路：本机（`127.0.0.1` token→cookie）、SSH（`dartssh2` 本地转发）、Relay（WS + WebRTC + Noise IK）。
- 隧道调用分「一次调用 / 订阅 / 可重读只读」；**只有明确只读请求在响应超限后可重读**；结果未知不切路重传。
- 零知识盲中继 `services/gateway-relay/`（`dsh-go-relay/1`），Cloudflare Workers + Durable Objects 免费层部署。
- 桌面端：Windows（Inno Setup）、macOS（dmg）、Linux（AppImage + tar.gz）；`docs/design/desktop.md`。

### 5.5 对话流式性能与「状态单一 Owner」

- `docs/architecture.md` §4.1 六条硬护栏：①状态单一 Owner 与语言/主题约束（全局跨页状态一律 `app/lib/state/`，UI 只 `ref.read(x.notifier).method()`）；②`ui/` 依赖方向棘轮（`app/test/arch/import_direction_test.dart` 只减不增白名单）；③生成物禁手改 + 按序生成链；④三端平台分支与运行时边界；⑤协议双端对齐与危险操作；⑥真机验证边界与文档防腐烂。
- 流式红线：`ChatScreen.build` 只 watch 单个 `select` 元组，全量 `ChatState` 只在 `ChatList.build` watch；`ChatRowsCache` 仅 draft 变化不清 `_built`；抽屉滑动时聊天不重建。
- 失败回合继续：`session/control` → 共享 `SessionControlHub`；`DshClient.continueConversation` 发空 `session/prompt`，主机复核队列与可继续性。

### 5.6 文档与工程范式（本身就是「可借鉴点」）

- `docs/architecture.md` 是**唯一代码地图**：顶部「给 AI Agent 的读图与改码导航协议」，§3「功能垂线矩阵」把每个功能从 UI 入口 → State → Client/Bridge/原生 → 契约 → 最小验证命令串成一行；**源码与测试是唯一事实源，文档冲突以源码为准**。
- 生成链 + `--check` 门禁（`l10n_merge.py --check`、`guide_sync.py --check`、`check_docs_hygiene.py`、`sync-skill.mjs --check`）。
- `AGENTS.md` 的「工程品味与防腐烂」：禁过度防御、禁文件膨胀、注释只写 Why/不变量/坑点。
- 单测覆盖极密：`app/test/` 下按域分目录（chat/plugins/phone/skydive/theme/settings/…），Skydive 每个 Kotlin 组件都有对应 `*Test.kt`。

---

## 6. 给 Agent 项目的借鉴优先级清单

> 目标项目：`/Users/kirer/projects/Agent`（Kotlin + Jetpack Compose + Room，单会话固定 `sessionId="main"`，已有虚拟屏、Shizuku、`SafetyGate`、M0–M24 分阶段）。
> 以下按「投入 / 收益」排序，均为**可独立落地的小单元**，不要求引入 Flutter。

### P0（直接可用、改动小）

| # | 借鉴点 | 来源 | 落地到 Agent 的位置 |
|---|---|---|---|
| 1 | 虚拟屏 flag 分用途 + 反射严格解析 + `setImePolicyHide` + 不请求 `SECURE` | `BackgroundDisplayPurpose.kt`、`PrivilegedDisplayCore.kt` | Agent 的虚拟屏创建处（Shizuku 侧） |
| 2 | 安全守卫复用同一套 `SafetyRules`，只加 `Verdict` | `SkydiveSafetyGuard.kt` | `execution/ScreenControl.kt`、`orchestrator/ExecutionRisk.kt` 旁 |
| 3 | 重连退避「连续健康 10s 清零」 | `SkydiveReconnect.kt` | 模型/网关重连 |
| 4 | 凭据 `toString()` 脱敏 + 类注释写死不变量 | `SkydiveProtocol.kt:17-23` | 所有含 token/密钥的数据类 |
| 5 | 确认卡三档「允许一次 / 本轮允许 / 取消」+ 30s 超时按取消 | 04-phone-control §确认方式 | 单会话审批卡片模型 |
| 6 | 操作记录不含屏幕内容、仅保留到 App 关闭 | 04-phone-control §操作记录 | 现有操作日志 |
| 7 | 对话字号 8–32、base 16、先应用系统非线性缩放再乘比例 | `chat_text_size_tile.dart`、`settings_state.dart:159-165` | 字号设置 |
| 8 | 「完成后收起过程」默认开、思考块固定三行 | 09-appearance §对话阅读 | 会话流卡片 |
| 9 | 应用名单三档（不碰 / 每步确认 / 照常）+ 放宽需二次确认 | `app_rules_page.dart` | 权限设置 |
| 10 | 解除限制「按住 1.5 秒」+ 任务中禁止开启 | `hold_to_confirm.dart`、`phone_unlock_page.dart` | 权限设置 |

### P1（中等投入、体验/安全明显提升）

| # | 借鉴点 | 来源 |
|---|---|---|
| 11 | 悬浮条三档形态（胶囊/卡片/小球）+ 键盘避让 240ms + 闲置 3s 半藏 | `docs/design/phone-control.md` §1、`a11y/ControlOverlay.kt` |
| 12 | 特权通道五选一（off/shizuku/sui/root/adb），推荐只提示、必须用户选择 | `docs/design/phone-control.md` §4 |
| 13 | 技能学习：五节文档 + 待确认/试用/常用 + 三次不灵自动停用 + 脱敏 | `phone_skills_state.dart`、`PhoneSkillDrafter.kt` |
| 14 | OKLCH 统一配色推导 + 逐预设对比度单测 | `themes/accent.dart:15-39`、`test/theme/palette_contrast_test.dart` |
| 15 | 主题包 schema 1「写错整包拒绝」+ 素材上限 | `docs/design/theme-packs.md`、`theme_pack_validator.dart` |
| 16 | MCP 高级项单位换算与 `-1/-2` 错误码；从 Codex/Claude Code 导入去重 | `mcp_advanced_fields.dart`、`mcp_import_sheet.dart` |
| 17 | 插件配置「未保存/已生效」二态 + 逐项 unset 回默认 | `plugin_config_page.dart`、提交 `419597e` |
| 18 | 安装前核对摘要、同名拒绝覆盖、卸载 4 秒可撤销 | 08-plugins §安装/卸载 |
| 19 | 壁纸浅色提亮/深色压暗各自记住、切回默认保留原壁纸 | `wallpaper_section.dart` |
| 20 | 「连续 3 分钟无新操作 → 任务自动结束」+ 熄屏即停 | 04-phone-control §任务进行中 |
| 21 | Android Shell 独立授权：逐条确认、不适用「始终允许」、30s/60s、2048 字节、64 KiB 截断 | 04-phone-control §Android Shell |
| 22 | 三端通道矩阵 + `test-channel-contract.py` 式契约测试 | `tooling/ios/CHANNEL_COVERAGE.md` |

### P2（架构级、按需）

| # | 借鉴点 | 来源 |
|---|---|---|
| 23 | 「功能垂线矩阵」文档法：每个功能一行从 UI→State→Bridge→契约→最小验证命令 | `docs/architecture.md` §3 |
| 24 | 依赖方向棘轮（`import_direction_test.dart` 只减不增白名单） | `docs/architecture.md` §4.1 |
| 25 | 生成物禁手改 + 按序生成链 + `--check` 门禁 | `docs/architecture.md` §4.1 |
| 26 | 多后端 Agent 所有权模型（主机持有会话、观察者 detach、输入登记先于派发、取消带 turnToken） | `docs/design/multi-backend-agents.md` |
| 27 | 蜂巢五帧流协议与「逐席位权限」 | `docs/design/agent-hive.md` |
| 28 | 隧道调用三分（一次/订阅/可重读只读）+ 未知不切路重传 | `docs/architecture.md` §2.3 |
| 29 | 流式性能红线（单 `select` 元组、全量状态只在列表 watch） | `docs/architecture.md` §2.3 |
| 30 | 真机验证边界 + 阶段交接文档规范 | `AGENTS.md`、`docs/architecture.md` §4.1 |

### 不建议照搬的部分

- **AGPL-3.0 代码**：直接复制源码到 Agent（若 Agent 不打算 AGPL）有许可风险；**建议只借鉴思路/协议/字段设计，自行重写**。`sdk/` 与 `examples/` 是 MIT，可参考其 schema。
- **Flutter + Riverpod 技术栈**：Agent 是 Kotlin/Compose，架构思想可借，代码不可直接用。
- **「始终免确认」默认档**：Agent 硬规则要求敏感动作必须卡片审批，不应提供全局免确认；可保留「本轮允许」但需绑定 `approvalId` 与 `canonicalPayloadHash`。
- **「通知栏停止」与后台弹出**：Agent 单会话 + 卡片审批模型不同，按需取舍。

---

## 7. 关键文件索引（GitHub 链接）

> 行号基于 `main` @ `9a2c6fe`，点击可直达。

### 7.1 Skydive / 虚拟屏

- [SkydiveController.kt](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/android/app/src/main/kotlin/io/github/ccch1mneyyy/dsh_app/phone/skydive/SkydiveController.kt)（模式 :2764、setup :856/:900/:936、命令批 :1653）
- [SkydiveProtocol.kt](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/android/app/src/main/kotlin/io/github/ccch1mneyyy/dsh_app/phone/skydive/SkydiveProtocol.kt)（命令 :275、事件 :426）
- [SkydiveStreamSession.kt](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/android/app/src/main/kotlin/io/github/ccch1mneyyy/dsh_app/phone/background/SkydiveStreamSession.kt)（:61-64 双模式）
- [SkydiveSafetyGuard.kt](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/android/app/src/main/kotlin/io/github/ccch1mneyyy/dsh_app/phone/skydive/SkydiveSafetyGuard.kt)
- [SkydiveReconnect.kt](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/android/app/src/main/kotlin/io/github/ccch1mneyyy/dsh_app/phone/skydive/SkydiveReconnect.kt)
- [PrivilegedDisplayCore.kt](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/android/app/src/main/kotlin/io/github/ccch1mneyyy/dsh_app/phone/background/PrivilegedDisplayCore.kt)（createDisplay ~:880）
- [BackgroundDisplayPurpose.kt](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/android/app/src/main/kotlin/io/github/ccch1mneyyy/dsh_app/phone/background/BackgroundDisplayPurpose.kt)
- [BackgroundDisplay.kt](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/android/app/src/main/kotlin/io/github/ccch1mneyyy/dsh_app/phone/background/BackgroundDisplay.kt)
- [SkydiveShellSettings.kt](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/android/app/src/main/kotlin/io/github/ccch1mneyyy/dsh_app/phone/background/SkydiveShellSettings.kt)
- Dart：[skydive_lab_page.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/phone/skydive/skydive_lab_page.dart)、[skydive_channel.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/phone/skydive/skydive_channel.dart)（`SkydiveGrant` :40、模式 :23）、[skydive_state.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/state/skydive_state.dart)、[skydive_more_sheet.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/phone/skydive/skydive_more_sheet.dart)、[skydive_settings_rows.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/phone/skydive/skydive_settings_rows.dart)、[skydive_permissions.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/phone/skydive/skydive_permissions.dart)

### 7.2 手机操控

- [phone_control_screen.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/phone/phone_control_screen.dart)、[phone_state.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/state/phone_state.dart)、[phone_overlay_prefs.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/state/phone_overlay_prefs.dart)
- [always_allow_page.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/phone/always_allow_page.dart)、[app_rules_page.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/phone/app_rules_page.dart)、[phone_unlock_page.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/phone/phone_unlock_page.dart)、[android_shell_page.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/phone/android_shell_page.dart)、[dnd_mode_page.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/phone/dnd_mode_page.dart)
- [phone_skills_page.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/phone/phone_skills_page.dart)、[phone_skill_detail_page.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/phone/phone_skill_detail_page.dart)、[phone_skill_script_page.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/phone/phone_skill_script_page.dart)
- [hold_to_confirm.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/phone/hold_to_confirm.dart)、[a11y_restore_sheet.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/phone/a11y_restore_sheet.dart)、[phone_background_guide.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/phone/phone_background_guide.dart)
- 文档：[phone-control.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/docs/design/phone-control.md)、[phone-runtime.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/docs/design/phone-runtime.md)、[04-phone-control.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/docs/guide/zh/04-phone-control.md)

### 7.3 插件 / 连接器 / MCP

- [official_connectors.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/plugins/official_connectors.dart)（枚举 :24）、[connector_accounts.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/plugins/connector_accounts.dart)、[connectors_page.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/plugins/connectors_page.dart)
- [mcp_import_sheet.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/plugins/mcp/mcp_import_sheet.dart)、[mcp_advanced_fields.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/plugins/mcp/mcp_advanced_fields.dart)、[mcp_server_form_page.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/plugins/mcp/mcp_server_form_page.dart)、[mcp_server_advanced_page.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/plugins/mcp/mcp_server_advanced_page.dart)
- [market_tab.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/plugins/market_tab.dart)、[plugin_detail_sheet.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/plugins/plugin_detail_sheet.dart)、[installed_tab.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/plugins/installed_tab.dart)
- 文档：[08-plugins.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/docs/guide/zh/08-plugins.md)、[native-plugins-protocol.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/docs/design/native-plugins-protocol.md)、[native-plugins-views.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/docs/design/native-plugins-views.md)、[plugin-seams.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/docs/design/plugin-seams.md)、[plugin-config.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/docs/design/plugin-config.md)
- 桥与 SDK：`runtime/bridge/dsh-go-bridge/lib/index.js`、`runtime/bridge/dsh-go-bridge/lib/native/`、`sdk/plugin-kit/`、`market/`

### 7.4 主题 / 字号 / 外观

- [accent.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/themes/accent.dart)（推导规则 :15-39、预设 :127-263）、[theme_pack.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/themes/theme_pack.dart)、[theme_pack_validator.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/themes/theme_pack_validator.dart)、[theme_library.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/themes/theme_library.dart)
- [chat_text_size_tile.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/settings/chat_text_size_tile.dart)、[settings_state.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/state/settings_state.dart)（`ChatTextSize` :159-165）、[appearance_state.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/state/appearance_state.dart)
- [appearance_page.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/settings/appearance/appearance_page.dart)、[wallpaper_section.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/settings/appearance/wallpaper_section.dart)、[launch_screen_section.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/settings/appearance/launch_screen_section.dart)、[tile_style_picker.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/settings/appearance/tile_style_picker.dart)、[app_icon_picker.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/settings/appearance/app_icon_picker.dart)
- [typography.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/theme/typography.dart)、[performance_page.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/settings/performance_page.dart)、[reply_prefs_page.dart](https://github.com/ccch1mneyyy/dsh-Go/blob/main/app/lib/ui/settings/reply_prefs_page.dart)
- 文档：[theme-packs.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/docs/design/theme-packs.md)、[09-appearance.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/docs/guide/zh/09-appearance.md)、[10-settings.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/docs/guide/zh/10-settings.md)

### 7.5 其它

- [docs/architecture.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/docs/architecture.md)（垂线矩阵 §3、护栏 §4）
- [docs/design/agent-hive.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/docs/design/agent-hive.md)、[multi-backend-agents.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/docs/design/multi-backend-agents.md)
- [docs/design/desktop.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/docs/design/desktop.md)、[gateway-relay.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/docs/design/gateway-relay.md)
- [AGENTS.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/AGENTS.md)、[README.md](https://github.com/ccch1mneyyy/dsh-Go/blob/main/README.md)

---

*本文档基于 `main` @ `9a2c6fe`（2026-12-25）的源码与文档整理；项目更新极快，行号可能随提交漂移，引用时以 GitHub 当前源码为准。*
