package com.github.kirer.agent.execution

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VirtualDisplayAccessTest {
    private val app = "example.app"
    private var locked = false
    private val allowed = mutableSetOf(app, "com.android.systemui", "com.android.settings")
    private val access = VirtualDisplayAccess({ allowed }, { locked })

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
