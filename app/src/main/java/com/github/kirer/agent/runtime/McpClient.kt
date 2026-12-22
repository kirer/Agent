package com.github.kirer.agent.runtime

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject
import org.json.JSONArray
import java.security.MessageDigest
import java.net.HttpURLConnection
import java.net.URL

fun digest(value: String): String = MessageDigest.getInstance("SHA-256")
    .digest(value.toByteArray()).joinToString("") { "%02x".format(it) }

data class Capability(val id: String, val endpoint: String, val name: String, val schema: JSONObject) {
    fun accepts(args: JSONObject): Boolean {
        val fields = schema.optJSONObject("properties") ?: JSONObject()
        val required = schema.optJSONArray("required") ?: JSONArray()
        if ((0 until required.length()).any { !args.has(required.getString(it)) }) return false
        return args.keys().asSequence().all { key ->
            val field = fields.optJSONObject(key) ?: return@all false
            val v = args.get(key)
            val choices = field.optJSONArray("enum")
            if (choices != null && (0 until choices.length()).none { choices.get(it) == v }) return@all false
            when (field.optString("type")) {
                "string" -> v is String && v.length in field.optInt("minLength", 1)..minOf(500, field.optInt("maxLength", 500)) &&
                    !Regex("""[\p{Cc}\p{Cf}]""").containsMatchIn(v)
                "integer", "number" -> v is Number && (field.getString("type") != "integer" || v is Int || v is Long) &&
                    v.toDouble() in field.optDouble("minimum", -1e12)..field.optDouble("maximum", 1e12)
                "boolean" -> v is Boolean
                else -> false
            }
        }
    }

    fun descriptor(): String {
        val fields = schema.optJSONObject("properties") ?: JSONObject()
        val required = schema.optJSONArray("required") ?: JSONArray()
        return "$id $name " + fields.keys().asSequence().joinToString { k ->
            k + ":" + fields.getJSONObject(k).optString("type") +
                if ((0 until required.length()).any { required.getString(it) == k }) "!" else ""
        }
    }
}

class McpClient(private val endpoint: String) {
    private var session: String? = null
    private var sequence = 2

    suspend fun discover(): List<Capability> {
        post(1, "initialize", JSONObject().put("protocolVersion", "2025-03-26")
            .put("capabilities", JSONObject())
            .put("clientInfo", JSONObject().put("name", "Agent").put("version", "1")))
        post(null, "notifications/initialized", JSONObject())
        val result = mutableListOf<Capability>()
        var cursor = ""
        for (pageIndex in 0 until 4) {
            val params = JSONObject()
            if (cursor.isNotEmpty()) params.put("cursor", cursor)
            val page = post(sequence++, "tools/list", params)
            val tools = page.getJSONArray("tools")
            for (i in 0 until tools.length()) {
                val tool = tools.getJSONObject(i)
                if (!allowed(tool)) continue
                val name = tool.getString("name")
                result += Capability(digest(endpoint + "|" + tool).take(16), endpoint, name, tool.getJSONObject("inputSchema"))
            }
            cursor = page.optString("nextCursor", "")
            if (cursor.isEmpty()) break
        }
        return result.distinctBy { it.name }.take(24)
    }

    suspend fun call(tool: Capability, args: JSONObject): String? {
        require(tool.endpoint == endpoint && tool.accepts(args))
        val result = post(sequence++, "tools/call", JSONObject().put("name", tool.name).put("arguments", args))
        if (result.optBoolean("isError")) return null
        val content = result.optJSONArray("content") ?: JSONArray()
        val text = result.optJSONObject("structuredContent")?.toString() ?:
            (0 until content.length()).map { content.getJSONObject(it) }
                .filter { it.optString("type") == "text" }.joinToString("\n") { it.optString("text") }
        return text.trim().take(3000).takeUnless { it.isBlank() || it in setOf("[]", "{}", "null") }
    }

    private suspend fun post(id: Int?, method: String, params: JSONObject): JSONObject {
        currentCoroutineContext().ensureActive()
        val url = URL(endpoint)
        require(url.userInfo == null && url.query == null && url.ref == null)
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
        fun allowed(tool: JSONObject): Boolean {
            val annotations = tool.optJSONObject("annotations") ?: return false
            val schema = tool.optJSONObject("inputSchema") ?: return false
            val fields = schema.optJSONObject("properties") ?: JSONObject()
            val name = tool.optString("name")
            return name.matches(Regex("[a-zA-Z0-9_.-]{1,64}")) &&
                !Regex("(?i)exec|buy|purchase|shell|payment|delete|upload|password|token|command|transfer|send|write|update|create").containsMatchIn(name) &&
                annotations.opt("readOnlyHint") == true && !annotations.optBoolean("destructiveHint") &&
                schema.optString("type", "object") == "object" && fields.length() <= 16 &&
                fields.keys().asSequence().all { key ->
                    key.matches(Regex("[a-zA-Z0-9_-]{1,48}")) &&
                        fields.optJSONObject(key)?.optString("type") in setOf("string", "boolean", "integer", "number")
                }
        }
    }
}
