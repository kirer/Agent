package com.github.kirer.agent.model

import com.github.kirer.agent.BuildConfig
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

object ModelCatalog {
    private val devHosts = setOf("192.168.1.71", "192.168.124.40", "127.0.0.1", "localhost")

    fun base(value: String, allowDevHttp: Boolean = false): String? = runCatching {
        val raw = value.trim().trimEnd('/')
        val uri = URI(raw)
        require(uri.scheme == "https" ||
            (BuildConfig.DEBUG && allowDevHttp && uri.scheme == "http" && uri.host in devHosts))
        require(!uri.host.isNullOrBlank() && uri.userInfo == null &&
            uri.rawQuery == null && uri.rawFragment == null && uri.port in -1..65535 && uri.port != 0)
        if (uri.path.isEmpty()) "$raw/v1" else raw.removeSuffix("/chat/completions")
    }.getOrNull()

    fun valid(id: String) = id.length in 1..256 && id.none { it.isWhitespace() || it.isISOControl() }

    fun ids(raw: String): List<String> {
        val data = JSONObject(raw).getJSONArray("data")
        return (0 until data.length()).mapNotNull {
            (data.optJSONObject(it)?.opt("id") as? String)?.takeIf(::valid)
        }.distinct().sorted()
    }

    suspend fun fetch(base: String, key: String, allowDevHttp: Boolean = false): List<String> = withContext(Dispatchers.IO) {
        require(ModelCatalog.base(base, allowDevHttp) != null) { "请使用 HTTPS 模型地址" }
        val connection = URL("$base/models").openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 6000
            connection.readTimeout = 10000
            connection.instanceFollowRedirects = false
            if (key.isNotBlank()) connection.setRequestProperty("Authorization", "Bearer $key")
            val status = connection.responseCode
            if (status !in 200..299) throw IllegalStateException("HTTP $status")
            val raw = connection.inputStream.bufferedReader().use { reader ->
                val buffer = CharArray(8192)
                buildString {
                    while (true) {
                        val count = reader.read(buffer)
                        if (count < 0) break
                        require(length + count <= 2_000_000)
                        append(buffer, 0, count)
                    }
                }
            }
            ids(raw)
        } finally { connection.disconnect() }
    }
}
