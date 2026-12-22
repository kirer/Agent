package com.github.kirer.agent.policy

enum class RiskLevel {
    READ,
    LOCAL_WRITE,
    EXTERNAL_LOW,
    FINANCIAL,
    DESTRUCTIVE,
    SECURITY,
}

enum class PolicyDecision {
    ALLOW,
    REQUIRE_APPROVAL,
    REQUIRE_TAKEOVER,
    DENY,
}

data class PolicyEvaluation(
    val decision: PolicyDecision,
    val riskLevel: RiskLevel,
)

enum class DispatchState {
    PREPARED,
    DISPATCHED_UNKNOWN,
    CONFIRMED,
    FAILED,
    ABORTED,
}

enum class ReconcileStatus {
    NONE,
    PENDING,
    NEEDS_RECONCILIATION,
    CONFIRMED_SENT,
    CONFIRMED_NOT_SENT,
}

enum class ApprovalSource {
    UI_CARD,
    MODEL,
    SYSTEM,
}
