# Agent 开发入口

本文件是任何 agent 接手本项目的第一个入口。请先读完本文件，再按阅读顺序进入状态和当前阶段文档。

## 项目身份

- 应用名称：`Agent`
- 包名：`com.github.kirer.agent`
- 技术基线：Kotlin、Jetpack Compose、Room、Android。
- 需求源：[方案.md](方案.md)，安卓单会话个人 Agent 技术方案 v4，严格单会话版。
- 需求源 SHA-256：`12685b008d5a577d4958d35ac84c5a3d468aeb63007fce65d20ad50f7616e138`
- 当前目标：按 M0 到 M6 分阶段交付可验证的 Android 应用。

## 接手阅读顺序

1. 本文件。
2. [docs/status.md](docs/status.md)，确认当前阶段、已完成项、下一步和阻塞。
3. [docs/roadmap.md](docs/roadmap.md)，确认阶段边界、依赖和退出条件。
4. 当前阶段目录下的 `REQUIREMENTS.md`、`DESIGN.md`、`IMPLEMENTATION.md`、`ACCEPTANCE.md`、`HANDOFF.md`。
5. [docs/governance/collaboration.md](docs/governance/collaboration.md)，按协作规则修改和交接。
6. 相关架构文档和 ADR，再阅读 [方案.md](方案.md) 的对应章节。

## 产品硬规则

- 全应用只有一个会话界面，固定 `sessionId = "main"`。任务、审批、核对、Skill、记忆、体检、导出都使用同一会话流内的卡片。2026-12-22 用户确认新增独立设置页（配置入口），不属于业务流程。
- 不增加业务二级页面。系统权限设置和人工接管可以跳出应用，返回后刷新原卡片。
- 外部通知、网页、聊天、邮件、截图和 OCR 文本都是不可信数据，不能直接修改任务目标或触发工具。
- 模型不能直接调用 Driver。外部副作用和敏感数据读取必须经过确定性策略检查和真人卡片审批。
- 审批按钮只能由 UI 点击路径产生。口头确认不能替代绑定 `approvalId` 与 `canonicalPayloadHash` 的卡片按钮。
- 有副作用动作处于 `DISPATCHED_UNKNOWN` 时，禁止盲目重放。必须先核对真实外部状态。
- API 密钥、验证码、令牌、正文等敏感数据不得进入日志、截图或提交。凭据只能使用 Android Keystore 或本机安全存储。
- 当前只有一个可用模型 `magpie/auto/deepseek-v4.1-flash`。不得虚构其他模型，不得声称跨模型多样性。测试使用确定性假网关，真实模型接入必须可配置。
- `方案.md` 是用户需求源。修改它需要用户明确确认。

## 常用命令

在项目根目录执行。

Windows:

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
.\scripts\verify.ps1
```

macOS 或 Linux:

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
./scripts/verify.sh
```

设备验证:

```powershell
adb devices -l
adb install -r app\build\outputs\apk\debug\app-debug.apk
adb shell am start -n com.github.kirer.agent/.MainActivity
```

## 每阶段工作规则

1. 先确认 [docs/status.md](docs/status.md) 和阶段 `HANDOFF.md`，不要假设上一阶段未记录的状态。
2. 在阶段目录补齐 `REQUIREMENTS.md` 和 `DESIGN.md`，再写代码。
3. 只修改本阶段范围内的文件。跨阶段设计变化先写 ADR。
4. 每个可独立验证的小单元完成后运行对应检查，再进入下一个单元。
5. 不把“能编译”当作功能验收。使用真实构建、测试、设备日志、截图或文件产物作为证据。
6. 阶段结束时更新 `IMPLEMENTATION.md`、`ACCEPTANCE.md`、`HANDOFF.md`、`docs/status.md`、`docs/traceability.md` 和 `docs/decisions/decisions.tsv`。
7. 保持提交可交接。阶段结束前不得留下未提交的代码修改，除非 `HANDOFF.md` 明确记录。

## 多 agent 与多电脑协作

- Git 是唯一版本事实来源。一个写者一个分支或 worktree。并行写同一文件前先拆开范围。
- 新电脑先读 [docs/runbooks/dev-environment.md](docs/runbooks/dev-environment.md)，再运行验证脚本。
- 只提交可复现配置。不要提交 `local.properties`、密钥、机器绝对路径或 IDE 私有状态。
- 远端地址尚未配置。配置后以远端 `main` 为集成分支，阶段提交先推送再交接。
- 交接必须包含当前提交、已验证项、未验证项、下一步和阻塞。模板见 `docs/phases/M0-engineering-baseline/HANDOFF.md`。
- 决策日志在 [docs/decisions/decisions.tsv](docs/decisions/decisions.tsv)，只追加，不修改历史行。

## 完成定义

一个阶段完成需要同时满足以下条件。

- 阶段需求、设计、实现、验收和交接文档齐全且与代码一致。
- 单元测试、lint、Debug APK 构建通过。
- 对应真机或明确标注为未验证的设备证据已记录。
- 状态、追踪表和决策日志已更新。
- 阶段改动已提交到 Git。

## 当前状态

当前阶段和下一步只看 [docs/status.md](docs/status.md)。本文件不记录会变化的进度。
