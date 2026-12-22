# 当前状态

更新时间：2026-12-22

M0 实现提交：`f9f75b7`。本文件的最终更新是交接文档提交。

## 当前阶段

M0 工程与协作基线已完成。下一阶段是 M1 真机能力探针与设备能力矩阵，尚未开始。

## 已完成

- 本地 Git 仓库，`main` 分支。
- 根入口、文档地图、路线图、治理规则、架构基线、需求追踪表、ADR 和决策日志。
- M0 需求、设计、实现、验收和交接文档。
- Kotlin、Compose、Room 构建骨架，Gradle wrapper 和版本目录。
- 应用名 `Agent`，包名 `com.github.kirer.agent`，唯一 `MainActivity` 和单会话占位界面。
- 单元测试 2 项通过，`lintDebug` 通过，`assembleDebug` 通过。
- 小米 12 真机安装、冷启动、前台 Activity 和截图证据。

## 已验证

- Windows 11 环境：JDK 17、Android SDK platform 36、build-tools 36.0.0、Gradle wrapper 8.13。
- `.\scripts\verify.ps1` 退出码 0，`BUILD SUCCESSFUL`。
- APK 包名 `com.github.kirer.agent`，应用标签 `Agent`，版本 `0.1.0`，`compileSdk 36`，`targetSdk 35`。
- 小米 12，型号 `2201123C`，Android 13，MIUI 14，构建号 `V14.0.22.12.5.DEV`。
- 设备冷启动 `Status: ok`，前台 Activity 为 `com.github.kirer.agent/.MainActivity`。

## 未验证或已知限制

- Android 15 和 HyperOS 专项能力未验证。当前只有 Android 13、MIUI 14 设备。
- GitHub Actions 工作流尚未在远端运行。
- POSIX 脚本已通过 Git sh 语法检查，尚未在 macOS 或 Linux 实机运行。
- Room 只有依赖和构建接线，业务 schema 与迁移在 M2 落地。
- 真实模型网络调用未实现。当前只有 DSH 路由，Android 应用后续使用可配置端点和假网关测试。
- 远端 Git 仓库尚未配置。

## 下一步

进入 M1。先写 `docs/phases/M1-capability-probes/` 下的需求、设计和实现计划，再实现能力探针，在小米 12 上记录 PASS、FAIL、BLOCKED 或 UNVERIFIED。

## 复现命令

```powershell
.\scripts\check-env.ps1
.\scripts\verify.ps1
adb install -r app\build\outputs\apk\debug\app-debug.apk
adb shell am start -W -n com.github.kirer.agent/.MainActivity
```

证据见 [M0 ACCEPTANCE.md](phases/M0-engineering-baseline/ACCEPTANCE.md)。
