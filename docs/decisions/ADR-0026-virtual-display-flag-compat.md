# ADR-0026 虚拟屏严格 flags 与旧 Android 的兼容

- 状态：已决定（accepted）——用户答「都需要兼容，不同系统版本不同兼容」（2026-12-27）
- 日期：2026-12-27
- 关联：[ACCEPTANCE-dsh-go-borrow.md](../phases/M25-app-search/ACCEPTANCE-dsh-go-borrow.md)

## 背景

按 dsh-Go 的 `BackgroundDisplayPurpose`，T01 把虚拟屏 flags 改为按用途分档并要求逐个严格解析：缺任何一个必需 flag 就 `displayUnsupported`，不静默降级（[VirtualDisplaySession.kt](../../app/src/main/java/com/github/kirer/agent/execution/VirtualDisplaySession.kt)）。

小米 10（Android 12 / API 31）真机验证（T05/T06）发现：该机 Android 12 的 framework 里**不存在** `OWN_FOCUS`（`VIRTUAL_DISPLAY_FLAG_OWN_FOCUS`）与 `STEAL_TOP_FOCUS_DISABLED` 两个标志（`dumpsys` 与 framework.jar 核对）。因此三档（TASK/MAINTENANCE/PROBE）都会抛 `displayUnsupported`，**虚拟屏在小米 10 上无法创建**。

另：该机把 `ADD_TRUSTED_DISPLAY` 定义为 signature 权限，普通应用即使 flag 解析成功也可能被拒。

T06 已补 API 31 的三个隐藏常量（`SUPPORTS_TOUCH=64`、`TRUSTED=1024`、`DESTROY_CONTENT_ON_REMOVAL=256`），但两个焦点标志仍然缺失。

## 选项（待用户选）

| 代号 | 做法 | 代价 |
|---|---|---|
| **A** | 小米 10 缺这两个 flag 时，退回**不带焦点隔离**的旧创建方式（如 `PUBLIC|OWN_CONTENT_ONLY|DESTROY_CONTENT_ON_REMOVAL`） | 能建虚拟屏、能用；但失去防抢焦点保护，可能与之前「窗口迁回主屏」的旧问题相关 |
| **B** | 仅支持这两个 flag 的系统用严格逻辑（新设备），旧机型走旧路径 | 新老设备行为分叉；多一条分支；但新设备买到保护、旧设备不瘫 |
| **C** | 保持严格：小米 10 上虚拟屏不可用，虚拟屏相关功能停用 | 不改代码；小米 10 上依赖虚拟屏的搜索/查询不能走 |

## 决定

用户 2026-12-27 答复：「都需要兼容，不同系统版本不同兼容」。采用**按版本+权限分路**（B 的变体）：

- `sdk >= 35` 且有 `ADD_TRUSTED_DISPLAY` 权限 → 原严格 flags（含焦点隔离）。
- 其余（小米 10 Android 12 等）→ 兼容组合 `PUBLIC | OWN_CONTENT_ONLY`（+ `DESTROY_CONTENT_ON_REMOVAL`、`PRESENTATION`），无焦点隔离。

落地于 T07（`DisplayPurpose.platformFlags`）。真机：小米 10 API31 三档创建成功（displayId 16/17/18）；HyperOS 4 Android17 API37 严格路径 9/10/11、兼容路径 12/13/14。
