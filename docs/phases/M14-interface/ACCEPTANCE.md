# M14 验收 · 2026-12-22

- testDebugUnitTest 49 项全部通过。lintDebug、assembleDebug、assembleRelease 通过，Release 未签名。
- 小米 10 Android 12 覆盖安装 Debug 成功，冷启动 2791 ms。保留会话与无障碍连接。UIAutomator 在 1080×1920、480 dpi 下核对会话、五项快捷操作、设置和主题选项。
- Android 15 模拟器验证空会话、示例填入、深浅主题与体检卡。修复前快速结束任务曾触发 ForegroundServiceDidNotStartInTimeException。修复后连续三次短任务保持同一 PID，未观察到新崩溃。
- 模拟器预览见 [欢迎页](evidence/welcome.png)、[设置](evidence/settings.png)、[体检卡](evidence/doctor.png)。未采集真机私有对话截图。
- 未实测系统语音识别。M13 第三方服务和跨应用验证仍待完成。

## 小米 10 键盘回归

旧版窗口 adjustPan，键盘高 765 px，标题不可见，输入区底部 y=426。覆盖安装后确认 adjustResize。键盘收起、弹出、再次收起时，标题顶部始终 y=141，输入区顶部依次为 1728、963、1728。弹出时输入区底部 y=1107，键盘顶部 y=1155。单测、lint、Debug 和 Release 构建通过。设置页仅同步配置，未单独测键盘。
