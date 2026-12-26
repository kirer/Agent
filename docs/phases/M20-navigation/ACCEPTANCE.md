# M20 验收 · 2026-12-26
- 66 项单测通过。lintDebug 0 错误、26 警告、1 提示。Debug 与 Release 均构建通过。
- 小米 10 Android 12 覆盖安装 Debug，冷启动 2601 ms。确认快捷菜单消失，从会话打开历史详情并返回，设置进入系统权限并返回。
- 首次较长的英文网页任务未生成安全计划，未调用工具。简短请求读取 example.com 时，真机检测到独立显示屏、TaskActivity 的 SurfaceView、放大和接管按钮。完成后显示 1/1、主 Agent 结论、Example Domain 和来源，已返回会话。未在手机上验证第三方页面手势接管。
- Android 15 独立演示包使用合成数据，检查[会话](evidence/result.webp)、[任务详情](evidence/task.webp)、[设置](evidence/settings.webp)、[主题](evidence/theme.webp)、模型、[系统权限](evidence/permission.webp)、[Skills](evidence/skills.webp)、[MCP](evidence/mcp.webp)、[记忆](evidence/memory.webp)及虚拟屏设置。详情勾选后[会话清单](evidence/checked.webp)从 0/5 更新到 1/5。
- 演示包用应用内 Presentation 验证接管、退出保持暂停、交还恢复。安全预览截图为黑色，仅在合成测试副本关闭截屏保护复核[小窗](evidence/small.webp)→[放大](evidence/expand.webp)→返回画面。交付包保留保护，无演示注入。未实测外部 MCP 写入。
