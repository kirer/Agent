# M0 实现记录

## 完成内容

- 初始化本地 Git 仓库，默认分支 `main`，尚未配置远端。
- 建立 `AGENTS.md`、`README.md`、`CONTRIBUTING.md`、`CHANGELOG.md` 和 `.gitignore`。
- 建立 `docs/` 下的状态、路线图、治理、架构、追踪表、运行手册、ADR 和阶段文档。
- 生成 Gradle wrapper 8.13，固定 AGP 8.13.0、Kotlin 2.2.21、KSP 2.2.21-2.0.5。
- 建立单一 `:app` 模块，应用名 `Agent`，包名 `com.github.kirer.agent`。
- 接入 Compose Material 3 和 Room 依赖，KSP 已参与构建。
- 实现 `MainActivity`、`AgentTheme`、`SingleSessionScreen` 和 `AppIdentity`。
- 增加应用自适应图标和禁止云备份、设备迁移的规则。
- 增加 `scripts/verify.ps1`、`scripts/verify.sh`、`scripts/check-env.ps1`、`scripts/check-env.sh` 和 `.github/workflows/android-ci.yml`。
- 在小米 12 上安装、冷启动并截图。

## 实际文件

根目录：

- `settings.gradle.kts`
- `build.gradle.kts`
- `gradle.properties`
- `gradle/libs.versions.toml`
- `gradlew`、`gradlew.bat`
- `gradle/wrapper/gradle-wrapper.jar`、`gradle/wrapper/gradle-wrapper.properties`

应用：

- `app/build.gradle.kts`
- `app/proguard-rules.pro`
- `app/src/main/AndroidManifest.xml`
- `app/src/main/java/com/github/kirer/agent/MainActivity.kt`
- `app/src/main/java/com/github/kirer/agent/core/AppIdentity.kt`
- `app/src/main/java/com/github/kirer/agent/ui/theme/AgentTheme.kt`
- `app/src/main/java/com/github/kirer/agent/ui/session/SingleSessionScreen.kt`
- `app/src/test/java/com/github/kirer/agent/core/AppIdentityTest.kt`
- `app/src/main/res/` 下的字符串、主题、颜色、图标和数据提取规则

## 实现步骤和偏差

1. 先写治理、架构和 M0 需求设计，再生成工程代码。
2. 使用本机缓存的 Gradle 8.13 生成 wrapper。本机 Gradle 需要代理才能访问分发地址，因此运行时通过环境变量传入本机代理，未写入仓库。
3. 第一次构建因 `activity-compose 1.11.0` 和 `core-ktx 1.17.0` 要求 `compileSdk >= 36` 失败。按 ADR-0006 将 `compileSdk` 调整为 36，`targetSdk` 保持 35，环境检查脚本和 CI 同步更新。
4. 第二次构建通过。lint 指出缺少应用图标和备份规则，补充自适应图标和 `data_extraction_rules.xml`。
5. 将自适应图标从 `mipmap-anydpi-v26` 移到 `mipmap-anydpi` 后，AAPT 无法找到 `mipmap/ic_launcher`。回退到 `mipmap-anydpi-v26` 并保留 `monochrome` 标签。保留一条 `ObsoleteSdkInt` 警告。
6. 真机安装第一次返回 `INSTALL_FAILED_USER_RESTRICTED: Install canceled by user`。检查确认是 MIUI 的 USB安装开关未开。打开开发者选项的 **USB安装** 后，`adb install` 运行时手机会弹出确认框，需要在倒计时内点击 **继续安装**。确认后安装返回 `Success`。
7. 当前设备 USB安装 已保持开启，后续阶段安装可继续使用；其他电脑或设备需要按 [dev-environment.md](../../runbooks/dev-environment.md) 设置。

## 验证命令

```powershell
$env:GRADLE_OPTS='-Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=7890 -Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=7890'
.\scripts\check-env.ps1
.\scripts\verify.ps1
```

## 已知问题

- lint 仍报告 `OldTargetApi`、依赖版本可更新和 `ObsoleteSdkInt` 警告。`targetSdk 35` 与固定依赖版本是有意选择，`v26` 目录是当前 AAPT 可构建的图标位置。构建和 lint 任务均通过。
- `verify.sh`、`check-env.sh` 和 GitHub Actions 尚未在其他平台或远端运行。
- Room schema 尚未实现，按计划在 M2 落地。
