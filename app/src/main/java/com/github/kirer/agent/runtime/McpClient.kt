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

data class Capability(val id: String, val endpoint: String, val name: String, val schema: JSONObject, val write: Boolean = false) {
    val identity get() = digest("$endpoint|$name|$write")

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
        return "$id ${if (write) "WRITE" else "LOOKUP"} $name " + fields.keys().asSequence().joinToString { k ->
            k + ":" + fields.getJSONObject(k).optString("type") +
                if ((0 until required.length()).any { required.getString(it) == k }) "!" else ""
        }
    }
}

class McpClient(private val endpoint: String, private val writable: Boolean = false) {
    private var session: String? = null
    private var sequence = 2
    private val discovered = mutableSetOf<String>()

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
                if (!allowed(tool, writable)) continue
                val name = tool.getString("name")
                result += Capability(digest(endpoint + "|" + tool).take(16), endpoint, name, tool.getJSONObject("inputSchema"), name in writes)
            }
            cursor = page.optString("nextCursor", "")
            if (cursor.isEmpty()) break
        }
        return result.distinctBy { it.name }.take(24).also { list -> discovered.addAll(list.map { it.id }) }
    }

    suspend fun call(tool: Capability, args: JSONObject): String? {
        require(!tool.write && tool.name !in writes)
        return invokeTool(tool, args)
    }

    suspend fun write(tool: Capability, args: JSONObject, claim: suspend () -> Boolean): String? {
        require(writable && tool.write && tool.name in writes && tool.id in discovered && tool.accepts(args))
        check(claim())
        return invokeTool(tool, args)
    }

    private suspend fun invokeTool(tool: Capability, args: JSONObject): String? {
        require(tool.endpoint == endpoint && tool.id in discovered && tool.accepts(args))
        val result = post(sequence++, "tools/call", JSONObject().put("name", tool.name).put("arguments", args))
        if (result.optBoolean("isError")) return null
        if (tool.write) {
            val receipt = result.optJSONObject("structuredContent") ?: return null
            if (receipt.optBoolean("success") != true) return null
            return receipt.optString("id").takeIf { it.matches(Regex("[a-zA-Z0-9._-]{1,90}")) && it != "null" }
        }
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
            val bytes = body.toString().toByteArray()
            conn.setFixedLengthStreamingMode(bytes.size)
            conn.outputStream.use { it.write(bytes) }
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
        private val writes = setOf("create_note", "append_note", "update_note", "create_task",
            "add_todo", "create_todo", "update_task", "complete_task", "create_event", "update_event")

        fun allowed(tool: JSONObject, writable: Boolean = false): Boolean {
            val annotations = tool.optJSONObject("annotations") ?: return false
            val schema = tool.optJSONObject("inputSchema") ?: return false
            val fields = schema.optJSONObject("properties") ?: JSONObject()
            val name = tool.optString("name")
            if (annotations.optBoolean("destructiveHint")) return false
            if (name in writes) {
                if (!writable || annotations.opt("readOnlyHint") != false || fields.length() == 0) return false
            } else if (annotations.opt("readOnlyHint") != true ||
                Regex("(?i)exec|buy|purchase|shell|payment|delete|upload|password|token|command|transfer|send|write|update|create|append|remove").containsMatchIn(name)) return false
            return name.matches(Regex("[a-zA-Z0-9_.-]{1,64}")) &&
                schema.optString("type", "object") == "object" && fields.length() <= 16 &&
                fields.keys().asSequence().all { key ->
                    key.matches(Regex("[a-zA-Z0-9_-]{1,48}")) &&
                        !Regex("(?i)recipient|attendee|invite|password|credential|token|webhook|callback|notify|share").containsMatchIn(key) &&
                        fields.optJSONObject(key)?.optString("type") in setOf("string", "boolean", "integer", "number")
                }
        }
    }
}
