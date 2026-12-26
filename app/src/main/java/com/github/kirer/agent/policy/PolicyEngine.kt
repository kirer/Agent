package com.github.kirer.agent.policy

object PolicyEngine {
    const val ACTION_NOTIFICATION_READ = "NOTIFICATION_READ"
    const val ACTION_NOTIFICATION_REPLY = "NOTIFICATION_REPLY"
    const val ACTION_PAYMENT = "PAYMENT"
    const val ACTION_LOGIN = "LOGIN"
    const val ACTION_VIRTUAL_DISPLAY_CONTROL = "VIRTUAL_DISPLAY_CONTROL"
    const val ACTION_DELETE = "DELETE"

    fun evaluate(actionType: String): PolicyEvaluation = when (actionType) {
        ACTION_NOTIFICATION_READ -> PolicyEvaluation(PolicyDecision.ALLOW, RiskLevel.READ)
        ACTION_NOTIFICATION_REPLY -> PolicyEvaluation(PolicyDecision.REQUIRE_APPROVAL, RiskLevel.EXTERNAL_LOW)
        ACTION_PAYMENT -> PolicyEvaluation(PolicyDecision.REQUIRE_TAKEOVER, RiskLevel.FINANCIAL)
        ACTION_LOGIN -> PolicyEvaluation(PolicyDecision.REQUIRE_TAKEOVER, RiskLevel.SECURITY)
        ACTION_VIRTUAL_DISPLAY_CONTROL -> PolicyEvaluation(PolicyDecision.ALLOW, RiskLevel.LOCAL_WRITE)
        ACTION_DELETE -> PolicyEvaluation(PolicyDecision.REQUIRE_APPROVAL, RiskLevel.DESTRUCTIVE)
        else -> PolicyEvaluation(PolicyDecision.DENY, RiskLevel.SECURITY)
    }
}
