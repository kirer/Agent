# M0 工程与协作基线需求

## 目标

建立一个可被其他 agent 和电脑复现的 Android 工程基础，让后续阶段可以在同一套规则、文档和验证命令上继续开发。

## 范围

包含：

- 项目身份 `Agent` 和包名 `com.github.kirer.agent`。
- Git 基线、agent 入口、文档地图、状态、路线图、需求追踪、ADR 和决策日志。
- 阶段文档格式和 M0 五类文档。
- Gradle wrapper、版本目录、JDK 17 工具链和 compileSdk 36 配置。
- 单一 `:app` 模块的 Kotlin、Compose、Room 工程。
- 单会话占位界面，不增加导航或二级页面。
- 单元测试、lint、Debug APK、真机安装启动和证据。
- Windows 和 POSIX 验证脚本，CI 工作流草稿。

不包含：

- 真实模型调用、会话持久化业务、通知回复、无障碍执行、审批流程和 Skill 引擎。
- 正式视觉设计和应用图标定稿。
- Android 15 或 HyperOS 专项通过结论。

## 功能需求

| ID | 需求 |
| --- | --- |
| M0-F-01 | 应用名称为 `Agent`，包名为 `com.github.kirer.agent`，唯一启动 Activity 为 `MainActivity` |
| M0-F-02 | 根目录存在 `AGENTS.md`，新 agent 能按它找到状态、路线图、阶段文档和验证命令 |
| M0-F-03 | 存在当前状态、阶段路线图、需求追踪表、ADR 和只追加的决策日志 |
| M0-F-04 | 每个阶段有固定的五类文档结构，M0 文档完整 |
| M0-F-05 | 构建使用 Gradle wrapper 和版本目录，版本固定 |
| M0-F-06 | 工程使用 Kotlin、Compose、Room，能解析并编译依赖 |
| M0-F-07 | 启动后只显示一个会话占位界面，不提供业务二级页面 |
| M0-F-08 | 单元测试验证应用身份和主会话常量 |
| M0-F-09 | 提供 Windows 和 POSIX 验证脚本，执行测试、lint 和 Debug 构建 |
| M0-F-10 | 提供 GitHub Actions 工作流草稿，未在远端运行前标记为未验证 |
| M0-F-11 | 在连接的小米 12 上安装并启动 Debug APK，保留截图和启动结果 |
| M0-F-12 | 交接文档记录当前提交、已验证项、未验证项、下一步和阻塞 |

## 非功能需求

| ID | 需求 |
| --- | --- |
| M0-N-01 | 新电脑只依赖 JDK 17、Android SDK platform 36、Git 和仓库即可复现构建 |
| M0-N-02 | 不提交 `local.properties`、密钥、签名文件、IDE 私有状态和机器绝对路径 |
| M0-N-03 | 不引入多模块、动态功能模块或需要外部服务的构建依赖 |
| M0-N-04 | 构建、测试和 lint 可由一条脚本执行 |
| M0-N-05 | 文档与代码一致，状态不写未经验证的通过结论 |
| M0-N-06 | 当前只有一个模型，不引入其他模型或虚构跨模型验证 |

## 验收条件

- `.\scripts\verify.ps1` 退出码为 0，单元测试、lint 和 `assembleDebug` 全部成功。
- Debug APK 存在且可在小米 12 上安装。
- 启动命令返回成功，前台 Activity 为 `com.github.kirer.agent/.MainActivity`。
- 截图显示应用名称和单会话占位内容，无崩溃。
- Git 提交包含代码、文档、验收证据和决策日志，工作区干净。
- Android 15 和 HyperOS 专项项明确标记未验证。

## 假设

- 当前机器有 JDK 17、Android SDK API 36 和缓存依赖。
- 设备通过 USB 调试连接。
- 远端 Git 仓库地址稍后由用户提供。

## 风险

- 新版本 Compose 与缓存的 Kotlin 或 AGP 不兼容时，优先使用验证过的稳定版本并更新 ADR。
- 真机厂商系统可能限制安装或启动，验收记录具体错误，不把构建通过当作设备通过。
- GitHub Actions 草稿未在远端运行，不能宣称 CI 已通过。
