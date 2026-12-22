# ADR-0001 技术与构建版本基线

- 状态：已接受
- 日期：2026-12-22
- 阶段：M0

## 背景

项目需要可重复构建的 Android 应用，当前机器已缓存 AGP 8.13.0、Kotlin 2.2.21 和 Gradle 8.13，并安装 JDK 17。仓库需要固定版本，避免不同电脑解析到不同依赖。

## 决定

- 语言：Kotlin 2.2.21。
- Android Gradle Plugin：8.13.0。
- Gradle wrapper：8.13。
- JDK 工具链：17。
- UI：Jetpack Compose，Compose BOM 2025.11.01。
- 持久化：Room 2.8.5，KSP 2.2.21-2.0.5。
- 测试：JUnit 4.13.2。
- 版本全部写入 `gradle/libs.versions.toml`。

## 理由

这套组合与现有缓存、JDK 17 和 SDK 35、36 一致，避免在 M0 引入 alpha 构建工具。版本目录让所有电脑使用同一组版本。

## 后果

- 升级 AGP、Kotlin、Compose 或 Room 需要单独验证，并更新本 ADR 或新增 ADR。
- M0 只验证构建、单元测试和设备启动，不验证 Room 业务逻辑。Room 行为在 M2 验证。
- 不使用需要额外模型或网络服务的构建插件。
