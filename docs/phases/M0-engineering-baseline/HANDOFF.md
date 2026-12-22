# M0 交接

## 当前状态

- 阶段：M0 完成。
- 分支：`main`。
- 下一阶段：M1 真机能力探针与设备能力矩阵。
- 远端：未配置。
- 最近实现提交：`f9f75b7`，`chore: establish M0 Agent engineering baseline`。

## 已完成并验证

- 本地 Git 仓库和完整协作文档。
- `scripts/verify.ps1` 在 Windows 上通过，`testDebugUnitTest`、`lintDebug`、`assembleDebug` 成功。
- 小米 12 真机安装和冷启动成功，证据见 [ACCEPTANCE.md](ACCEPTANCE.md) 和 [evidence](evidence/)。
- 应用名称 `Agent`，包名 `com.github.kirer.agent`，单会话占位界面。

## 未验证和阻塞

- 没有 Android 15 或 HyperOS 真机。M1 的专项项必须标记未验证。
- GitHub Actions 未在远端运行。
- POSIX 脚本未在 macOS 或 Linux 实机运行。
- Room 业务表、迁移、ModelGateway 和所有业务卡片在后续阶段实现。
- 远端仓库地址未提供，无法推送或拉取。当前交接依赖本地 Git 提交。

## 设备注意事项

- 小米 12 已开启开发者选项中的 **USB安装**，后续 `adb install` 仍可能在手机上弹出 **USB安装提示**，需在倒计时内点击 **继续安装**。
- 当前设备是 Android 13、MIUI 14，不能作为 Android 15、HyperOS 专项通过证据。
- 设备上已安装 `com.github.kirer.agent` 的 Debug APK，前台为 `MainActivity`。

## 下一步

1. 阅读 [status.md](../../status.md)、[roadmap.md](../../roadmap.md) 和本文件。
2. 创建 `docs/phases/M1-capability-probes/` 下的需求、设计、实现、验收和交接文档。
3. 实现能力探针，记录无障碍、通知监听、RemoteInput、Shizuku、保活和 VirtualDisplay 的结果。缺少能力或权限时写 BLOCKED，不伪造。
4. 在当前小米 12 上运行可执行探针，并更新能力矩阵。

## 复现命令

```powershell
.\scripts\check-env.ps1
.\scripts\verify.ps1
adb install -r app\build\outputs\apk\debug\app-debug.apk
adb shell am start -W -n com.github.kirer.agent/.MainActivity
```
