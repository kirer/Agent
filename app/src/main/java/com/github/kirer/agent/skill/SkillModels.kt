package com.github.kirer.agent.skill

enum class SkillLifecycleState {
    TRACE_CAPTURED,
    DISTILLING,
    DRAFT,
    STATIC_VALIDATION,
    DRY_RUN_TEST,
    USER_APPROVAL,
    ACTIVE,
    MONITORING,
    NEEDS_HEAL,
    SUSPENDED,
}

data class SkillInput(
    val name: String,
    val type: String = "String",
    val required: Boolean = true,
)

data class SkillStep(
    val index: Int,
    val action: String,
    val locator: String? = null,
    val paramName: String? = null,
    val isFinalSubmit: Boolean = false,
)

data class SkillDefinition(
    val skillId: String,
    val version: Int,
    val name: String,
    val appVersionRange: String,
    val inputs: List<SkillInput>,
    val outputs: List<String>,
    val steps: List<SkillStep>,
    val dryRunStopStep: Int,
    val lifecycleState: SkillLifecycleState,
    val dryRunPassed: Boolean,
    val failStreak: Int = 0,
)

data class SkillValidation(val errors: List<String>) {
    val valid: Boolean get() = errors.isEmpty()
}

object SkillValidator {
    private val rangePattern = Regex("^\\d+-\\d+$")

    fun validate(skill: SkillDefinition): SkillValidation {
        val errors = mutableListOf<String>()
        if (skill.skillId.isBlank()) errors += "skillId 不能为空"
        if (skill.inputs.isEmpty()) errors += "inputSchema 不能为空"
        if (skill.steps.isEmpty()) errors += "steps 不能为空"
        if (!rangePattern.matches(skill.appVersionRange)) errors += "appVersionRange 必须是 min-max"
        val sorted = skill.steps.sortedBy { it.index }
        if (sorted.map { it.index } != sorted.indices.toList()) errors += "step index 必须从 0 连续"
        val inputNames = skill.inputs.map { it.name }.toSet()
        sorted.forEach { step ->
            if (step.paramName != null && step.paramName !in inputNames) {
                errors += "step ${step.index} 引用了未定义参数 ${step.paramName}"
            }
        }
        if (skill.dryRunStopStep !in 1..skill.steps.size) {
            errors += "dryRunStopStep 超出步骤范围"
        } else {
            val finalIndex = sorted.indexOfFirst { it.isFinalSubmit }
            if (finalIndex >= 0 && skill.dryRunStopStep > finalIndex) {
                errors += "dryRunStopStep 必须停在最终提交步之前"
            }
        }
        return SkillValidation(errors)
    }
}

data class DryRunResult(
    val executedSteps: List<Int>,
    val blockedAt: Int?,
    val boundParams: Map<String, String>,
    val passed: Boolean,
    val message: String,
)

object SkillRunner {
    fun runDryRun(skill: SkillDefinition, params: Map<String, String>): DryRunResult {
        val validation = SkillValidator.validate(skill)
        if (!validation.valid) return DryRunResult(emptyList(), null, emptyMap(), false, validation.errors.joinToString("; "))
        val executed = mutableListOf<Int>()
        val bound = linkedMapOf<String, String>()
        for (step in skill.steps.sortedBy { it.index }) {
            if (step.index >= skill.dryRunStopStep) break
            if (step.paramName != null) {
                val value = params[step.paramName]
                    ?: return DryRunResult(executed, step.index, bound, false, "缺少参数 ${step.paramName}")
                bound[step.paramName] = value
            }
            executed += step.index
        }
        val finalStepExecuted = skill.steps.any { it.isFinalSubmit && it.index in executed }
        if (finalStepExecuted) return DryRunResult(executed, null, bound, false, "DRY_RUN 不得执行最终提交步")
        return DryRunResult(executed, skill.dryRunStopStep, bound, true, "DRY_RUN 停在最终提交步之前")
    }
}

object SkillLifecyclePolicy {
    fun afterExecution(skill: SkillDefinition, success: Boolean): SkillDefinition {
        if (skill.lifecycleState != SkillLifecycleState.ACTIVE) return skill
        val failures = if (success) 0 else skill.failStreak + 1
        return skill.copy(
            failStreak = failures,
            lifecycleState = if (failures >= 3) SkillLifecycleState.SUSPENDED else SkillLifecycleState.ACTIVE,
        )
    }

    fun stateAfterUpgrade(skill: SkillDefinition, installedVersionCode: Int): SkillLifecycleState {
        val range = skill.appVersionRange.split('-').mapNotNull { it.toIntOrNull() }
        if (range.size != 2) return SkillLifecycleState.SUSPENDED
        return if (installedVersionCode in range[0]..range[1]) skill.lifecycleState else SkillLifecycleState.SUSPENDED
    }
}

object SkillHealing {
    fun proposeLocatorUpdate(skill: SkillDefinition, stepIndex: Int, newLocator: String): SkillDefinition? {
        if (skill.steps.none { it.index == stepIndex }) return null
        return skill.copy(
            version = skill.version + 1,
            steps = skill.steps.map { if (it.index == stepIndex) it.copy(locator = newLocator) else it },
            lifecycleState = SkillLifecycleState.NEEDS_HEAL,
            dryRunPassed = false,
        )
    }
}

object SkillDemo {
    fun messageReply(): SkillDefinition = SkillDefinition(
        skillId = "demo.message_reply",
        version = 1,
        name = "演示消息回复",
        appVersionRange = "1-1000",
        inputs = listOf(SkillInput("message", "String", true)),
        outputs = listOf("sent_text"),
        steps = listOf(
            SkillStep(0, "OPEN_SCREEN", "chat"),
            SkillStep(1, "TYPE_TEXT", "input_field", paramName = "message"),
            SkillStep(2, "SUBMIT", "send_button", isFinalSubmit = true),
        ),
        dryRunStopStep = 2,
        lifecycleState = SkillLifecycleState.DRAFT,
        dryRunPassed = false,
    )
}

object SkillDistiller {
    fun distillDraft(traceId: String, inputName: String = "value"): SkillDefinition {
        val base = SkillDemo.messageReply()
        return base.copy(
            skillId = "distilled.$traceId",
            name = "从轨迹蒸馏的 Skill",
            inputs = listOf(SkillInput(inputName, "String", true)),
            steps = base.steps.map { step ->
                if (step.paramName != null) step.copy(paramName = inputName) else step
            },
            lifecycleState = SkillLifecycleState.DRAFT,
            dryRunPassed = false,
        )
    }
}
