# ADR-0013 生产化设置页、真实模型与并行执行

- 状态：已接受
- 日期：2026-12-22
- 背景：用户确认新增设置页，并要求真实模型/视觉、模拟短信 RemoteInput、兼容性扩展和并行执行。

## 决定

- 设置页作为配置入口独立 Activity；业务操作仍全部在主会话。用户本次明确要求的设置页覆盖原“无业务二级页”的限制。
- 模型提供商默认 `http://127.0.0.1:3425/v1` / `auto/hy4flash-free`，视觉开关默认开启；API 密钥通过本机未跟踪 `local.properties` 注入 BuildConfig，并只以 Keystore AES-GCM 密文存于 SharedPreferences。
- `OpenAiCompatibleModelGateway` 支持 OpenAI chat completions 文本与 `image_url` data URL；服务不可达时任务失败，不回退假网关。
- 手机上的 127.0.0.1 是手机自身；本机测试用 `adb reverse tcp:3425 tcp:3425`，设置可改地址。
- `minSdk 24`，启用 core library desugaring；API 26 通知渠道和 API 27/31/33 API 用版本判断。
- `RuntimeManager` 改为每 job Mutex + 独立协程，移除全局 Mutex；模型步骤不占 GUI_FOREGROUND 锁。
- 模拟短信只发本地通知、写本地文件，不申请短信权限、不真实发送。
