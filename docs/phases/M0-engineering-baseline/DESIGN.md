# M0 工程设计

## 设计目标

以最小工程骨架建立后续阶段可复用的构建、文档和验证规则。M0 不提前实现业务，避免未经验证的数据模型和接口固化。

## 技术选择

- 单一 `:app` 模块。
- Kotlin 2.2.21，AGP 8.13.0，Gradle 8.13，JDK 17。
- Compose BOM 2025.11.01，Material 3。
- Room 2.8.5 与 KSP 2.2.21-2.0.5 只做依赖和构建接线，业务 schema 在 M2 设计。
- `compileSdk 36`，`targetSdk 35`，`minSdk 33`。
- 版本固定到 `gradle/libs.versions.toml`。

相关决定见 [ADR-0001](../../decisions/ADR-0001-technology-stack.md)、[ADR-0002](../../decisions/ADR-0002-sdk-baseline.md)、[ADR-0003](../../decisions/ADR-0003-single-module.md) 和 [ADR-0006](../../decisions/ADR-0006-compile-sdk-36.md)。

## 应用身份和数据形状

`AppIdentity` 是纯 Kotlin 常量对象：

- `APP_NAME = "Agent"`
- `PACKAGE_NAME = "com.github.kirer.agent"`
- `MAIN_SESSION_ID = "main"`

它先固定名称、包名和会话 ID，避免 UI、测试和后续路由各自写字符串。M0 不定义任务、审批或 Skill 的数据实体。

## 界面

`MainActivity` 是唯一 Activity。Compose 内容只有一个 `SingleSessionScreen` 占位。界面显示应用名、当前阶段和后续阶段说明。没有导航组件，没有业务二级页面，没有权限申请。

主题使用 Material 3，支持浅色和深色。M0 不实现卡片交互。

## 构建布局

```text
.
├── AGENTS.md
├── README.md
├── app/
│   ├── build.gradle.kts
│   └── src/main/java/com/github/kirer/agent/
│       ├── AgentApplication.kt 或 MainActivity.kt
│       ├── core/AppIdentity.kt
│       └── ui/
├── gradle/libs.versions.toml
├── gradle/wrapper/
├── scripts/
├── docs/
├── gradlew
└── gradlew.bat
```

## 文档结构

- 根入口：`AGENTS.md`、`README.md`、`CONTRIBUTING.md`。
- 状态与路线：`docs/status.md`、`docs/roadmap.md`。
- 治理：`docs/governance/collaboration.md`。
- 架构：`docs/architecture/`。
- 阶段：`docs/phases/M0-engineering-baseline/`。
- 决策：`docs/decisions/`，ADR 和 `decisions.tsv`。
- 操作手册：`docs/runbooks/`。
- 需求源：根目录 `方案.md`，不改写。

## 验证设计

1. `./gradlew testDebugUnitTest` 运行身份常量单元测试。
2. `./gradlew lintDebug` 检查 Android 资源、清单和代码静态问题。
3. `./gradlew assembleDebug` 生成 APK。
4. 脚本统一执行以上任务。
5. 设备侧安装、启动、查询前台 Activity 和截图。

CI 工作流使用 JDK 17 和 Android SDK，执行同样三个 Gradle 任务。没有远端前保持草稿状态。

## 安全与隐私

不申请任何 Android 权限。不包含密钥和网络调用。不提交本机 SDK 路径。应用界面不展示真实通知、用户数据或凭据。

## 退出条件

见 [REQUIREMENTS.md](REQUIREMENTS.md) 的验收条件。实际结果在 [ACCEPTANCE.md](ACCEPTANCE.md) 记录。
