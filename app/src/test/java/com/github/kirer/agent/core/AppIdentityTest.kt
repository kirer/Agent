package com.github.kirer.agent.core

import org.junit.Assert.assertEquals
import org.junit.Test

class AppIdentityTest {
    @Test
    fun identityMatchesProductContract() {
        assertEquals("Agent", AppIdentity.APP_NAME)
        assertEquals("com.github.kirer.agent", AppIdentity.PACKAGE_NAME)
    }

    @Test
    fun mainSessionIdIsStable() {
        assertEquals("main", AppIdentity.MAIN_SESSION_ID)
    }
}
