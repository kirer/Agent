package com.github.kirer.agent.runtime

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Streamable HTTP subset for public product search. Never forwards model credentials. */
class ProductMcp(private val endpoint: String) {
    private var session: String? = null

    suspend fun search(query: String): String? {
        post(1, "initialize", JSONObject()
            .put("protocolVersion", "2025-03-26")
            .put("capabilities", JSONObject())
            .put("clientInfo", JSONObject().put("name", "Agent").put("version", "1")))
        post(null, "notifications/initialized", JSONObject())
        val tools = post(2, "tools/list", JSONObject()).getJSONArray("tools")
        val tool = (0 until tools.length()).map { tools.getJSONObject(it) }.firstOrNull(::allowed)
            ?: return null
        val result = post(3, "tools/call", JSONObject().put("name", tool.getString("name"))
            .put("arguments", JSONObject().put("query", query)))
        if (result.optBoolean("isError")) return null
        val content = result.getJSONArray("content")
        return (0 until content.length()).map { content.getJSONObject(it) }
            .filter { it.optString("type") == "text" }.joinToString("\n") { it.optString("text") }
            .trim().take(3000).takeIf { hasPrice(it) }
    }

    private suspend fun post(id: Int?, method: String, params: JSONObject): JSONObject {
        currentCoroutineContext().ensureActive()
        val url = URL(endpoint)
        require(url.protocol == "https" || (url.protocol == "http" && url.host in listOf("localhost", "127.0.0.1")))
        val conn = url.openConnection() as HttpURLConnection
        try {
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 3500
            conn.readTimeout = 8000
            conn.doOutput = true
            conn.requestMethod = "POST"
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Accept", "application/json, text/event-stream")
            session?.let { conn.setRequestProperty("Mcp-Session-Id", it) }
            val body = JSONObject().put("jsonrpc", "2.0").put("method", method).put("params", params)
            if (id != null) body.put("id", id)
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            check(conn.responseCode in 200..299)
            if (id == null) return JSONObject()
            if (id == 1) session = conn.getHeaderField("Mcp-Session-Id")
            val raw = conn.inputStream.bufferedReader().use { reader ->
                val buf = CharArray(65536)
                var size = 0
                while (size < buf.size) {
                    val count = reader.read(buf, size, buf.size - size)
                    if (count < 0) break
                    size += count
                    if (conn.contentType?.startsWith("text/event-stream") == true) {
                        val frame = String(buf, 0, size).lineSequence().filter { it.startsWith("data:") }
                            .mapNotNull { runCatching { JSONObject(it.drop(5)) }.getOrNull() }
                            .firstOrNull { it.optInt("id", -1) == id }
                        if (frame != null) return frame.getJSONObject("result")
                    }
                }
                String(buf, 0, size)
            }
            val reply = JSONObject(raw)
            check(reply.getInt("id") == id)
            return reply.getJSONObject("result")
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        fun hasPrice(text: String) =
            Regex("""(?i)(?:[¥￥$]|价格|price|CNY)["'\s:：]*\d|\d(?:\.\d+)?\s*元""").containsMatchIn(text)

        fun allowed(tool: JSONObject): Boolean {
            val annotations = tool.optJSONObject("annotations") ?: return false
            val schema = tool.optJSONObject("inputSchema") ?: return false
            return tool.optString("name") in setOf("search_products", "product_search") &&
                annotations.optBoolean("readOnlyHint") && !annotations.optBoolean("destructiveHint") &&
                schema.optJSONObject("properties")?.optJSONObject("query")?.optString("type") == "string"
        }
    }
}
