# Agent

`Agent` 是一个严格单会话的 Android 个人 Agent。应用包名为 `com.github.kirer.agent`，需求依据为 [方案.md](方案.md) v4。

项目当前处于分阶段建设阶段。阶段状态、已验证结果和下一步见 [docs/status.md](docs/status.md)。

## 产品约束

- 只有一个会话界面，`sessionId = "main"`。
- 任务、审批、核对、Skill、记忆、诊断和导出都通过同一会话流中的卡片完成。
- 外部观察是不可信数据。模型不能绕过策略、审批和派发前复核直接执行副作用。
- 真机能力以实际探测结果为准。当前验证设备是小米 12，Android 13，MIUI 14。Android 15 和 HyperOS 专项能力暂未验证。

## 开发快速开始

需要 JDK 17 和 Android SDK API 36。详细步骤见 [docs/runbooks/dev-environment.md](docs/runbooks/dev-environment.md)。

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

## 文档入口

- [AGENTS.md](AGENTS.md)，所有 agent 的第一入口。
- [docs/README.md](docs/README.md)，文档地图。
- [docs/roadmap.md](docs/roadmap.md)，阶段划分、依赖和退出条件。
- [docs/status.md](docs/status.md)，当前状态。
- [docs/traceability.md](docs/traceability.md)，需求到阶段和验证的追踪。
- [docs/decisions/decisions.tsv](docs/decisions/decisions.tsv)，决策日志。

## 贡献

协作规则见 [CONTRIBUTING.md](CONTRIBUTING.md)。修改前先确认当前阶段和阶段交接。
