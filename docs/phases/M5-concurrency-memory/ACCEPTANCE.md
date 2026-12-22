# M5 验收记录

验证日期：2026-12-22
设备：Xiaomi 2201123C，Android 13，SDK 33，MIUI 14，构建号 `V14.0.22.12.5.DEV`

## 自动检查

- `verify.ps1` 退出码 0，`BUILD SUCCESSFUL`。
- 单元测试 26 项通过，失败 0，错误 0。
- 新增 `ResourceLockManagerTest`（3 项）、`ContextAssemblerTest`（2 项）。
- Debug 和 Release 构建通过；Room schema 版本 3 已生成。

## 真机验证

1. 在 M3 数据库上安装 M5 APK：`PRAGMA user_version=3`；新表 `memories`、`job_traces` 存在；旧任务保留。
2. 新建 `task one` -> `CHECKPOINTED`。`job_traces` 有 `MODEL_RESPONSE` 摘要。
3. 此时活动任务是 `cancel test`（WAITING_USER）和 `task one`（CHECKPOINTED）。输入 `cancel` 不取消任何任务，只出现 `SELECTION_CARD`：
   - `请选择要取消的任务`
   - `有 2 个活动任务，未执行任何操作。`
   - `取消：cancel test`
   - `取消：task one`
4. 点击 `取消：task one`：`已取消任务：task one`，数据库 `task one` 变为 `CANCELLED`，`cancel test` 保持 `WAITING_USER`。
5. `/memory add note1` -> `已保存记忆：note1`；`/memory` -> `4c4affaa · SEMANTIC · user · note1`。
6. `/memory forget 4` -> `已遗忘记忆：4c4affaa`，数据库 `memories` 计数 0。

## 需求验收

| 需求 | 结论 | 说明 |
| --- | --- | --- |
| 多活动任务 | PASS | 真机创建 `task one` 后存在两个活动任务 |
| 模糊取消选择卡 | PASS | `m5-selection.png`、`db-m5.txt` |
| 选择后只取消一个 | PASS | `task one` CANCELLED，其余不变 |
| 资源锁与等待释放 | PASS | `ResourceLockManagerTest` 覆盖等待队列、releaseWaitingLocks |
| 依赖唤醒 | PASS | `DependencyScheduler.readyDependents` 单测 |
| job_traces 持久化与隔离 | PASS | DB 有一条 trace；`ContextAssemblerTest` |
| `/memory` 列表/添加/遗忘 | PASS | 真机流程和 `db-memory.txt` |
| 四层记忆模型 | PASS | `MemoryLayer` 枚举；当前测试用 SEMANTIC |
| 数据库版本 3 迁移 | PASS | `db-migration.txt` |

## 未验证或未实现

- 并行执行未实现，步骤由 Mutex 串行。
- Echo USER_INTERVENTION 到 `PAUSED_BY_USER` 的接线未实现。
- Keystore 记忆加密未实现。
- `/memory forget` 错误输入路径和 Android 15 专项未验证。

## 证据

- [m5-selection.png](evidence/m5-selection.png)
- [m5-memory.png](evidence/m5-memory.png)
- [db-m5.txt](evidence/db-m5.txt)
- [db-memory.txt](evidence/db-memory.txt)
- [db-migration.txt](evidence/db-migration.txt)
- [ui-flow.txt](evidence/ui-flow.txt)
- [build.txt](evidence/build.txt)
