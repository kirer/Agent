package com.github.kirer.agent.skill

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SkillEngineTest {
    @Test
    fun validatorAcceptsDemoAndRejectsBadDryRunStop() {
        assertTrue(SkillValidator.validate(SkillDemo.messageReply()).valid)
        assertFalse(SkillValidator.validate(SkillDemo.messageReply().copy(dryRunStopStep = 3)).valid)
        assertFalse(SkillValidator.validate(SkillDemo.messageReply().copy(inputs = emptyList())).valid)
    }

    @Test
    fun dryRunStopsBeforeFinalSubmitAndBindsInput() {
        val result = SkillRunner.runDryRun(
            SkillDemo.messageReply(),
            mapOf("message" to "hello m6"),
        )
        assertTrue(result.passed)
        assertEquals(listOf(0, 1), result.executedSteps)
        assertEquals(2, result.blockedAt)
        assertEquals("hello m6", result.boundParams["message"])
        assertFalse(result.executedSteps.contains(2))
    }

    @Test
    fun missingInputFailsDryRun() {
        assertFalse(SkillRunner.runDryRun(SkillDemo.messageReply(), emptyMap()).passed)
    }

    @Test
    fun distillerCreatesDraftWithParameterSchema() {
        val draft = SkillDistiller.distillDraft("trace-1", "value")
        assertTrue(draft.skillId.startsWith("distilled."))
        assertTrue(SkillValidator.validate(draft).valid)
        assertEquals(SkillLifecycleState.DRAFT, draft.lifecycleState)
    }

    @Test
    fun lifecycleAndHealingNeverChangeTaskGoalOrRisk() {
        val skill = SkillDemo.messageReply()
        assertEquals(SkillLifecycleState.DRAFT, SkillLifecyclePolicy.stateAfterUpgrade(skill, 1))
        assertEquals(SkillLifecycleState.SUSPENDED, SkillLifecyclePolicy.stateAfterUpgrade(skill, 9999))
        val healed = SkillHealing.proposeLocatorUpdate(skill, 1, "new_locator")
        assertNotNull(healed)
        assertEquals(2, healed!!.version)
        assertEquals(SkillLifecycleState.NEEDS_HEAL, healed.lifecycleState)
        assertEquals("new_locator", healed.steps.first { it.index == 1 }.locator)
        assertEquals(skill.steps.first { it.index == 2 }, healed.steps.first { it.index == 2 })
    }
}
