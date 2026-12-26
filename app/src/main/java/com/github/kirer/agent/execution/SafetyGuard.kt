package com.github.kirer.agent.execution

import com.github.kirer.agent.policy.PolicyDecision
import com.github.kirer.agent.policy.PolicyEngine
import com.github.kirer.agent.policy.PolicyEvaluation
import com.github.kirer.agent.policy.RiskLevel
import com.github.kirer.agent.runtime.AppAccess

internal class SafetyGuard(private val builtInProtected: Set<String>) {
    fun evaluate(
        actionType: String,
        isLocked: Boolean,
        packageName: String?,
        customDenied: Set<String> = emptySet(),
        allowProtected: Boolean = false,
    ): PolicyEvaluation {
        if (isLocked || packageName == null || !AppAccess.eligible(packageName) ||
            packageName in customDenied || (!allowProtected && packageName in builtInProtected)
        ) {
            return PolicyEvaluation(PolicyDecision.DENY, RiskLevel.SECURITY)
        }
        return PolicyEngine.evaluate(actionType)
    }
}
