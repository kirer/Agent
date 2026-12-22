# M1 实现记录

## 完成内容

- 在 debug manifest 中注册 `ProbeAccessibilityService`、`ProbeNotificationListenerService`、`ProbeSurfaceActivity` 和 Shizuku provider。
- 增加 `POST_NOTIFICATIONS` 调试权限、无障碍服务配置和 `BuildConfig`。
- 增加 `probe` 包：数据模型、JSON 存储、无障碍探针服务、通知监听探针服务、RemoteInput 测试通知、基础探测 runner、探针面板和测试窗口。
- 在唯一会话界面中增加仅 Debug 可见的 M1 能力探针面板。Release 不显示面板，也不注册探针组件。
- 增加 `scripts/probe-keepalive.ps1` 和 `scripts/probe-keepalive.sh`。

## 文件

应用：

- `app/src/debug/AndroidManifest.xml`
- `app/src/main/res/xml/accessibility_service_config.xml`
- `app/src/main/java/com/github/kirer/agent/probe/ProbeModels.kt`
- `app/src/main/java/com/github/kirer/agent/probe/ProbeStore.kt`
- `app/src/main/java/com/github/kirer/agent/probe/ProbeAccessibilityService.kt`
- `app/src/main/java/com/github/kirer/agent/probe/ProbeNotificationListenerService.kt`
- `app/src/main/java/com/github/kirer/agent/probe/ProbeNotifications.kt`
- `app/src/main/java/com/github/kirer/agent/probe/CapabilityProbeRunner.kt`
- `app/src/main/java/com/github/kirer/agent/probe/ProbeSurfaceActivity.kt`
- `app/src/main/java/com/github/kirer/agent/probe/ProbePanel.kt`
- `app/src/main/java/com/github/kirer/agent/ui/session/SingleSessionScreen.kt`
- `app/build.gradle.kts`、`gradle/libs.versions.toml`

脚本：

- `scripts/probe-keepalive.ps1`
- `scripts/probe-keepalive.sh`

## 实施步骤

1. 先写 M1 需求和设计，再实现探针。
2. 首次构建通过。未授权时基础探测输出无障碍 BLOCKED、通知监听 BLOCKED、Shizuku BLOCKED、VirtualDisplay PASS。
3. 通过 `settings put` 添加无障碍服务后，MIUI 撤销了该设置。改为在系统设置中打开 Agent 无障碍服务，并确认 MIUI 风险提示后，服务保持启用。脚本自动点击风险提示时需要点击复选框圆圈位置，不能只点文字中心。
4. 通过 `adb shell cmd notification allow_listener` 启用通知监听。应用重装后出现“已授权但未连接”，切换监听器后重新绑定。
5. 第一次发布 RemoteInput 测试通知时应用崩溃。日志显示 `IllegalArgumentException: PendingIntents attached to actions with remote inputs must be mutable`。将动作 PendingIntent 从 `FLAG_IMMUTABLE` 改为 `FLAG_MUTABLE`，并捕获发布异常，重新构建后通知发布成功。
6. 测试 `ProbeSurfaceActivity` 时，Android 13 上 `FLAG_SECURE` 使 `screencap` 输出 0 字节文件，但无障碍仍读取到 13 个节点和预期文本。自动识别状态保持 UNVERIFIED。
7. WebView 测试页面在系统 WebView 中可被无障碍读取，检测到固定文本，节点数 16。
8. 运行保活观察脚本。HOME、10 秒息屏和亮屏后 PID 保持 `23043`；强杀后 PID 为空。脚本首次因为最后一次 `pidof` 返回 1 而以 1 退出，已补 `exit 0` 并复跑通过。
9. `assembleRelease` 成功，检查 Release APK manifest，不包含探针 Activity 和两个探针服务。
10. 测试后恢复设备原有无障碍和通知监听设置，并清除测试通知。

## 已知限制

- Shizuku 未安装，无法探测 Binder 权限和重连。
- Android 13 缺少安全截图错误码，`FLAG_SECURE` 自动检测未验证。
- 真实第三方通知的 RemoteInput 回复发送未验证，M3 再测。
- WebView 结果只代表当前测试页面和系统 WebView 版本。
- VirtualDisplay 只验证创建和释放，不验证输入、Activity 启动或生产可用性。
- 强杀后 MIUI 会关闭探针无障碍服务，需要重新在设置中开启。
