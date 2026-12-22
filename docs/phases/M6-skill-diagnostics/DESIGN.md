# M6 参数化 Skill 与诊断生态设计

## Skill 数据

```kotlin
enum class SkillLifecycleState {
    TRACE_CAPTURED, DISTILLING, DRAFT, STATIC_VALIDATION, DRY_RUN_TEST,
    USER_APPROVAL, ACTIVE, MONITORING, NEEDS_HEAL, SUSPENDED,
}
data class SkillInput(val name: String, val type: String, val required: Boolean)
data class SkillStep(val index: Int, val action: String, val locator: String?, val paramName: String?, val isFinalSubmit: Boolean)
data class SkillDefinition(
    val skillId: String, val version: Int, val name: String, val appVersionRange: String,
    val inputs: List<SkillInput>, val outputs: List<String>, val steps: List<SkillStep>,
    val dryRunStopStep: Int, val lifecycleState: SkillLifecycleState,
    val dryRunPassed: Boolean, val failStreak: Int,
)
```

`skills` 表以 `skill_id` 和 `version` 为复合主键，存储 `input_schema_json`、`output_bindings_json`、`steps_json`、`dry_run_passed`、`fail_streak`、`dry_run_stop_step` 和 `app_version_range`。

## 验证和试跑

`SkillValidator` 检查 skillId、inputs、steps 连续 index、参数引用、`appVersionRange`、`dryRunStopStep` 和最终提交步关系。

`SkillRunner.runDryRun` 只执行 `step.index < dryRunStopStep` 的步骤，记录 executedSteps、blockedAt 和 boundParams；若最终提交步被执行则失败。

`SkillLifecyclePolicy.stateAfterUpgrade` 在已安装版本码超出 appVersionRange 时返回 SUSPENDED。`SkillHealing.proposeLocatorUpdate` 生成新版本且只改目标 locator，不改变风险动作。

## 命令和 UI

- `/skills` 列出 `skillId vN · lifecycle · dryRunPassed`。
- `/skills demo` 使用 `SkillDemo.messageReply`，验证、DRY_RUN 后保存为 `USER_APPROVAL` 并显示 `SKILL_CARD`。
- `SKILL_CARD` 显示 skill、inputSchema、outputBindings、DRY_RUN 结果和批准/拒绝按钮。
- 批准调用 `SkillStore.approve`，必须从 `USER_APPROVAL` 到 `ACTIVE`；拒绝回到 `DRAFT`。

## 诊断导出

`RedactedBundleExporter` 写入 `files/exports/agent-diagnostics-latest.json`。字段只有生成时间、应用版本、设备摘要、计数、任务状态分布、能力摘要、VirtualDisplay 决策和脱敏说明；不包含 session 文本、回答、回复文本、token、验证码。

## VirtualDisplay 最终决定

M1 在 Android 13 上只验证了私有 `DisplayManager.createVirtualDisplay` 可创建并释放，未验证输入和 Activity 启动。生产路径保持冻结，导出字段 `virtualDisplayDecision` 记录该结论。
