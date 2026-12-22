# 生产化完善验收（第一轮）

日期：2026-12-22；设备：Xiaomi 2201123C Android 13（SDK 33）

## 自动检查

- `testDebugUnitTest lintDebug assembleDebug`：成功；单元测试 31 项通过。
- `minSdk 24` 下 `lintDebug` 通过（修复了 12 个 NewApi error）。
- `verify.ps1` 退出码 0。

## 已完成并验证

| 项目 | 结果 | 证据 |
| --- | --- | --- |
| 设置页入口 | 主会话右上角“设置”打开 SettingsActivity；返回键回主会话 | `settings-top.png` |
| 权限状态 | 通知权限、通知监听、无障碍显示状态并能跳系统设置 | 设置页真机 |
| 模型提供商 | 默认地址/模型显示；保存后 `provider_api_key` 为 Keystore 密文不是明文 | `settings-provider-test.png`、shared_prefs 检查 |
| 文本模型测试 | `文本测试: OK (group/auto-hy4flash-free)` | 设备 UI |
| 视觉模型测试 | 32×32 红图 → `视觉测试: Red (group/auto-hy4flash-free)` | 设备 UI |
| 主题 | 深色切换写入 `theme_mode=DARK`；可恢复 SYSTEM | `settings-dark.png` |
| MCP 配置 | 添加条目写入 `mcp_servers` JSON | shared_prefs |
| Skills 管理 | 列表/创建演示/批准/拒绝按钮接入 SkillStore | 设置页代码与设备 |
| 模拟短信 RemoteInput | 通知存在，RemoteInput 回复写入 `files/m6-sms-reply-received.txt` = `sms-remote-test`；无短信权限、无真实发送 | `sms-remoteinput.txt` |
| 兼容性 | minSdk 33→24，desugar，API 守卫；lint 通过 | `compatibility.txt` |
| 并行执行 | `/parallel task_alpha--task_beta`：两模型调用 start 差 32ms、重叠 1966ms，均 CHECKPOINTED | `parallel-evidence.txt` |
| 红果短剧 | top activity `com.phoenix.read/...MainFragmentActivity`，节点 192/文本 28；视觉能描述短剧首页（模型把 App 名误说成番茄短剧） | `realapps.txt`、`redfruit-vision.txt` |
| 淘宝 | top activity `com.taobao.taobao/...SearchActivity`，节点 196/文本 8；视觉回答“淘宝 App 的商品搜索页面” | `realapps.txt`、`taobao-vision.txt` |

## 本轮尚未完成

- 设置页 MCP 只是配置存储，还未接真实 MCP 协议客户端。
- 旧版 Android 只做 lint/编译验证，无 Android 7-12 真机。
- Echo 到 `PAUSED_BY_USER`、Keystore 记忆加密、`/doctor` 一键跳转返回刷新、前台服务/WorkManager、`/approvals`、`/profiles`、注入红队等仍待下一轮。
- 未配置 Git remote，未配置发布签名（按用户要求）。

第二轮进展见 [ACCEPTANCE-round2.md](ACCEPTANCE-round2.md)：Keystore 记忆加密、/approvals 列表和红队单测已完成；Echo 接线等仍待继续。
