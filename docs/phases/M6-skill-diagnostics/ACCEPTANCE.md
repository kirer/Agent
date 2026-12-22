# M6 验收记录

验证日期：2026-12-22
设备：Xiaomi 2201123C，Android 13，SDK 33，MIUI 14，构建号 `V14.0.22.12.5.DEV`

## 自动检查

- `verify.ps1` 退出码 0，`BUILD SUCCESSFUL`。
- 单元测试 31 项通过，失败 0，错误 0。
- `SkillEngineTest` 覆盖验证、DRY_RUN 停在提交前、缺参数、生命周期、SUSPENDED、自愈候选和蒸馏。
- Debug 和 Release 构建通过；Room schema 4 生成。

## 真机验证

1. 在 M5 数据库上安装 M6：`user_version=4`，`skills` 表存在，M5 任务保留。
2. `/skills demo` 显示 `SKILL_CARD` 审批 Skill：演示消息回复：
   - `skill: demo.message_reply v1`
   - `inputSchema: message:String required`
   - `outputBindings: sent_text`
   - `dryRun: DRY_RUN 停在最终提交步之前; executed=[0, 1]; blockedAt=2`
   - `lifecycle: USER_APPROVAL`
   - 按钮 `批准 Skill` / `拒绝 Skill`
3. 点击 `批准 Skill`：`Skill 已批准并激活：demo.message_reply v1 ACTIVE`；数据库 `lifecycle_state=ACTIVE`、`dry_run_passed=1`。
4. `/skills`：`demo.message_reply v1 · ACTIVE · dryRunPassed=true`。
5. `/export`：`诊断导出` 文件 `agent-diagnostics-latest.json`，937 字节，已脱敏。`export-latest.json` 只含计数、状态、能力摘要。敏感扫描 `hello`、`note1`、`task one`、`m1_reply`、`replyText` 全部 false。
6. 导出文件 `virtualDisplayDecision` 为 `frozen: M1 createVirtualDisplay works on Android 13, production path disabled`。

## 需求验收

| 需求 | 结论 |
| --- | --- |
| M6-F-01 SkillValidator | PASS `SkillEngineTest` |
| M6-F-02 SkillRunner DRY_RUN | PASS executed [0,1], blockedAt 2 |
| M6-F-03 生命周期和版本 SUSPENDED | PASS `SkillEngineTest` |
| M6-F-04 SkillDistiller/SkillHealing | PASS `SkillEngineTest` |
| M6-F-05 数据库 v4 迁移 | PASS `db-migration.txt` |
| M6-F-06 `/skills` 列表 | PASS 真机 |
| M6-F-07 `/skills demo` + SKILL_CARD | PASS `m6-skill-card.png` |
| M6-F-08 批准/拒绝 | PASS 批准真机；拒绝路径代码覆盖 |
| M6-F-09 `/export` 脱敏 | PASS `export-latest.json` |
| M6-F-10 VirtualDisplay 决定 | PASS 导出字段和 ADR-0012 |

## 证据

- [m6-skill-card.png](evidence/m6-skill-card.png)
- [m6-export.png](evidence/m6-export.png)
- [export-latest.json](evidence/export-latest.json)
- [db-skill-pending.txt](evidence/db-skill-pending.txt)
- [db-skill-active.txt](evidence/db-skill-active.txt)
- [db-migration.txt](evidence/db-migration.txt)
- [ui-flow.txt](evidence/ui-flow.txt)
- [build.txt](evidence/build.txt)
