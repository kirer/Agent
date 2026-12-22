package com.github.kirer.agent.data

import com.github.kirer.agent.domain.TaskStatus
import org.json.JSONArray
import org.json.JSONObject

data class TaskCardPayload(
    val title: String,
    val status: TaskStatus,
    val summary: String,
    val canContinue: Boolean,
    val child: Boolean = false,
)

data class ControlCardPayload(
    val kind: String,
    val title: String,
    val lines: List<String>,
    val approvalId: String? = null,
    val reconcileId: String? = null,
    val packageName: String? = null,
    val options: List<SelectionOption> = emptyList(),
    val skillId: String? = null,
    val skillVersion: Int? = null,
)

data class SelectionOption(val label: String, val jobId: String)

object SessionPayloads {
    fun message(text: String): String = JSONObject().put("text", text).toString()

    fun taskCard(
        title: String,
        status: TaskStatus,
        summary: String?,
        canContinue: Boolean,
        child: Boolean = false,
    ): String = JSONObject()
        .put("title", title)
        .put("status", status.name)
        .put("summary", summary ?: "")
        .put("canContinue", canContinue)
        .put("child", child)
        .toString()

    fun controlCard(
        kind: String,
        title: String,
        lines: List<String>,
        approvalId: String? = null,
        reconcileId: String? = null,
        packageName: String? = null,
        options: List<SelectionOption>? = null,
        skillId: String? = null,
        skillVersion: Int? = null,
    ): String = JSONObject()
        .put("kind", kind)
        .put("title", title)
        .put("lines", JSONArray(lines))
        .apply {
            if (approvalId != null) put("approvalId", approvalId)
            if (reconcileId != null) put("reconcileId", reconcileId)
            if (packageName != null) put("packageName", packageName)
            if (options != null) put(
                "options",
                JSONArray().apply {
                    options.forEach { option ->
                        put(JSONObject().put("label", option.label).put("jobId", option.jobId))
                    }
                },
            )
            if (skillId != null) put("skillId", skillId)
            if (skillVersion != null) put("skillVersion", skillVersion)
        }
        .toString()

    fun parseText(payloadJson: String): String {
        return runCatching { JSONObject(payloadJson).optString("text") }.getOrDefault("")
    }

    fun parseTaskCard(payloadJson: String): TaskCardPayload? {
        return runCatching {
            val json = JSONObject(payloadJson)
            TaskCardPayload(
                title = json.getString("title"),
                status = TaskStatus.valueOf(json.getString("status")),
                summary = json.optString("summary"),
                canContinue = json.optBoolean("canContinue"),
                child = json.optBoolean("child"),
            )
        }.getOrNull()
    }

    fun parseControlCard(payloadJson: String): ControlCardPayload? {
        return runCatching {
            val json = JSONObject(payloadJson)
            val array = json.optJSONArray("lines") ?: JSONArray()
            ControlCardPayload(
                kind = json.optString("kind"),
                title = json.getString("title"),
                lines = buildList {
                    for (index in 0 until array.length()) add(array.getString(index))
                },
                approvalId = json.optString("approvalId").takeIf { it.isNotBlank() },
                reconcileId = json.optString("reconcileId").takeIf { it.isNotBlank() },
                packageName = json.optString("packageName").takeIf { it.isNotBlank() },
                options = json.optJSONArray("options")?.let { array ->
                    buildList {
                        for (index in 0 until array.length()) {
                            val item = array.getJSONObject(index)
                            add(SelectionOption(item.optString("label"), item.optString("jobId")))
                        }
                    }
                }.orEmpty(),
                skillId = json.optString("skillId").takeIf { it.isNotBlank() },
                skillVersion = json.optInt("skillVersion", -1).takeIf { it >= 0 },
            )
        }.getOrNull()
    }
}
