# 生产化完善记录

日期：2026-12-22

用户确认的生产化范围：设置页、真实模型提供商与视觉、模拟短信 RemoteInput、兼容性扩展、并行执行、红果短剧/淘宝真机测试，以及剩余安全与平台项。

本轮完成：

1. `SettingsActivity`：权限状态与跳转、模型提供商、深浅主题、MCP 配置、Skills 管理、模拟短信 RemoteInput 测试区。
2. `AppSettings`：SharedPreferences 存储主题/模型/MCP；API 密钥由 Android Keystore AES-GCM 加密，不提交密钥；默认地址 `http://127.0.0.1:3425/v1`、模型 `auto/hy4flash-free`、视觉开关。
3. `OpenAiCompatibleModelGateway`：真实 `/v1/chat/completions`，支持 `image_url` data URL，响应 usage 记账。
4. 模拟短信 RemoteInput：本地通知 `模拟短信 · 验证码 123456`，本地 `TestReplyReceiver` 写入 `m6-sms-reply-received.txt`；不申请短信权限、不调用发送。
5. 兼容性：`minSdk 24`、desugar、API 守卫和 lint 通过。
6. 并行执行：`RuntimeManager` 去掉全局 Mutex，改为每 job 锁 + 独立协程，`/parallel` 调试命令提交两个任务。
7. 真实 App 读树和视觉冒烟：`com.phoenix.read` 和 `com.taobao.taobao`。

详细证据看 [ACCEPTANCE.md](ACCEPTANCE.md)。
