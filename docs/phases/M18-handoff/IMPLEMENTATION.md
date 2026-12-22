# M18 实现

## 代码范围

- `VirtualDisplaySession.kt`、`ScreenControl.kt`：显式接管与交还、定向输入、展示生命周期及互斥观察周期。
- `BrowserSearch.kt`、`VirtualSearch.kt`：公开网页入口、当前窗口重读、受限分页、HTML 正文回退及旧应用搜索路径。
- `PublicArticle.kt`、`WebPage.kt`：公开 HTTPS 地址限制、静态正文提取、敏感页面过滤。
- `OrchestratorAgent.kt`、`ExecutionRisk.kt`、`Plan.kt`：仅允许本轮明确指定的网页，禁止改写/提醒重放，不学习网页目标。
- `Conclusion.kt`、`Progress.kt`：白名单表格、列表、步骤和条形组件，模型汇总失败时保留本地摘录表。

## 验证

2026-12-22，使用 JDK 17 和临时 Gradle init 脚本（仅本机，仓库外）完成：

- `testDebugUnitTest`：63 项通过，0 失败。
- `lintDebug`：0 error。
- `assembleDebug`：成功，生成 `app/build/outputs/apk/debug/app-debug.apk`。

原始默认依赖源存在代理 TLS 握手失败，临时配置改用阿里云镜像后完成验证；未修改仓库中的仓库配置。

## 偏差与限制

- 本阶段文档在代码实现后补齐，不改变 `方案.md`。
- `docs/UI参考.html` 是界面参考，不是已上线页面；其中 API Key 为演示占位值。
- 尚未安装本次 APK，手动接管、网页跨站读取和组件渲染均无设备验收证据。
- `gradlew`、`scripts/verify.sh` 在 Git 中仍为 100644，macOS/Linux 需通过 `sh` 调用；这是既有问题，本次未改文件模式。
