# M0 验收记录

验证日期：2026-12-22

## 自动检查

执行命令：

```powershell
$env:GRADLE_OPTS='-Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=7890 -Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=7890'
.\scripts\check-env.ps1
.\scripts\verify.ps1
```

结果：

- `check-env.ps1` 退出码 0，输出 `Environment check passed.`
- `verify.ps1` 退出码 0，输出 `BUILD SUCCESSFUL`。
- 单元测试 `AppIdentityTest`：2 项，失败 0，错误 0，跳过 0。
- `lintDebug` 通过。剩余 10 条警告属于目标 SDK、依赖更新提示和自适应图标目录 `ObsoleteSdkInt`，没有阻断构建的 lint 错误。
- `assembleDebug` 成功。

完整构建日志摘要见 [evidence/build.txt](evidence/build.txt)。

## APK

由 `aapt2 dump badging` 和文件校验得到：

- 包名：`com.github.kirer.agent`
- 应用标签：`Agent`
- 版本：`versionCode 1`，`versionName 0.1.0`
- `compileSdkVersion 36`，`targetSdkVersion 35`，`minSdk 33`
- 启动 Activity：`com.github.kirer.agent.MainActivity`
- APK 大小：29109501 字节
- APK SHA-256：`8eebaba4db2768b8e4e932042fcbdde8f4efcc051be54d95a19d42dc48b69e4f`
- 路径：`app/build/outputs/apk/debug/app-debug.apk`

## 真机验证

设备信息见 [evidence/device.txt](evidence/device.txt)。

- 厂商和型号：Xiaomi 2201123C，`cupid`
- Android：13，API 33
- 系统：MIUI 14，`V140`，构建号 `V14.0.22.12.5.DEV`
- 连接状态：`adb devices -l` 显示 `dac1c227 device`

执行：

```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
adb shell am force-stop com.github.kirer.agent
adb shell am start -W -n com.github.kirer.agent/.MainActivity
adb shell dumpsys activity activities
adb logcat -d -t 400
```

结果：

- 首次安装因为 MIUI 的 USB安装 开关关闭而失败。打开开关并确认系统提示后，安装返回 `Success`。
- 冷启动返回 `Status: ok`，`LaunchState: COLD`，`TotalTime: 1037ms`。
- 前台 Activity 为 `com.github.kirer.agent/.MainActivity`。
- `adb logcat` 未发现 `FATAL EXCEPTION` 或应用崩溃记录。
- 截图见 [evidence/launch.png](evidence/launch.png)。截图显示应用名 `Agent`、单会话说明、包名和会话 `main`，没有业务二级页面。

## 需求验收

| 需求 | 结论 | 证据 |
| --- | --- | --- |
| M0-F-01 应用身份和唯一入口 | PASS | aapt2 输出、`AndroidManifest.xml`、启动 Activity |
| M0-F-02 `AGENTS.md` 入口 | PASS | 根目录 `AGENTS.md` |
| M0-F-03 状态、路线图、追踪、ADR、决策日志 | PASS | `docs/` 对应文件 |
| M0-F-04 阶段五类文档和 M0 文档 | PASS | 本目录 |
| M0-F-05 Gradle wrapper 和版本目录 | PASS | `gradlew`、`gradle/wrapper/`、`gradle/libs.versions.toml` |
| M0-F-06 Kotlin、Compose、Room 构建接线 | PASS | Gradle 构建成功，KSP 和 Compose 任务执行 |
| M0-F-07 单会话占位界面 | PASS | 真机截图 |
| M0-F-08 身份单元测试 | PASS | 2 项通过 |
| M0-F-09 Windows 和 POSIX 验证脚本 | PASS on Windows，UNVERIFIED on POSIX | `verify.ps1` 实跑通过；`verify.sh` 和 `check-env.sh` 已通过 Git sh 的 `-n` 语法检查，未在 macOS 或 Linux 运行 |
| M0-F-10 GitHub Actions 草稿 | UNVERIFIED | 工作流已提交，未在 GitHub 运行 |
| M0-F-11 真机安装启动 | PASS | `Success`、`Status: ok`、截图 |
| M0-F-12 交接文档 | PASS | `HANDOFF.md` |
| M0-N-01 新电脑复现 | PASS on Windows，其他系统未验证 | 环境检查、构建日志 |
| M0-N-02 不提交密钥和本机路径 | PASS | `.gitignore`，待最终提交检查 |
| M0-N-03 单一模块 | PASS | `settings.gradle.kts` 只包含 `:app` |
| M0-N-04 一条脚本执行检查 | PASS | `verify.ps1` |
| M0-N-05 文档与代码一致 | PASS | 最终审查 |
| M0-N-06 单模型 | PASS | 无模型调用代码 |

## 未验证项

- Android 15 和 HyperOS 专项能力，当前设备为 Android 13、MIUI 14。
- GitHub Actions 实际运行。
- macOS 和 Linux 上 `verify.sh`、`check-env.sh` 的实际运行。
- Room 业务 schema、迁移和持久化行为，按计划在 M2 实现和验证。
- 真实模型端点调用，M2 使用假网关测试。
