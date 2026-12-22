# ADR-0002 Android SDK 基线

- 状态：已接受
- 日期：2026-12-22
- 阶段：M0

## 背景

方案目标是 Android 15 和 HyperOS。当前可用验证设备是小米 12，Android 13，MIUI 14。当前没有 Android 15 真机。

## 决定

- `compileSdk = 35`，该部分由 [ADR-0006](ADR-0006-compile-sdk-36.md) 取代
- `targetSdk = 35`
- `minSdk = 33`

## 理由

目标 SDK 35 对齐 Android 15。最低 SDK 33 让现有小米 12 可以安装和验证，同时避免为 Android 12 及更低版本承担额外兼容成本。

## 后果

- 可以在 Android 13 设备上验证单会话、通知监听、无障碍基础能力和恢复行为。
- Android 15 的前台服务时长限制、HyperOS 专项策略和受限设置仍需在对应设备验证。
- 能力矩阵必须区分已实测和未验证，不把 Android 13 的结果写成 Android 15 结论。
- `compileSdk` 升级到 36 后，构建需要 Android SDK platform 36。`targetSdk` 仍为 35。
