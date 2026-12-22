# M1 验收记录

验证日期：2026-12-22
验证设备：Xiaomi 2201123C，Android 13，SDK 33，MIUI 14，构建号 `V14.0.22.12.5.DEV`

## 构建检查

```powershell
$env:GRADLE_OPTS='-Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=7890 -Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=7890'
.\scripts\verify.ps1
.\gradlew.bat assembleRelease
```

- `verify.ps1` 退出码 0，`BUILD SUCCESSFUL`。
- 单元测试 2 项通过，失败 0，错误 0。
- `lintDebug` 通过，无新增 lint 错误。
- Debug APK 构建成功。
- Release APK 构建成功：`app/build/outputs/apk/release/app-release-unsigned.apk`。
- Release APK manifest 不包含 `ProbeSurfaceActivity`、`ProbeAccessibilityService` 或 `ProbeNotificationListenerService`。

## 能力矩阵

| 能力 | 结论 | 实际结果 | 证据 |
| --- | --- | --- | --- |
| 无障碍读取节点树 | PASS | 49 个节点，8 个可点击，包名 `com.github.kirer.agent`，目标文本可见 | `evidence/capability-report.json` |
| 无障碍点击 | PASS | `actionAccepted=true`，受控目标点击计数 `3->4` | `evidence/capability-report.json` |
| 通知监听 | PASS | 13 条活动通知，1 个动作，1 个 RemoteInput 动作 | `evidence/capability-report.json` |
| RemoteInput 元数据 | PASS | 本地测试通知被监听器识别为 1 个 RemoteInput 动作 | `evidence/capability-report.json` |
| RemoteInput 真实回复发送 | UNVERIFIED | 只发布本地测试通知，未向第三方 App 发送回复 | 设计范围 |
| Shizuku | BLOCKED | 应用未安装，Binder 不可用 | `evidence/capability-report.json` |
| VirtualDisplay | PASS，仅 API 创建 | 创建私有 320x240 虚拟屏，displayId=8，密度 160，随后释放 | `evidence/capability-report.json` |
| FLAG_SECURE 截图限制 | PASS | `screencap` 在安全窗口输出 0 字节文件 | `evidence/secure-screenshot.txt` |
| FLAG_SECURE 自动识别 | UNVERIFIED | Android 13 上无障碍仍可读 13 个节点，当前 SDK 缺少截图安全错误码 | `evidence/surface-secure.json` |
| WebView 节点可读性 | PASS | 固定测试文本可读，节点 16，可点击节点 1 | `evidence/surface-webview.json`、`evidence/webview-probe.png` |
| 切后台 3 秒 | PASS | PID `23043` 保持不变 | `evidence/keepalive.txt` |
| 息屏 10 秒后进程存活 | PASS | PID `23043` 保持不变 | `evidence/keepalive.txt` |
| 亮屏后进程存活 | PASS | PID `23043` 保持不变 | `evidence/keepalive.txt` |
| 强杀进程 | PASS，预期终止 | `am force-stop` 后 PID 为空 | `evidence/keepalive.txt` |
| Android 15 与 HyperOS 专项 | UNVERIFIED | 当前只有 Android 13、MIUI 14 设备 | `evidence/device-settings.txt` |

## 设备状态

- 测试前无障碍服务只有 `com.boyai.auma/...SelectToSpeakService`。测试后恢复为同一值。
- 测试前通知监听器包含系统原有的 3 个组件。测试后恢复为同样的 3 个组件。
- 探针测试通知已清除。
- M0 开启的开发者选项 **USB安装** 保持开启。
- 探针服务启用时，MIUI 要求用户在系统设置中确认风险提示。直接通过 `settings put` 添加会被撤销。
- 强制停止应用后，MIUI 会关闭探针无障碍服务。

## 需求验收

| 需求 | 结论 | 说明 |
| --- | --- | --- |
| M1-F-01 Debug 面板，Release 隐藏 | PASS | `BuildConfig.DEBUG` 控制，Release manifest 无探针组件 |
| M1-F-02 运行基础探测并显示状态 | PASS | 真机截图和 JSON |
| M1-F-03 设备身份 | PASS | JSON 中记录厂商、型号、Android、SDK、构建号 |
| M1-F-04 无障碍启用、连接、节点和可点击节点 | PASS | 49 个节点，8 个可点击 |
| M1-F-05 无障碍点击确认计数 | PASS | 3->4 |
| M1-F-06 通知监听统计 | PASS | 13 条通知，1 个动作，1 个 RemoteInput 动作 |
| M1-F-07 发布 RemoteInput 测试通知 | PASS | 修复可变 PendingIntent 后发布成功 |
| M1-F-08 Shizuku 状态 | BLOCKED | 未安装 |
| M1-F-09 VirtualDisplay 尝试和释放 | PASS | displayId=8 创建并释放 |
| M1-F-10 写入 JSON 且不含正文 | PASS | `capability-report.json` 只含统计和固定测试文本结果 |
| M1-F-11 安全窗口探针 | PASS，自动识别 UNVERIFIED | 截图 0 字节，无障碍仍可读 |
| M1-F-12 WebView 探针 | PASS | 固定文本可读 |
| M1-F-13 保活脚本 | PASS | HOME、息屏、亮屏、强杀均有输出 |
| M1-N-01 不执行真实外部副作用 | PASS | 只发布本地测试通知，没有发送真实消息 |
| M1-N-02 不可用项不伪造通过 | PASS | Shizuku、Android 15、FLAG_SECURE 自动识别均标注 |
| M1-N-03 Release 无探针组件 | PASS | Release manifest 检查 |
| M1-N-04 探针与未来 Driver 隔离 | PASS | `probe` 包独立，未进入生产网关 |
| M1-N-05 继续使用现有构建脚本 | PASS | `verify.ps1` 通过 |

## 证据

- [capability-report.json](evidence/capability-report.json)
- [surface-secure.json](evidence/surface-secure.json)
- [surface-webview.json](evidence/surface-webview.json)
- [secure-screenshot.txt](evidence/secure-screenshot.txt)
- [keepalive.txt](evidence/keepalive.txt)
- [device-settings.txt](evidence/device-settings.txt)
- [build.txt](evidence/build.txt)
- [m1-panel.png](evidence/m1-panel.png)
- [m1-report.png](evidence/m1-report.png)
- [webview-probe.png](evidence/webview-probe.png)
