# 构建与设备验收

本文说明如何产生可交接的验证证据。命令在项目根目录执行。

## 默认检查

Windows:

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug --console=plain
```

macOS 或 Linux:

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug --console=plain
```

验收记录必须包含退出码、任务结果和 APK 路径。只看最后一行日志不算证据。

## 安装和启动

```powershell
adb devices -l
adb install -r app\build\outputs\apk\debug\app-debug.apk
adb shell am force-stop com.github.kirer.agent
adb shell am start -W -n com.github.kirer.agent/.MainActivity
adb shell dumpsys activity activities | Select-String -Pattern 'com.github.kirer.agent'
```

macOS 或 Linux 使用对应的 shell 命令。启动结果应显示 `Status: ok`，前台 Activity 应为 `com.github.kirer.agent/.MainActivity`。

小米 MIUI 设备首次安装可能弹出 **USB安装提示**。先确认开发者选项中的 **USB安装** 已开启，再在 `adb install` 运行时点击手机上的 **继续安装**。如果无人确认或超时，命令返回 `INSTALL_FAILED_USER_RESTRICTED`。该提示属于设备安全确认，不在仓库中绕过。

## 截图证据

```powershell
adb exec-out screencap -p > docs\phases\M0-engineering-baseline\evidence\launch.png
```

PowerShell 直接重定向二进制输出可能损坏图片。更稳妥的方式是先保存到设备，再拉取：

```powershell
adb shell screencap -p /sdcard/agent-m0.png
adb pull /sdcard/agent-m0.png docs\phases\M0-engineering-baseline\evidence\launch.png
adb shell rm /sdcard/agent-m0.png
```

查看截图，确认应用名称、单会话占位内容和无崩溃。

## 日志

```powershell
adb logcat -d -t 300 | Select-String -Pattern 'AndroidRuntime|FATAL EXCEPTION|com.github.kirer.agent'
```

日志不得包含验证码、通知正文、令牌或密钥。

## 记录结果

在阶段 `ACCEPTANCE.md` 写清楚：

- 验证时间、设备型号、Android 版本、构建号和包名。
- 每条命令的退出码或关键输出。
- 产物路径和截图路径。
- 通过、失败、阻塞或未验证的结论。

失败和未验证项必须保留原因，不写成通过。
