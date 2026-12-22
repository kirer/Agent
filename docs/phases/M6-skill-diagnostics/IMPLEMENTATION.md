# M6 实现记录

## 完成内容

- `skill` 包：`SkillModels`、`SkillCodec`、`SkillStore`。
- `SkillValidator`、`SkillRunner`、`SkillDistiller`、`SkillHealing`、`SkillLifecyclePolicy`。
- 数据库版本 4 增加 `skills` 表和 `MIGRATION_3_4`。
- `/skills`、`/skills demo`、`SKILL_CARD` 批准/拒绝按钮。
- `diagnostics/RedactedBundleExporter.kt` 和 `/export`。
- 新增 5 项 M6 单元测试，总计 31 项。

## 关键文件

- `app/src/main/java/com/github/kirer/agent/skill/SkillModels.kt`
- `app/src/main/java/com/github/kirer/agent/skill/SkillCodec.kt`
- `app/src/main/java/com/github/kirer/agent/skill/SkillStore.kt`
- `app/src/main/java/com/github/kirer/agent/diagnostics/RedactedBundleExporter.kt`
- `app/src/main/java/com/github/kirer/agent/data/local/Entities.kt`、`Daos.kt`、`AgentDatabase.kt`
- `app/src/main/java/com/github/kirer/agent/dispatcher/SessionActionDispatcher.kt`
- `app/src/main/java/com/github/kirer/agent/ui/session/SingleSessionScreen.kt`、`SessionViewModel.kt`

## 实施步骤

1. 写 M6 需求和设计。
2. 实现 Skill 数据模型、校验、试跑、生命周期和蒸馏/自愈函数。
3. 数据库升到版本 4；在 M5 设备数据上安装 M6 APK，`user_version=4`，`skills` 表存在，旧任务保留。
4. `/skills demo`：校验通过，DRY_RUN `executed=[0,1] blockedAt=2`，状态 USER_APPROVAL，`SKILL_CARD` 显示批准/拒绝按钮。
5. 点击批准 Skill：数据库 state=ACTIVE，`/skills` 显示 ACTIVE。
6. `/export`：生成 `agent-diagnostics-latest.json`（937 字节），敏感扫描 hello/note1/task one/m1_reply/replyText 全部 false。
7. 新增 `SkillDistiller` 测试时发现其改名参数后 step 仍引用旧参数名导致 validator 失败；修正参数重命名后 31 项测试全部通过。
8. Debug 和 Release 构建通过。

## 已知边界

- 演示 Skill 不执行真实 Driver；只验证 schema、DRY_RUN 和审批状态。
- 没有真实 Skill 市场、签名或云同步。
- `SkillHealing` 只生成候选，不自动应用。
