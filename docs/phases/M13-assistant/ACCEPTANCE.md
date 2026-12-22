# 2026-12-22 验收
Gradle 使用临时 init 脚本解析依赖。testDebugUnitTest 49 项通过，lintDebug 0 错误、25 警告，assembleDebug、assembleDebugAndroidTest、assembleRelease 通过。Release 未签名。

小米 10 Android 12 真机，主应用和独立测试组件通过 MIUI 安装确认。ADB 保留原无障碍服务并追加 Agent。使用 scripts/assistant-fixture.py、本地回环端口转发与隔离测试配置，所有数据为合成数据。
1. 主会话 Create note lab，经用户点击审批，MCP_WRITE 为 CONFIRMED，回执 test-1。List notes 通过 MCP 返回结构化结果。自动记忆来源 auto，存储前缀 enc，测试后已遗忘。
2. 重复读取形成流程。测试人员通过 ADB 模拟点击只读流程的批准按钮。重启本机服务加 --revised 改变可选参数，原技能 v1 进入 NEEDS_HEAL，v2 USER_APPROVAL。经模拟 UI 批准后 v2 ACTIVE，重新调用父子任务均 SUCCEEDED，测试后停用。
3. 应用内 Debug Presentation，displayId 2，1080×2400。无障碍 FIND、TAP、WAIT、READ 得到包含检索词的结果，父子任务 SUCCEEDED，结束后显示设备计数 0。使用应用内合成页面，不证明第三方应用兼容。
4. 移除测试服务器、端口转发及测试组件。Keystore 保存用户指定 Magpie 配置。真实模型直接问答，17 加 25 返回 42，账本记录真实模型用量。重新绑定后 Agent 与原服务同时存在，Crashed services 为空。

Android 15 临时模拟器验证虚拟屏测试页及丢回执故障。测试服务写入后断开连接，重复点击和强停重启后记录仍为 DISPATCHED_UNKNOWN 与 NEEDS_RECONCILIATION，服务端相对此前真机写入只增加一条。测试环境已关闭。

未验收跨应用虚拟屏及第三方生产 MCP。真机没有安装 Shizuku。写入测试使用确定性规划响应，真实 Magpie 问答单独验证。未测试破坏性操作。
