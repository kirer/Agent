# M25 实现记录

## 文件与改动

- 应用搜索（ADR-0025）：`runtime/AppQuery.kt`、`runtime/SearchRows.kt`、`runtime/VirtualSearch.kt`、`runtime/BrowserSearch.kt`、`orchestrator/ExecutionRisk.kt`、`orchestrator/OrchestratorAgent.kt`、`ui/session/Progress.kt`、`ui/session/SingleSessionScreen.kt`；测试 `AppQueryTest.kt`。
- dsh-Go 借鉴（T01–T66）：见 [ACCEPTANCE-dsh-go-borrow.md](ACCEPTANCE-dsh-go-borrow.md) 逐项列出文件。新增 `execution/SafetyGuard.kt`、`execution/ReconnectBackoff.kt`、`execution/DisplayStep.kt`、`runtime/TaskIdleTimeout.kt`、`runtime/ScreenOff.kt`、`memory/MemoryCards.kt`、`policy/ReplyPrivacy.kt`、`notification/NotificationSelection.kt`、`notification/NotificationSnapshot.kt` 等；测试见 `app/src/test/java/com/github/kirer/agent/` 下对应目录。

## 命令

- `./gradlew testDebugUnitTest`（本机需离线仓库镜像：Maven Central 直连 TLS 失败，用 `/tmp/aliyun.init.gradle.kts`）
- `./gradlew lintDebug assembleDebug`

## 偏差与风险

- 虚拟屏兼容路径（旧系统）无焦点隔离；IME 隐藏在 Android 12 被隐藏 API 拒绝。
- 多数改动为单测/组件级验证，真机端到端只覆盖虚拟屏创建/派发/锁屏守卫与冷启动冒烟。
- T55–T66 在 Codex 额度用尽期间由中枢直接实现并自测。
