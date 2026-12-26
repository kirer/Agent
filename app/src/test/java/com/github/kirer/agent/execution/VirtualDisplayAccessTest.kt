package com.github.kirer.agent.execution

import com.github.kirer.agent.data.settings.AppRule
import com.github.kirer.agent.data.settings.AppRules
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VirtualDisplayAccessTest {
    private val app = "example.app"
    private var locked = false
    private val allowed = mutableSetOf(app, "com.android.systemui", "com.android.settings")
    private var rules = AppRules()
    private val access = VirtualDisplayAccess({ allowed }, { locked }, { rules })

    @Test fun denyOverridesGrantUntilRuleIsRestored() {
        rules = rules.withRule(app, AppRule.DENY)
        assertFalse(dispatched(app))
        rules = rules.withRule(app, AppRule.NORMAL)
        assertTrue(dispatched(app))
    }

    @Test fun protectedExceptionIsPackageScopedAndCannotOverrideDenialOrRevocation() {
        val system = "com.android.systemui"
        rules = AppRules(allowProtected = setOf(app))
        assertFalse(dispatched(system))
        rules = AppRules(allowProtected = setOf(system))
        assertTrue(dispatched(system))
        rules = rules.withRule(system, AppRule.DENY)
        assertFalse(dispatched(system))
        allowed.remove(system)
        rules = rules.withRule(system, AppRule.NORMAL)
        assertFalse(dispatched(system))
    }

    @Test fun ordinaryGrantDoesNotCountAsStepApproval() {
        rules = rules.withRule(app, AppRule.CONFIRM)
        assertFalse(dispatched(app))
        assertFalse(dispatched(app))
        rules = rules.withRule(app, AppRule.NORMAL)
        assertTrue(dispatched(app))
    }

    private fun dispatched(pkg: String): Boolean {
        var sent = false
        runCatching { access.dispatch(pkg) { sent = true } }
            .onFailure { if (it !is IllegalStateException) throw it }
        return sent
    }

    @Test fun lockingBetweenActionsBlocksNextAction() {
        assertTrue(dispatched(app))
        locked = true
        assertFalse(dispatched(app))
    }

    @Test fun ordinaryGrantCannotUnlockProtectedOrIneligiblePackage() {
        assertFalse(dispatched("com.android.systemui"))
        assertFalse(dispatched("com.android.settings"))
    }

    @Test fun revocationTakesEffectInSameSession() {
        assertTrue(dispatched(app))
        allowed.remove(app)
        assertFalse(dispatched(app))
    }
}
