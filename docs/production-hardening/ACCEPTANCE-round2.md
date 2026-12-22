# 生产化完善验收（第二轮）

日期：2026-12-22

## 本轮完成

- `MemoryCrypto`：`/memory add secretnote` 后数据库 `memories.content` 为 `enc:...` 密文，`sensitive=1`；`/memory` 列表显示解密后的 `secretnote`。
- `/approvals` 改为读取 `pending_approvals` 的真实列表卡（当前显示“暂无待审批。”）。
- 指代控制词：新增 `继续`/`continue` 的单任务继续路径，多可继续任务显示提示卡；`停止`/`stop` 加入取消别名。
- 新增 `SecurityRedTeamTest` 2 项：注入文本不能改变白名单动作，PII 脱敏仍生效。
- `verify.ps1` 通过；单元测试 33 项。

## 仍未完成

- EchoWindowTracker 的 USER_INTERVENTION 还没有真正接到任务 `PAUSED_BY_USER` 与锁释放；仍只有纯逻辑和单测。
- `/doctor` 卡本身没有一键跳设置按钮（设置页的权限区有跳转与 onResume 刷新）。
- `/profiles` 仍为占位。
- 前台服务合规与 WorkManager 延迟任务未实现。
- Android 7-12 旧版本运行时未实测。
