# M1 交接

## 当前状态

- 阶段：M1 完成。
- 分支：`main`。
- 下一阶段：M2 单会话内核 MVP。
- 远端：仍未配置。
- 最近实现提交：`6338c94`，`feat: add M1 capability probes and device matrix`。

## 已完成并验证

- 无障碍读树和点击在小米 12 上通过。
- 通知监听和 RemoteInput 元数据通过。
- WebView 固定测试文本可读。
- VirtualDisplay 可创建私有虚拟屏并释放，但不作为生产依赖。
- 切后台和 10 秒息屏进程存活，强杀后进程终止。
- Release 构建排除探针组件。

## 未验证或阻塞

- Shizuku 未安装，Binder 不可用。后续不依赖 Shizuku。
- Android 15 和 HyperOS 专项未验证。
- Android 13 上 FLAG_SECURE 自动识别未验证。截图被阻断但无障碍仍可读。
- 真实第三方 RemoteInput 回复发送未验证。
- WebView 结果只代表当前固定页面和当前系统 WebView 版本。
- VirtualDisplay 输入和 Activity 启动未验证，生产路线冻结。

## 设备状态

- 已恢复原有无障碍和通知监听设置。
- 已清除测试通知。
- 开发者选项 USB安装 仍开启。
- Debug APK 已安装，当前进程可能被强杀脚本终止；重新安装或启动即可。

## 下一步

1. 创建 `docs/phases/M2-single-session-mvp/` 的需求、设计、实现、验收和交接文档。
2. 设计 Room 数据模型和迁移策略，先实现单会话时间线和确定性动作分发。
3. 实现斜杠指令、`/doctor`、任务与检查点、单个运行时和 `ModelGateway` 假网关闭环。
4. 使用 `scripts/verify.ps1` 和真机验证。不要依赖 Shizuku 或 VirtualDisplay。

## 复现命令

```powershell
$env:GRADLE_OPTS='-Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=7890 -Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=7890'
.\scripts\verify.ps1
.\scripts\probe-keepalive.ps1
```
