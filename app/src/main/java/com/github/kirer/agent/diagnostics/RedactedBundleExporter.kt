package com.github.kirer.agent.diagnostics

import android.content.Context
import android.os.Build
import com.github.kirer.agent.BuildConfig
import com.github.kirer.agent.data.AgentRepository
import com.github.kirer.agent.probe.CapabilityProbeStore
import org.json.JSONObject
import java.io.File
import java.time.Instant

data class ExportResult(
    val path: String,
    val fileName: String,
    val bytes: Long,
)

object RedactedBundleExporter {
    suspend fun export(context: Context, repository: AgentRepository): ExportResult {
        val tasks = repository.getTasks()
        val statuses = tasks.groupingBy { it.status.name }.eachCount()
        val capability = CapabilityProbeStore.loadReport(context)?.results
            ?.associate { it.id to it.status.name }
            .orEmpty()
        val json = JSONObject()
            .put("generatedAt", Instant.now().toString())
            .put("appName", "Agent")
            .put("package", context.packageName)
            .put("versionName", BuildConfig.VERSION_NAME)
            .put(
                "device",
                JSONObject()
                    .put("manufacturer", Build.MANUFACTURER)
                    .put("model", Build.MODEL)
                    .put("androidRelease", Build.VERSION.RELEASE)
                    .put("sdkInt", Build.VERSION.SDK_INT),
            )
            .put(
                "counts",
                JSONObject()
                    .put("sessionItems", repository.countSessionItems())
                    .put("tasks", tasks.size)
                    .put("modelCalls", repository.countModelCalls())
                    .put("actions", repository.countActions())
                    .put("memories", repository.getMemories().size)
                    .put("jobTraces", repository.countJobTraces())
                    .put("skills", repository.countSkills()),
            )
            .put("taskStatuses", JSONObject(statuses.toMap()))
            .put("capabilitySummary", JSONObject(capability))
            .put("virtualDisplayDecision", "used in production for search tasks; strict flags on API 35+ with ADD_TRUSTED_DISPLAY, otherwise compatibility flags without focus isolation")
            .put("redaction", "counts and status summaries only; no message text, reply text, tokens or credentials")
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val file = File(dir, "agent-diagnostics-latest.json")
        file.writeText(json.toString(2), Charsets.UTF_8)
        return ExportResult(path = file.absolutePath, fileName = file.name, bytes = file.length())
    }
}
