package com.github.kirer.agent.adapter

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

data class RuleLocator(
    val by: String,
    val value: String,
)

data class AdapterRuleBundle(
    val id: String,
    val packageName: String,
    val minVersionCode: Int,
    val maxVersionCode: Int,
    val pageFingerprint: List<String>,
    val locators: List<RuleLocator>,
    val textPatterns: List<String>,
    val signature: String,
)

sealed interface RuleBundleResult {
    data class Valid(val bundle: AdapterRuleBundle) : RuleBundleResult
    data class Invalid(val reason: String) : RuleBundleResult
}

object RuleBundleCodec {
    fun canonicalContent(bundle: AdapterRuleBundle): String {
        val locators = bundle.locators.joinToString("\u001f") { "${it.by}=${it.value}" }
        return listOf(
            bundle.id,
            bundle.packageName,
            bundle.minVersionCode.toString(),
            bundle.maxVersionCode.toString(),
            bundle.pageFingerprint.joinToString("\u001f"),
            locators,
            bundle.textPatterns.joinToString("\u001f"),
        ).joinToString("\n")
    }

    fun digest(bundle: AdapterRuleBundle): String {
        return MessageDigest.getInstance("SHA-256")
            .digest(canonicalContent(bundle).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    fun withSignature(bundle: AdapterRuleBundle): AdapterRuleBundle {
        return bundle.copy(signature = digest(bundle.copy(signature = "")))
    }

    fun toJson(bundle: AdapterRuleBundle): String {
        return JSONObject()
            .put("id", bundle.id)
            .put("packageName", bundle.packageName)
            .put("minVersionCode", bundle.minVersionCode)
            .put("maxVersionCode", bundle.maxVersionCode)
            .put("pageFingerprint", JSONArray(bundle.pageFingerprint))
            .put("locators", JSONArray().apply {
                bundle.locators.forEach { put(JSONObject().put("by", it.by).put("value", it.value)) }
            })
            .put("textPatterns", JSONArray(bundle.textPatterns))
            .put("signature", bundle.signature)
            .toString()
    }

    fun parse(raw: String): RuleBundleResult {
        return runCatching {
            val json = JSONObject(raw)
            val id = json.optString("id")
            val packageName = json.optString("packageName")
            val minVersion = json.optInt("minVersionCode", -1)
            val maxVersion = json.optInt("maxVersionCode", -1)
            if (id.isBlank() || packageName.isBlank() || minVersion < 0 || maxVersion < minVersion) {
                return RuleBundleResult.Invalid("缺少必填字段或版本范围无效")
            }
            val fingerprints = json.optJSONArray("pageFingerprint")?.toStringList().orEmpty()
            val locatorsJson = json.optJSONArray("locators") ?: JSONArray()
            val locators = buildList {
                for (index in 0 until locatorsJson.length()) {
                    val item = locatorsJson.getJSONObject(index)
                    add(RuleLocator(item.optString("by"), item.optString("value")))
                }
            }
            if (fingerprints.isEmpty() || locators.isEmpty()) {
                return RuleBundleResult.Invalid("页面指纹或定位器为空")
            }
            val bundle = AdapterRuleBundle(
                id = id,
                packageName = packageName,
                minVersionCode = minVersion,
                maxVersionCode = maxVersion,
                pageFingerprint = fingerprints,
                locators = locators,
                textPatterns = json.optJSONArray("textPatterns")?.toStringList().orEmpty(),
                signature = json.optString("signature"),
            )
            if (bundle.signature != digest(bundle)) {
                return RuleBundleResult.Invalid("规则包签名摘要不匹配")
            }
            RuleBundleResult.Valid(bundle)
        }.getOrElse { error ->
            RuleBundleResult.Invalid("规则包不是合法 JSON: ${error.message}")
        }
    }

    private fun JSONArray.toStringList(): List<String> = buildList {
        for (index in 0 until length()) add(getString(index))
    }
}

class RuleBundleHotLoader {
    var current: AdapterRuleBundle? = null
        private set

    private var staged: AdapterRuleBundle? = null

    fun stage(raw: String, installedVersionCode: Int): RuleBundleResult {
        return when (val parsed = RuleBundleCodec.parse(raw)) {
            is RuleBundleResult.Invalid -> parsed
            is RuleBundleResult.Valid -> {
                if (installedVersionCode !in parsed.bundle.minVersionCode..parsed.bundle.maxVersionCode) {
                    RuleBundleResult.Invalid("已安装版本 $installedVersionCode 不在规则包范围")
                } else {
                    staged = parsed.bundle
                    parsed
                }
            }
        }
    }

    fun commit(): Boolean {
        val candidate = staged ?: return false
        current = candidate
        staged = null
        return true
    }

    fun rollback() {
        staged = null
    }

    fun resolve(packageName: String, versionCode: Int): RuleBundleResult? {
        val bundle = current ?: return null
        if (bundle.packageName != packageName) return null
        if (versionCode !in bundle.minVersionCode..bundle.maxVersionCode) {
            return RuleBundleResult.Invalid("规则包版本范围不匹配")
        }
        return RuleBundleResult.Valid(bundle)
    }
}
