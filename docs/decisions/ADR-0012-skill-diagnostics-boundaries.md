# ADR-0012 参数化 Skill 与诊断导出边界

- 状态：已接受
- 日期：2026-12-22
- 阶段：M6

## 决定

- 数据库版本 4 新增 `skills` 表（复合主键 skill_id + version），保存 input_schema、output_bindings、steps、dry_run_stop_step 和生命周期状态。
- `SkillValidator` 校验必填字段、连续 step index、参数引用、版本范围和 dryRunStopStep；`SkillRunner.runDryRun` 在 `dryRunStopStep` 前停止，不执行 `isFinalSubmit`。
- `/skills demo` 创建 `demo.message_reply` 演示 Skill：验证通过后试跑，状态 `USER_APPROVAL`，通过 `SKILL_CARD` 的“批准 Skill”变为 `ACTIVE`。
- `SkillDistiller.distillDraft` 和 `SkillHealing.proposeLocatorUpdate` 只生成候选或草稿，不执行真正动作，不降低已有风险。
- `/export` 只写计数、状态分布和能力摘要，不写消息正文、回复文本或 token。
- VirtualDisplay 生产路线保持冻结；M1 的私有虚拟屏创建成功只作为技术结论记录，不进入产品路径。

## 后果

- M6 是阶段开发完成，不等于方案全部生产级指标全部验收。未验证项在最终验收文档列出。
