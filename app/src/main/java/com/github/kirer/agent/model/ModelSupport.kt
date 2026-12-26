package com.github.kirer.agent.model

import kotlinx.coroutines.delay
import org.json.JSONObject

data class RedactionResult(
    val text: String,
    val redacted: Boolean,
)

object PiiRedactor {
    private val rules: List<Pair<Regex, String>> = listOf(
        Regex("""(?<!\d)1[3-9]\d{9}(?!\d)""") to "<PHONE_REDACTED>",
        Regex("""[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\.[a-zA-Z]{2,}""") to "<EMAIL_REDACTED>",
        // OTP / verification codes: Chinese and English labels, with optional 为/是/:/：/= separators.
        Regex("""(?i)(验证码|校验码|OTP|verification\s*code)\s*(?:为|是|[:：=])?\s*\d{4,8}""") to "<OTP_REDACTED>",
        // Passwords: Chinese and English labels, including 是/为 separators.
        Regex("""(?i)(密码|口令|password|passwd)\s*(?:是|为|[:：=])?\s*\S+""") to "<PASSWORD_REDACTED>",
        // API keys and similar credentials: label = value forms.
        Regex("""(?i)(api[_-]?key|secret|token|access[_-]?key)\s*(?:是|为|[:：=])\s*\S+""") to "<SECRET_REDACTED>",
        Regex("""\b\d{17}[\dXx]\b""") to "<ID_REDACTED>",
        Regex("""\b\d{16,19}\b""") to "<BANK_CARD_REDACTED>",
        Regex("""(?i)Bearer\s+[A-Za-z0-9._\-]+""") to "Bearer <TOKEN_REDACTED>",
        Regex("""\bsk-[A-Za-z0-9_-]{8,}\b""") to "<TOKEN_REDACTED>",
    )

    fun redact(input: String): RedactionResult {
        var text = input
        var redacted = false
        rules.forEach { (regex, replacement) ->
            val next = regex.replace(text, replacement)
            if (next != text) redacted = true
            text = next
        }
        return RedactionResult(text = text, redacted = redacted)
    }
}

sealed interface ValidationResult {
    data class Valid(val json: JSONObject) : ValidationResult
    data class Invalid(val reason: String) : ValidationResult
}

object SchemaValidator {
    fun validate(content: String, schema: ResponseSchema): ValidationResult {
        val json = runCatching { JSONObject(content) }.getOrElse {
            return ValidationResult.Invalid("响应不是合法 JSON")
        }
        val missing = schema.requiredKeys.filter { !json.has(it) || json.isNull(it) }
        if (missing.isNotEmpty()) {
            return ValidationResult.Invalid("缺少字段: ${missing.joinToString(",")}")
        }
        if (schema.allowedActions.isNotEmpty()) {
            val action = json.optString("action")
            if (action !in schema.allowedActions) {
                return ValidationResult.Invalid("动作不在白名单: $action")
            }
        }
        return ValidationResult.Valid(json)
    }
}

class FakeModelGateway(
    private val delayMillis: Long = 150,
) : ModelGateway {
    override suspend fun complete(request: ModelRequest): ModelResponse {
        delay(delayMillis)
        val action = if (request.step == 0) "CHECKPOINT" else "COMPLETE"
        val summary = if (request.step == 0) {
            "已完成第一步分析，检查点已保存"
        } else {
            "任务已完成（假网关）"
        }
        val content = JSONObject()
            .put("action", action)
            .put("summary", summary)
            .toString()
        val inputTokens = (request.systemPrompt.length + request.trustedUserContext.length) / 4 + 16
        val outputTokens = content.length / 4 + 8
        return ModelResponse(
            content = content,
            inputTokens = inputTokens,
            outputTokens = outputTokens,
            modelId = "fake/m2-runtime",
        )
    }
}
