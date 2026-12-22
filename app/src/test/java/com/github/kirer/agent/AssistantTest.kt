package com.github.kirer.agent

import com.github.kirer.agent.orchestrator.*
import com.github.kirer.agent.runtime.McpClient
import org.json.JSONObject
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class AssistantTest {
    @Test fun requiresKnownReadOnlyToolAndInput() {
        val tool = JSONObject("""{"name":"search_products","inputSchema":{"properties":{"query":{"type":"string"}}},"annotations":{"readOnlyHint":true}}""")
        assertTrue(McpClient.allowed(tool))
        assertFalse(McpClient.allowed(tool.put("name", "purchase")))
        tool.put("name", "product_search")
        tool.getJSONObject("annotations").put("destructiveHint", true)
        assertFalse(McpClient.allowed(tool))
    }

    @Test fun productSearchUsesInitializedSession() {
        val server = ServerSocket(0, 4, java.net.InetAddress.getByName("127.0.0.1"))
        val worker = thread(isDaemon = true) {
            repeat(4) {
                server.accept().use { socket ->
                    val input = socket.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                    val headers = generateSequence { input.readLine() }.takeWhile { it.isNotEmpty() }.toList()
                    val length = headers.first { it.startsWith("content-length:", true) }.substringAfter(":").trim().toInt()
                    val body = JSONObject(String(ByteArray(length) { input.read().toByte() }, Charsets.UTF_8))
                    val result = when (body.getString("method")) {
                        "initialize" -> {
                            "{}"
                        }
                        "notifications/initialized" -> {
                            "{}"
                        }
                        "tools/list" -> """{"tools":[{"name":"product_search","inputSchema":{"properties":{"query":{"type":"string"}}},"annotations":{"readOnlyHint":true}}]}"""
                        "tools/call" -> {
                            check(headers.any { it.equals("Mcp-Session-Id: test", true) })
                            check(body.getJSONObject("params").getJSONObject("arguments").getString("query") == "咖啡机")
                            """{"content":[{"type":"text","text":"咖啡机 ¥299"}]}"""
                        }
                        else -> error("Unexpected request")
                    }
                    val bytes = JSONObject().put("id", body.optInt("id")).put("result", JSONObject(result)).toString().toByteArray()
                    socket.getOutputStream().apply {
                        write("HTTP/1.1 200 OK\r\nMcp-Session-Id: test\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        write(bytes)
                        flush()
                    }
                }
            }
        }
        try {
            val client = McpClient("http://127.0.0.1:${server.localPort}")
            assertEquals("咖啡机 ¥299", runBlocking { client.call(client.discover().single(), JSONObject().put("query", "咖啡机")) })
        } finally {
            server.close()
            worker.join(1000)
        }
    }
}
