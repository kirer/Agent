package com.github.kirer.agent.model

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeModelGatewayTest {
    private val request = ModelRequest(
        jobId = "j1",
        tier = ModelTier.PLANNER,
        systemPrompt = "system",
        trustedUserContext = "goal",
        untrustedObservations = emptyList(),
        toolSchemas = emptyList(),
        responseSchema = null,
        budget = TokenBudget(1000, 500, 2),
        piiPolicy = PiiRedactionPolicy(),
    )

    @Test
    fun firstStepIsCheckpointAndSecondIsComplete() = runBlocking {
        val gateway = FakeModelGateway(delayMillis = 0)
        val first = gateway.complete(request.copy(step = 0))
        val second = gateway.complete(request.copy(step = 1))
        assertTrue(first.content.contains("CHECKPOINT"))
        assertTrue(second.content.contains("COMPLETE"))
        assertTrue(first.modelId == "fake/m2-runtime")
    }
}
