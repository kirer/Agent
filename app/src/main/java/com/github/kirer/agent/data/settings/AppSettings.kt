package com.github.kirer.agent.data.settings

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal enum class AppRule(val label: String) {
    DENY("不碰"), CONFIRM("每步确认"), NORMAL("照常")
}

internal data class AppRules(
    val customDenied: Set<String> = emptySet(),
    val confirmEach: Set<String> = emptySet(),
    val allowProtected: Set<String> = emptySet(),
) {
    fun rule(pkg: String) = when (pkg) {
        in customDenied -> AppRule.DENY
        in confirmEach -> AppRule.CONFIRM
        else -> AppRule.NORMAL
    }

    fun withRule(pkg: String, rule: AppRule) = copy(
        customDenied = if (rule == AppRule.DENY) customDenied + pkg else customDenied - pkg,
        confirmEach = if (rule == AppRule.CONFIRM) confirmEach + pkg else confirmEach - pkg,
    )
}

internal data class ChatTextSize(val value: Int = BASE) {
    init { require(value in RANGE) }

    companion object {
        const val BASE = 16
        val RANGE = 8..32
    }
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

data class ModelProviderConfig(
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    val visionEnabled: Boolean,
    val useRealProvider: Boolean,
    val allowDevHttp: Boolean = false,
)

data class McpServerConfig(
    val id: String,
    val name: String,
    val url: String,
    val enabled: Boolean,
    val writable: Boolean = false,
)

class AppSettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    init {
        if (!prefs.getBoolean("migrated_hy41", false)) {
            val edit = prefs.edit()
            if (prefs.getString(KEY_BASE_URL, DEFAULT_BASE_URL)?.trimEnd('/') in
                setOf(DEFAULT_BASE_URL, DEFAULT_BASE_URL.removeSuffix("/v1")) &&
                prefs.getString(KEY_MODEL, null) == "auto/hy4flash-free") {
                edit.putString(KEY_MODEL, DEFAULT_MODEL)
            }
            edit.putBoolean("migrated_hy41", true).apply()
        }
    }

    private val _chatTextSize = MutableStateFlow(
        ChatTextSize(prefs.getInt(KEY_CHAT_SIZE, ChatTextSize.BASE).takeIf { it in ChatTextSize.RANGE } ?: ChatTextSize.BASE)
    )
    internal val chatTextSize: StateFlow<ChatTextSize> = _chatTextSize

    private val _themeMode = MutableStateFlow(readThemeMode())
    val themeMode: StateFlow<ThemeMode> = _themeMode

    /** Master switch for automatic preference memory: gates both extraction and recall. */
    var autoRecall: Boolean
        get() = prefs.getBoolean("auto_recall", false)
        set(value) { prefs.edit().putBoolean("auto_recall", value).apply() }

    /** Separate switch for using automatic preferences in replies; off by default, independent of extraction. */
    var autoRecallUse: Boolean
        get() = prefs.getBoolean("auto_recall_use", true)
        set(value) { prefs.edit().putBoolean("auto_recall_use", value).apply() }

    var allowedApps: Set<String>
        get() = prefs.getStringSet("allowed_apps", emptySet()).orEmpty().toSet()
        set(value) { prefs.edit().putStringSet("allowed_apps", value).apply() }

    internal var appRules: AppRules
        get() = synchronized(prefs) {
            AppRules(
                prefs.getStringSet("custom_denied", null).orEmpty().toSet(),
                prefs.getStringSet("confirm_each", null).orEmpty().toSet(),
                prefs.getStringSet("allow_protected", null).orEmpty().toSet(),
            )
        }
        set(value) = synchronized(prefs) {
            prefs.edit()
                .putStringSet("custom_denied", value.customDenied)
                .putStringSet("confirm_each", value.confirmEach)
                .putStringSet("allow_protected", value.allowProtected)
                .apply()
        }

