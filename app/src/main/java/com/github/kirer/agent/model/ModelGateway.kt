package com.github.kirer.agent.model

import com.github.kirer.agent.data.settings.ModelProviderConfig

enum class ModelTier {
    FAST,
    PLANNER,
    VISION,
    LOCAL,
}

data class UntrustedPayload(
    val source: String,
    val packageName: String?,
    val content: String,
)

data class TokenBudget(
    val maxInputTokens: Int,
    val maxOutputTokens: Int,
    val maxSteps: Int,
)

data class PiiRedactionPolicy(
    val enabled: Boolean = true,
)

data class ResponseSchema(
    val requiredKeys: Set<String>,
    val allowedActions: Set<String>,
)

data class ModelRequest(
    val jobId: String?,
    val tier: ModelTier,
    val systemPrompt: String,
    val trustedUserContext: String,
    val untrustedObservations: List<UntrustedPayload>,
    val toolSchemas: List<String>,
    val responseSchema: ResponseSchema?,
    val budget: TokenBudget,
    val piiPolicy: PiiRedactionPolicy,
    val step: Int = 0,
    val checkpointSummary: String? = null,
    val imageDataUrls: List<String> = emptyList(),
    val configSnapshot: ModelProviderConfig? = null,
)

data class ModelResponse(
    val content: String,
    val inputTokens: Int,
    val outputTokens: Int,
    val modelId: String,
)

interface ModelGateway {
    suspend fun complete(request: ModelRequest): ModelResponse
}
