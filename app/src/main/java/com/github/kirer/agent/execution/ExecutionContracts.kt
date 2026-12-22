package com.github.kirer.agent.execution

data class CapabilityProbe(val actionType: String = "INSPECT")

data class DriverCapability(
    val available: Boolean,
    val canReadTree: Boolean,
    val canClick: Boolean,
    val reason: String? = null,
)

data class ActionRequest(
    val actionId: String,
    val type: String,
    val text: String? = null,
)

data class ActionResult(
    val success: Boolean,
    val dispatched: Boolean,
    val detail: String,
)

data class InspectRequest(val expectedText: String? = null)

data class ScreenSnapshot(
    val serviceConnected: Boolean,
    val rootAvailable: Boolean,
    val nodeCount: Int = 0,
    val clickableCount: Int = 0,
    val packageName: String? = null,
    val expectedTextFound: Boolean? = null,
    val error: String? = null,
)

data class ActionExpectation(val expectedText: String? = null)

data class VerificationResult(val verified: Boolean, val detail: String)

data class DriverCheckpoint(val actionId: String, val step: Int, val stateJson: String)

interface ExecutionDriver {
    val id: String

    suspend fun probe(request: CapabilityProbe): DriverCapability
    suspend fun execute(action: ActionRequest): ActionResult
    suspend fun inspect(request: InspectRequest): ScreenSnapshot
    suspend fun verify(expectation: ActionExpectation): VerificationResult
    suspend fun pauseToCheckpoint(jobId: String): DriverCheckpoint?
    suspend fun cancel(actionId: String)
}
