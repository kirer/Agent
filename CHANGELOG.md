# Changelog

## M1 真机能力探针

- 增加 debug-only 能力探针面板、无障碍探针服务、通知监听探针服务和测试通知。
- 在小米 12、Android 13、MIUI 14 上验证无障碍读树、无障碍点击、通知监听和 RemoteInput 元数据。
- 记录 Shizuku 未安装、VirtualDisplay 仅 API 可创建、FLAG_SECURE 阻断截图但不阻断无障碍树、WebView 测试文本可读。
- 增加切后台、息屏和强杀观察脚本，验证 10 秒息屏期间进程存活。
- 修复 RemoteInput 测试通知的可变 PendingIntent 崩溃。
- 恢复设备原有无障碍和通知监听设置。

## M0 工程与协作基线

- 建立 `Agent` 的 Git 仓库、agent 入口、阶段文档、ADR、需求追踪表和决策日志。
- 建立 Kotlin、Compose、Room 的 Android 工程和固定版本目录。
- 加入构建、单元测试、lint、Debug APK 和设备启动验收。
- 记录当前设备能力和未验证的 Android 15、HyperOS 专项项。
