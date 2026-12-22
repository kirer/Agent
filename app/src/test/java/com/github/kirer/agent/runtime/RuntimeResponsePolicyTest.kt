package com.github.kirer.agent.runtime

import org.junit.Assert.assertTrue
import org.junit.Test

class RuntimeResponsePolicyTest {
    @Test
    fun acceptsOnlyWhitelistedActions() {
        assertTrue(RuntimeResponsePolicy.evaluate("""{"action":"COMPLETE","summary":"done"}""") is RuntimePolicyResult.Accepted)
        assertTrue(RuntimeResponsePolicy.evaluate("""{"action":"SEND_MESSAGE","summary":"bad"}""") is RuntimePolicyResult.Rejected)
        assertTrue(RuntimeResponsePolicy.evaluate("""{"action":"COMPLETE"}""") is RuntimePolicyResult.Rejected)
    }
}
