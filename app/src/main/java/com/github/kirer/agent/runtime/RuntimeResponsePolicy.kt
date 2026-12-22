package com.github.kirer.agent.runtime

import com.github.kirer.agent.model.ResponseSchema
import com.github.kirer.agent.model.SchemaValidator
import com.github.kirer.agent.model.ValidationResult

sealed interface RuntimePolicyResult {
    data class Accepted(val action: String, val summary: String) : RuntimePolicyResult
    data class Rejected(val reason: String) : RuntimePolicyResult
}

object RuntimeResponsePolicy {
    val schema = ResponseSchema(
        requiredKeys = setOf("action", "summary"),
        allowedActions = setOf("CHECKPOINT", "COMPLETE"),
    )

    fun evaluate(content: String): RuntimePolicyResult {
        return when (val validation = SchemaValidator.validate(content, schema)) {
            is ValidationResult.Invalid -> RuntimePolicyResult.Rejected(validation.reason)
            is ValidationResult.Valid -> RuntimePolicyResult.Accepted(
                action = validation.json.getString("action"),
                summary = validation.json.getString("summary"),
            )
        }
    }
}
