package com.github.kirer.agent.policy

import com.github.kirer.agent.data.local.ActionExecutionEntity
import com.github.kirer.agent.data.settings.SecretCipher
import com.github.kirer.agent.orchestrator.SlashCommand
import com.github.kirer.agent.orchestrator.SlashCommandParser
import org.json.JSONObject

private const val PREFIX = "reply:v1:"

internal fun replyHistory(text: String) =
    if (SlashCommandParser.parse(text) == SlashCommand.REPLY) "请求通知回复" else text

internal fun encodeReply(
    fields: Map<String, String>,
    encrypt: (String) -> String = SecretCipher::encrypt,
): String? = encrypt(JSONObject(fields).toString()).takeIf { it.isNotBlank() }?.let { PREFIX + it }

internal fun decodeReply(
    stored: String,
    decrypt: (String) -> String = SecretCipher::decrypt,
): Map<String, String>? {
    if (!stored.startsWith(PREFIX)) return null
    return runCatching {
        val json = JSONObject(decrypt(stored.removePrefix(PREFIX)))
        json.keys().asSequence().associateWith { json.getString(it) }
    }.getOrNull()?.takeIf { fields ->
        listOf("notificationTitle", "replyText", "notificationKey").all { !fields[it].isNullOrBlank() }
    }
}

internal fun ActionExecutionEntity.clearReply(): ActionExecutionEntity =
    if (actionType == PolicyEngine.ACTION_NOTIFICATION_REPLY) copy(canonicalFieldsJson = "{}", notificationKey = null)
    else this
