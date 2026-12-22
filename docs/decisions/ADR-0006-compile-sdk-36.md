# ADR-0006 编译 SDK 使用 36

- 状态：已接受
- 日期：2026-12-22
- 阶段：M0
- 取代：[ADR-0002](ADR-0002-sdk-baseline.md) 的 `compileSdk` 部分

## 背景

首次执行 `checkDebugAarMetadata` 时，`androidx.activity:activity-compose:1.11.0` 和 `androidx.core:core-ktx:1.17.0` 要求依赖方使用 compileSdk 36 或更高。当前机器已安装 Android SDK platform 36 和 build-tools 36.0.0。

## 决定

- `compileSdk = 36`
- `targetSdk = 35`
- `minSdk = 33`

## 理由

提高编译 SDK 不会改变目标行为。targetSdk 保持 35，继续对齐 Android 15 目标。使用稳定 AndroidX 版本，避免为了 compileSdk 35 降级到旧库。

## 后果

- 构建环境需要 Android SDK platform 36 和 build-tools 36.0.0。
- 环境检查脚本和 CI 草稿同步更新。
- Android 15 和 HyperOS 专项运行验证仍需真实设备证据。
