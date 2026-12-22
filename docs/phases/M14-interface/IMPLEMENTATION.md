# M14 实现

- Glass.kt 绘制渐变背景、高光面板和图标，AgentTheme 统一深浅色前景。
- SingleSessionScreen 保留 main 时间线。空会话提供示例，已有会话显示历史。任务支持展开子步骤、审批、返回最新消息。输入栏加号提供任务、审批、记忆、技能、体检。语音识别结果进入草稿。
- SettingsActivity 按组折叠配置，提供主题选择和用量展示。体检卡在返回会话后刷新。
- 前台服务在 onStartCommand 先进入前台，再处理任务已结束的情况。同步启动状态，按 startId 停止，避免快速失败引发服务启动超时。点击通知返回会话。

会话和设置 Activity 显式配置 adjustResize，避免 MIUI 默认 adjustPan 与 imePadding 重复移动内容。
