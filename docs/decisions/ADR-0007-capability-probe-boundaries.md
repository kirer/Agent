# ADR-0007 能力探针边界与阶段结论

- 状态：已接受
- 日期：2026-12-22
- 阶段：M1

## 背景

M1 在小米 12、Android 13、MIUI 14 上运行了真实探针。部分能力可用，部分能力缺失，部分能力在 Android 15 才能确认。探针代码不能成为生产依赖。

## 决定

- 探针面板只在 `BuildConfig.DEBUG` 显示。探针 Activity、无障碍服务和通知监听服务只注册在 debug manifest。Release APK 不包含这些组件，已通过 `assembleRelease` 和 manifest 检查验证。
- Shizuku 应用未安装，Binder 不可用。M2 到 M6 不依赖 Shizuku。后续如安装并授权，可作为可选增强能力，不作为主路径前置条件。
- `DisplayManager.createVirtualDisplay` 在 Android 13、MIUI 14 上可以创建并释放私有虚拟屏。该结果只证明 API 调用成功，不证明虚拟屏上的输入、启动 Activity 或自动化可用。VirtualDisplay 生产路线保持冻结，不进入 M2 到 M6 的默认路径。
- Android 13 上 `FLAG_SECURE` 窗口可以阻止系统截图，但无障碍节点树仍可读取。当前 SDK 缺少 `ERROR_TAKE_SCREENSHOT_SECURE_WINDOW` 常量。M4 不能把无障碍读树成功当作窗口不安全的证据，也不能依赖当前设备自动识别 `FLAG_SECURE`。敏感页面采用保守接管策略，Android 15 再验证自动检测。
- MIUI 会撤销直接通过 `settings put` 添加的无障碍服务。启用无障碍需要在系统设置中由用户确认风险提示。M2 的 `/doctor` 只提供跳转和返回复检，不静默改写无障碍设置。
- 通知监听通过 `cmd notification allow_listener` 启用后，应用重装可能需要重新切换监听以触发重绑定。M2 的体检必须检查“已授权但未连接”状态。
- 带 RemoteInput 的 `Notification.Action` 必须使用可变 `PendingIntent`。使用不可变标志会导致系统拒绝发布通知并抛出 `IllegalArgumentException`。探针已改为 `FLAG_MUTABLE` 并捕获发布异常。

## 后果

- M2 的 `/doctor` 需要覆盖无障碍“已授权但未连接”、通知监听“已授权但未连接”、Shizuku 未安装和 VirtualDisplay 仅实验状态。
- M3 的 RemoteInput 实现必须处理可变异 PendingIntent 要求和发送失败。
- M4 的 `FLAG_SECURE` 检测在 Android 13 上保持未验证，必须提供人工接管降级。
- 真实第三方通知回复发送仍未验证，M3 需要单独验证。
