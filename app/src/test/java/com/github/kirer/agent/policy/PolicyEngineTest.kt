package com.github.kirer.agent.policy

import org.junit.Assert.assertEquals
import org.junit.Test

class PolicyEngineTest {
    @Test
    fun notificationReplyRequiresApprovalAndHighRiskGoesToTakeover() {
        assertEquals(
            PolicyEvaluation(PolicyDecision.REQUIRE_APPROVAL, RiskLevel.EXTERNAL_LOW),
            PolicyEngine.evaluate(PolicyEngine.ACTION_NOTIFICATION_REPLY),
        )
        assertEquals(PolicyDecision.ALLOW, PolicyEngine.evaluate(PolicyEngine.ACTION_NOTIFICATION_READ).decision)
        assertEquals(PolicyDecision.REQUIRE_TAKEOVER, PolicyEngine.evaluate(PolicyEngine.ACTION_PAYMENT).decision)
        assertEquals(PolicyDecision.REQUIRE_TAKEOVER, PolicyEngine.evaluate(PolicyEngine.ACTION_LOGIN).decision)
        assertEquals(PolicyDecision.DENY, PolicyEngine.evaluate("UNKNOWN").decision)
    }
}
