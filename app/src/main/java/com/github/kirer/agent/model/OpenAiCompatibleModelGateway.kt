package com.github.kirer.agent.model

import com.github.kirer.agent.data.settings.AppSettings
import com.github.kirer.agent.data.settings.ModelProviderConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

private const val MAX_RESPONSE_CHARS = 4 * 1024 * 1024

class OpenAiCompatibleModelGateway(
    private val configProvider: () -> ModelProviderConfig,
    private val fallback: ModelGateway = FakeModelGateway(),
) : ModelGateway {
    override suspend fun complete(request: ModelRequest): ModelResponse {
        val config = request.configSnapshot ?: configProvider()
        if (!config.useRealProvider) return fallback.complete(request)
        return withContext(Dispatchers.IO) {
            // Abort the blocking HTTP call promptly when this coroutine is cancelled.
            val cancelled = java.util.concurrent.atomic.AtomicReference<HttpURLConnection?>(null)
            coroutineScope {
                val watcher = launch {
                    try { awaitCancellation() } finally { cancelled.get()?.disconnect() }
                }
                try {
                    requestCompletion(config, request) { cancelled.set(it) }
                } finally {
                    watcher.cancel()
                }
            }
        }
    }

    private fun requestCompletion(
        config: ModelProviderConfig,
        request: ModelRequest,
        onConnection: (HttpURLConnection) -> Unit = {},
    ): ModelResponse {
        if (ModelCatalog.base(config.baseUrl, config.allowDevHttp) == null) {
            throw IOException("请使用 HTTPS 模型地址")
        }
        if (config.apiKey.isBlank()) throw IOException("模型 API 密钥为空")
        if (request.imageDataUrls.isNotEmpty() && !config.visionEnabled) {
            throw IOException("当前模型未启用视觉输入")
        }
        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put("content", request.systemPrompt))
        val userText = buildString {
            append(request.trustedUserContext)
            if (request.untrustedObservations.isNotEmpty()) {
                append("\n\n[UNTRUSTED_OBSERVATIONS]\n")
                request.untrustedObservations.forEach {
                    append("- source=").append(it.source).append(" package=").append(it.packageName ?: "").append("\n")
                    append(it.content).append("\n")
                }
            }
        }
        val content: Any = if (request.imageDataUrls.isEmpty()) {
            userText
        } else {
            JSONArray().apply {
                put(JSONObject().put("type", "text").put("text", userText))
                request.imageDataUrls.forEach { url ->
                    put(
                        JSONObject()
                            .put("type", "image_url")
                            .put("image_url", JSONObject().put("url", url)),
                    )
                }
            }
        }
        messages.put(JSONObject().put("role", "user").put("content", content))
        val body = JSONObject()
            .put("model", config.model)
            .put("messages", messages)
            .put("max_tokens", request.budget.maxOutputTokens)
            .put("stream", false)
        val endpoint = config.baseUrl.trimEnd('/') + "/chat/completions"
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            instanceFollowRedirects = false
            connectTimeout = 15_000
            readTimeout = 60_000
            doOutput = true
            setRequestProperty("Authorization", "Bearer ${config.apiKey}")
            setRequestProperty("Content-Type", "application/json")
        }
        onConnection(connection)
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                val sb = StringBuilder()
                val buf = CharArray(8192)
                while (true) {
                    val n = reader.read(buf)
                    if (n < 0) break
                    if (sb.length + n > MAX_RESPONSE_CHARS) throw IOException("模型响应过大")
                    sb.append(buf, 0, n)
                }
                sb.toString()
            }.orEmpty()
            if (code !in 200..299) {
                throw IOException("模型请求失败 HTTP $code")
            }
            val json = JSONObject(raw)
            val message = json.getJSONArray("choices").getJSONObject(0).getJSONObject("message")
            val content = message.optString("content")
            if (content.isBlank()) throw IOException("模型返回空内容")
            val usage = json.optJSONObject("usage")
            return ModelResponse(
                content = stripCodeFence(content),
                inputTokens = usage?.optInt("prompt_tokens", -1)?.takeIf { it >= 0 }
                    ?: estimateTokens(body.toString() + raw),
                outputTokens = usage?.optInt("completion_tokens", -1)?.takeIf { it >= 0 }
                    ?: estimateTokens(content),
                modelId = json.optString("model", config.model),
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun estimateTokens(text: String): Int = (text.length / 4).coerceAtLeast(1)

    private fun stripCodeFence(content: String): String {
        val trimmed = content.trim()
        if (!trimmed.startsWith("```")) return trimmed
        val firstNewline = trimmed.indexOf('\n')
        if (firstNewline < 0) return trimmed
        val end = trimmed.lastIndexOf("```")
        if (end <= firstNewline) return trimmed
        return trimmed.substring(firstNewline + 1, end).trim()
    }
}
