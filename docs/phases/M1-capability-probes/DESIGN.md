# M1 能力探针设计

## 探针边界

探针是 debug 构建的临时诊断工具。它复用 `MainActivity` 内的单一会话界面，只在 `BuildConfig.DEBUG` 为真时显示面板。它不进入生产 Driver，不申请正式业务权限以外的能力。

新增一个 debug-only 的 `ProbeSurfaceActivity`，用于受控的 `FLAG_SECURE` 和 WebView 测试。生产 Release 不包含该 Activity 或相关 manifest 条目。

## 数据形状

```kotlin
enum class ProbeStatus { PASS, FAIL, BLOCKED, UNVERIFIED }

data class CapabilityProbeResult(
    val id: String,
    val title: String,
    val status: ProbeStatus,
    val detail: String,
    val evidence: String? = null,
)

data class CapabilityReport(
    val generatedAt: String,
    val device: DeviceInfo,
    val results: List<CapabilityProbeResult>,
)
```

`DeviceInfo` 记录 `manufacturer`、`model`、`device`、`androidRelease`、`sdkInt`、`buildIncremental`。报告不记录通知正文、页面文本、账号、验证码或令牌。

## 探针组件

### 无障碍

- `ProbeAccessibilityService` 在 manifest 中声明，权限为 `BIND_ACCESSIBILITY_SERVICE`，配置 `canRetrieveWindowContent` 和 `canPerformGestures`。
- 服务保存连接状态和当前窗口快照，不保存页面文本内容，只保存节点数、可点击节点数、包名和读取是否成功。
- 点击探测使用面板中文字为 `M1 点击目标` 的受控按钮。探针调用 `performAction(ACTION_CLICK)`，并读取该按钮的点击计数确认变化。

### 通知与 RemoteInput

- `ProbeNotificationListenerService` 在 manifest 中声明，权限为 `BIND_NOTIFICATION_LISTENER_SERVICE`。
- 探针只统计 `activeNotifications` 数量、动作总数和带 RemoteInput 的动作数。
- 调试面板可发布一条本地测试通知，动作携带 `RemoteInput`，用于验证监听器能读到 RemoteInput 元数据。测试通知不连接真实联系人，不发送消息。

### Shizuku

- 引入 `dev.rikka.shizuku:api` 和 `provider` 13.1.5，声明 `ShizukuProvider`。
- 探测安装包是否存在、`Shizuku.pingBinder()` 是否成功、版本和权限状态。
- 未安装或 Binder 不可用时返回 BLOCKED。M1 不申请 Shizuku 权限，不运行服务端代码。

### VirtualDisplay

- 使用 `ImageReader` 创建离屏 Surface，调用 `DisplayManager.createVirtualDisplay`。
- 捕获成功结果或异常。成功时立即释放 `VirtualDisplay` 和 `ImageReader`。
- 结果只用于判断是否继续探索 VirtualDisplay，不表示自动化可用。

### 安全窗口和 WebView

- `ProbeSurfaceActivity` 通过 intent extra `mode` 选择 `secure` 或 `web`。
- `secure` 设置 `FLAG_SECURE` 并显示固定文本。Android 13 的 `AccessibilityService` 没有 `ERROR_TAKE_SCREENSHOT_SECURE_WINDOW` 常量，因此该设备只能记录节点读取结果，截图安全检测标记 UNVERIFIED。
- `web` 使用系统 WebView 加载固定 HTML，包含标题和按钮文本，探测无障碍节点是否能读到这些文本。
- 探测结果写入内部 `capability-surface.json` 并在页面显示。Activity 只用于调试。

### 保活观察

- `scripts/probe-keepalive.ps1` 在主机侧启动应用，记录 PID，执行 HOME、息屏、等待、亮屏，再比较 PID 和前台状态。
- 强杀测试使用 `am force-stop`，预期进程消失。它验证的是杀进程结果，不是保活成功。

## 界面

面板位于 `SingleSessionScreen` 底部，显示设备摘要、探针列表、状态和操作按钮。按钮只做以下动作：

- 运行基础探测。
- 打开无障碍设置。
- 打开通知监听设置。
- 发布 RemoteInput 测试通知。
- 运行无障碍点击探测。
- 打开安全窗口探测。
- 打开 WebView 探测。

这些按钮仍在唯一会话页面内，不增加业务导航。

## 报告和证据

- 应用内部文件：`files/capability-report.json` 和 `files/capability-surface.json`。
- 主机通过 `adb shell run-as com.github.kirer.agent cat files/...` 采集。
- 结果文档位于 `docs/phases/M1-capability-probes/evidence/`。
- 能力矩阵写入 `docs/phases/M1-capability-probes/ACCEPTANCE.md`。

## 构建和权限

- `BuildConfig` 开启，用于 debug 面板开关。
- Debug manifest 增加 `POST_NOTIFICATIONS` 权限和 `ProbeSurfaceActivity`。主 manifest 只包含无障碍服务和通知监听服务声明；这些服务在 Release 中仍存在，但不自动启动，也不连接外部服务。
- 继续使用 `verify.ps1` 的测试、lint 和 Debug 构建。

## 风险

- MIUI 可能限制通过 ADB 开启无障碍服务或通知监听，需要记录真实系统行为。
- WebView 节点暴露受系统 WebView 版本和页面影响，结果只代表当前设备。
- `DisplayManager.createVirtualDisplay` 可能抛出安全异常，这是有效结论，不绕过权限。
