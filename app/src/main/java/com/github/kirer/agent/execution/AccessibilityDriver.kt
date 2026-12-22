package com.github.kirer.agent.execution

import com.github.kirer.agent.accessibility.AgentAccessibilityService

class AccessibilityDriver : ExecutionDriver {
    override val id: String = "accessibility"

    private val cancelledActionIds = mutableSetOf<String>()

    override suspend fun probe(request: CapabilityProbe): DriverCapability {
        return if (AgentAccessibilityService.connected) {
            DriverCapability(available = true, canReadTree = true, canClick = true)
        } else {
            DriverCapability(available = false, canReadTree = false, canClick = false, reason = "无障碍服务未连接")
        }
    }

    override suspend fun execute(action: ActionRequest): ActionResult {
        if (action.type != "CLICK_TEXT") {
            return ActionResult(false, false, "unsupported action type: ${action.type}")
        }
        val text = action.text ?: return ActionResult(false, false, "CLICK_TEXT requires text")
        val accepted = AgentAccessibilityService.clickByText(text)
        return ActionResult(
            success = accepted,
            dispatched = accepted,
            detail = if (accepted) "click dispatched for '$text'" else "click not performed for '$text'",
        )
    }

    override suspend fun inspect(request: InspectRequest): ScreenSnapshot =
        AgentAccessibilityService.snapshotActiveWindow(request.expectedText)

    override suspend fun verify(expectation: ActionExpectation): VerificationResult {
        if (expectation.expectedText == null) return VerificationResult(true, "no expected text")
        val snapshot = AgentAccessibilityService.snapshotActiveWindow(expectation.expectedText)
        return VerificationResult(
            verified = snapshot.expectedTextFound == true,
            detail = "nodes=${snapshot.nodeCount}, expectedTextFound=${snapshot.expectedTextFound}",
        )
    }

    override suspend fun pauseToCheckpoint(jobId: String): DriverCheckpoint? = null

    override suspend fun cancel(actionId: String) {
        cancelledActionIds.add(actionId)
    }
}
