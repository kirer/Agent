package com.github.kirer.agent.execution

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityDriverTest {
    @Test
    fun driverReportsDisconnectedWhenServiceIsNotConnected() = runBlocking {
        val driver = AccessibilityDriver()
        val capability = driver.probe(CapabilityProbe())
        assertFalse(capability.available)
        val snapshot = driver.inspect(InspectRequest("Agent"))
        assertFalse(snapshot.serviceConnected)
        assertFalse(driver.verify(ActionExpectation("Agent")).verified)
        val result = driver.execute(ActionRequest("a1", "UNSUPPORTED"))
        assertFalse(result.success)
        assertTrue(result.detail.contains("unsupported"))
    }
}
