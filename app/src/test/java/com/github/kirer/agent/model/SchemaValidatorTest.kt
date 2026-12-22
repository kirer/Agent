package com.github.kirer.agent.model

import org.junit.Assert.assertTrue
import org.junit.Test

class SchemaValidatorTest {
    private val schema = ResponseSchema(
        requiredKeys = setOf("action", "summary"),
        allowedActions = setOf("CHECKPOINT", "COMPLETE"),
    )

    @Test
    fun acceptsAllowedAction() {
        val result = SchemaValidator.validate("""{"action":"CHECKPOINT","summary":"ok"}""", schema)
        assertTrue(result is ValidationResult.Valid)
    }

    @Test
    fun rejectsMissingFieldAndDisallowedAction() {
        assertTrue(SchemaValidator.validate("""{"action":"CHECKPOINT"}""", schema) is ValidationResult.Invalid)
        assertTrue(SchemaValidator.validate("""{"action":"SEND_MESSAGE","summary":"no"}""", schema) is ValidationResult.Invalid)
        assertTrue(SchemaValidator.validate("not json", schema) is ValidationResult.Invalid)
    }
}