    var dailyTokens: Int
        get() = prefs.getInt("daily_tokens", 100000)
        set(value) { prefs.edit().putInt("daily_tokens", value.coerceIn(1000, 10000000)).apply() }

    internal fun setChatTextSize(size: ChatTextSize) {
        prefs.edit().putInt(KEY_CHAT_SIZE, size.value).apply()
        _chatTextSize.value = size
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME, mode.name).apply()
        _themeMode.value = mode
    }

    fun modelConfig(): ModelProviderConfig {
        val storedKey = prefs.getString(KEY_API_KEY, null)
        val address = prefs.getString(KEY_BASE_URL, null) ?: DEFAULT_BASE_URL
        return ModelProviderConfig(
            baseUrl = address,
            allowDevHttp = prefs.getString(KEY_DEV_HTTP_ADDRESS, null) == address,
            apiKey = if (storedKey == null) "" else SecretCipher.decrypt(storedKey),
            model = prefs.getString(KEY_MODEL, null) ?: DEFAULT_MODEL,
            visionEnabled = prefs.getBoolean(KEY_VISION, false),
            useRealProvider = prefs.getBoolean(KEY_USE_REAL, true),
        )
    }

    fun saveModelConfig(config: ModelProviderConfig) {
        prefs.edit()
            .putString(KEY_BASE_URL, config.baseUrl.trim())
            .putString(KEY_DEV_HTTP_ADDRESS, config.baseUrl.trim().takeIf { config.allowDevHttp })
            .putString(KEY_API_KEY, SecretCipher.encrypt(config.apiKey))
            .putString(KEY_MODEL, config.model.trim())
            .putBoolean(KEY_VISION, config.visionEnabled)
            .putBoolean(KEY_USE_REAL, config.useRealProvider)
            .apply()
    }

    fun mcpServers(): List<McpServerConfig> {
        val raw = prefs.getString(KEY_MCP_SERVERS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.getJSONObject(index)
                    add(
                        McpServerConfig(
                            id = item.optString("id"),
                            name = item.optString("name"),
                            url = item.optString("url"),
                            enabled = item.optBoolean("enabled", true),
                                writable = item.optBoolean("writable"),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveMcpServers(servers: List<McpServerConfig>) {
        val array = JSONArray()
        servers.forEach { server ->
            array.put(
                JSONObject()
                    .put("id", server.id)
                    .put("name", server.name)
                    .put("url", server.url)
                    .put("enabled", server.enabled)
                    .put("writable", server.writable),
            )
        }
        prefs.edit().putString(KEY_MCP_SERVERS, array.toString()).apply()
    }

    private fun readThemeMode(): ThemeMode {
        val value = prefs.getString(KEY_THEME, null) ?: return ThemeMode.SYSTEM
        return runCatching { ThemeMode.valueOf(value) }.getOrDefault(ThemeMode.SYSTEM)
    }

    companion object {
        private const val KEY_DEV_HTTP_ADDRESS = "dev_http_address"
        const val DEFAULT_BASE_URL = "https://192.168.1.71:3425/v1"
        const val DEFAULT_MODEL = "auto/hy4.1-flash"
        private const val PREFS_NAME = "agent_settings"
        private const val KEY_CHAT_SIZE = "chat_text_size"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_BASE_URL = "provider_base_url"
        private const val KEY_API_KEY = "provider_api_key"
        private const val KEY_MODEL = "provider_model"
        private const val KEY_VISION = "provider_vision"
        private const val KEY_USE_REAL = "provider_use_real"
        private const val KEY_MCP_SERVERS = "mcp_servers"
    }
}

object SecretCipher {
    private const val ALIAS = "agent_provider_api_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            Base64.encodeToString(iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(encrypted, Base64.NO_WRAP)
        }.getOrDefault("")
    }

    fun decrypt(encoded: String): String {
        if (encoded.isEmpty()) return ""
        return runCatching {
            val parts = encoded.split(":", limit = 2)
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val encrypted = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        }.getOrDefault("")
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }
}
