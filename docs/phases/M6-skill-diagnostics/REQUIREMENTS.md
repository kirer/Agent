# M6 参数化 Skill 与诊断生态需求

## 目标

实现参数化 Skill 的验证、安全试跑、用户审批和生命周期状态；实现脱敏诊断导出；根据 M1 结论记录 VirtualDisplay 生产决策；完成全项目交接和最终验收。

## 范围

包含：

- `SkillDefinition`、`SkillInput`、`SkillStep`、`SkillLifecycleState` 和 JSON 编解码。
- `SkillValidator`、`SkillRunner`、`SkillDistiller`、`SkillHealing`、`SkillLifecyclePolicy`。
- `skills` Room 表和版本 4 迁移。
- `/skills` 列表和 `/skills demo` 演示 Skill。
- `SKILL_CARD` 批准/拒绝按钮。
- `/export` 脱敏诊断 JSON。
- VirtualDisplay 生产路线冻结的最终决定。
- 整项目最终验收汇总。

不包含：

- 真实第三方 App 的 Skill 回放。
- 真实 VLM 或网络模型。
- 生产级签名、Skill 市场、云端同步。

## 功能需求

| ID | 需求 |
| --- | --- |
| M6-F-01 | Skill 数据模型和 `SkillValidator` 校验必填字段、步骤、参数、版本和 dryRunStopStep |
| M6-F-02 | `SkillRunner.runDryRun` 在最终提交步前停止并绑定参数 |
| M6-F-03 | `SkillLifecycleState` 和版本超范围 SUSPENDED 规则 |
| M6-F-04 | `SkillDistiller.distillDraft` 生成草案；`SkillHealing` 只生成定位器候选 |
| M6-F-05 | 数据库版本 4 增加 `skills` 表并迁移 |
| M6-F-06 | `/skills` 列出 Skill 和状态 |
| M6-F-07 | `/skills demo` 通过验证、DRY_RUN 并产生 `SKILL_CARD` |
| M6-F-08 | SKILL_CARD 批准变为 ACTIVE，拒绝回到 DRAFT |
| M6-F-09 | `/export` 生成脱敏诊断 JSON 且不含正文和 token |
| M6-F-10 | VirtualDisplay 生产路线冻结写入最终决定和导出 |

## 非功能需求

- 不因 Skill 试跑执行最终提交。
- 不把消息正文、回复文本或凭据写入导出。
- 继续用 `verify.ps1` 验证，不破坏 M0-M5 测试。

## 验收条件

- 31 项单元测试通过，Debug 和 Release 构建通过。
- 真机 `/skills demo` 产生 USER_APPROVAL 的 `SKILL_CARD`，DRY_RUN executed=[0,1] blockedAt=2。
- 点击批准 Skill 后数据库 state=ACTIVE，`/skills` 列表显示 ACTIVE。
- `/export` 文件存在，敏感扫描通过。
- 文档完成最终验收和交接。
