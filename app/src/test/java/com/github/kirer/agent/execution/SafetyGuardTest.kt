package com.github.kirer.agent.execution

import com.github.kirer.agent.BuildConfig
import com.github.kirer.agent.policy.PolicyDecision
import com.github.kirer.agent.policy.PolicyEngine
import org.junit.Assert.assertEquals
import org.junit.Test

class SafetyGuardTest {
    private val protectedApp = "example.bank"
    private val guard = SafetyGuard(setOf(protectedApp))
    private val read = PolicyEngine.ACTION_NOTIFICATION_READ

    @Test fun lockAndIneligiblePackagesCannotBeOverridden() {
        assertEquals(PolicyDecision.DENY, guard.evaluate(read, true, "example.app").decision)
        for (pkg in listOf(null, "", "invalid", BuildConfig.APPLICATION_ID, "com.android.settings",
            "com.android.permissioncontroller")) {
            assertEquals(PolicyDecision.DENY, guard.evaluate(read, false, pkg, allowProtected = true).decision)
        }
    }

    @Test fun grantOnlyLiftsBuiltInProtection() {
        assertEquals(PolicyDecision.DENY, guard.evaluate(read, false, protectedApp).decision)
        assertEquals(PolicyDecision.ALLOW, guard.evaluate(read, false, protectedApp, allowProtected = true).decision)
        for (pkg in listOf(protectedApp, "example.other")) {
            val result = guard.evaluate(read, false, pkg, customDenied = setOf(pkg), allowProtected = true)
            assertEquals(PolicyDecision.DENY, result.decision)
        }
    }

    @Test fun stepConfirmationOnlyTightensAllowedActions() {
        val strict = SafetyGuard(confirmEach = setOf(protectedApp))
        val control = PolicyEngine.ACTION_VIRTUAL_DISPLAY_CONTROL
        assertEquals(PolicyDecision.REQUIRE_APPROVAL, strict.evaluate(control, false, protectedApp).decision)
        for (action in listOf(PolicyEngine.ACTION_PAYMENT, "unknown")) {
            assertEquals(PolicyEngine.evaluate(action), strict.evaluate(action, false, protectedApp))
        }
        assertEquals(PolicyDecision.DENY, strict.evaluate(control, true, protectedApp).decision)
    }

    @Test fun permittedPackagesPreserveActionDecisionAndRisk() {
        for (action in listOf(read, PolicyEngine.ACTION_NOTIFICATION_REPLY, PolicyEngine.ACTION_PAYMENT, "unknown")) {
            assertEquals(PolicyEngine.evaluate(action), guard.evaluate(action, false, "example.app"))
            assertEquals(PolicyEngine.evaluate(action), guard.evaluate(action, false, protectedApp, allowProtected = true))
        }
    }
}
