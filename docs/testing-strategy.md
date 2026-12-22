# 测试策略

验证分层，避免把编译通过当成行为通过。每阶段根据风险选择测试，不为了覆盖率制造无意义测试。

## 测试层级

| 层级 | 用途 | 工具 |
| --- | --- | --- |
| 单元测试 | 纯逻辑、状态机、哈希、脱敏、解析和策略 | JUnit 4 |
| 数据测试 | Room 事务、迁移、Flow 和查询 | Android 测试或 Robolectric，按阶段决定 |
| UI 测试 | 单会话渲染、卡片操作、斜杠指令 | Compose UI 测试 |
| 设备验收 | 无障碍、通知、RemoteInput、Shizuku、保活和权限 | 小米 12 真机，`adb` |
| 安全负例 | 注入、越权、审批篡改、过期、重放和敏感数据泄露 | 单元测试加设备测试 |

## 模型和外部依赖

- 默认测试使用确定性假网关。假网关返回固定结构和可控错误。
- 需要真实网络的测试单独标记，不进入默认 `testDebugUnitTest`。
- 当前只有单模型，不写需要其他模型才能运行的测试，也不生成跨模型多样性结论。
- 设备能力不可用时，测试输出 `BLOCKED` 或 `UNVERIFIED`，不得伪造通过。

## 证据

每个阶段在 `ACCEPTANCE.md` 记录命令、退出码、关键输出、APK 路径、设备型号和系统版本。截图、日志和导出文件放在阶段目录的 `evidence/` 下。证据不得包含验证码、通知正文、令牌或密钥。

## 默认检查

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
```

## 当前设备

小米 12，型号 `2201123C`，Android 13，MIUI 14。Android 15 和 HyperOS 专项项在没有目标设备时保持未验证。
