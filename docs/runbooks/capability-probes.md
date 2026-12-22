# 能力探针操作

M1 探针只在 Debug 构建中注册和显示。Release 不包含探针组件。

## 构建和安装

```powershell
$env:GRADLE_OPTS='-Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=7890 -Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=7890'
.\scripts\verify.ps1
adb install -r app\build\outputs\apk\debug\app-debug.apk
adb shell am start -W -n com.github.kirer.agent/.MainActivity
```

小米 MIUI 安装时需要在手机上确认 USB安装提示。发布测试通知前授予通知权限：

```powershell
adb shell pm grant com.github.kirer.agent android.permission.POST_NOTIFICATIONS
```

## 启用无障碍探针

直接修改设置可能被 MIUI 撤销。请在系统设置中操作：

1. 打开 **设置 > 无障碍 > 已下载的应用**。
2. 打开 **Agent**。
3. 打开使用开关，勾选风险确认框，点击 **确定**。
4. 返回应用，点击 **运行基础探测**。

## 启用通知监听

```powershell
adb shell cmd notification allow_listener com.github.kirer.agent/com.github.kirer.agent.probe.ProbeNotificationListenerService
```

应用重装后如果显示“已授权但未连接”，先撤销再允许：

```powershell
adb shell cmd notification disallow_listener com.github.kirer.agent/com.github.kirer.agent.probe.ProbeNotificationListenerService
adb shell cmd notification allow_listener com.github.kirer.agent/com.github.kirer.agent.probe.ProbeNotificationListenerService
```

## 采集结果

```powershell
adb shell run-as com.github.kirer.agent cat files/capability-report.json
adb shell run-as com.github.kirer.agent cat files/capability-surface.json
```

基础报告保存到 `docs/phases/M1-capability-probes/evidence/capability-report.json`。安全窗口和 WebView 结果分别保存。

## 安全窗口和 WebView

在探针面板点击 **安全窗口探测** 或 **WebView 探测**。`FLAG_SECURE` 窗口下 `screencap` 可能生成 0 字节文件，这是有效结果。Android 13 无法自动区分安全窗口截图错误，状态保持 UNVERIFIED。

## 保活观察

```powershell
.\scripts\probe-keepalive.ps1
```

脚本会启动应用，切 HOME，息屏 10 秒，亮屏，然后强杀。输出 PID 变化，不修改仓库。

## 恢复设备状态

测试后关闭 Agent 无障碍服务，并移除通知监听：

```powershell
adb shell cmd notification disallow_listener com.github.kirer.agent/com.github.kirer.agent.probe.ProbeNotificationListenerService
```

无障碍服务在系统设置中关闭。M1 测试前的原始设置和恢复结果见 `docs/phases/M1-capability-probes/evidence/device-settings.txt`。
