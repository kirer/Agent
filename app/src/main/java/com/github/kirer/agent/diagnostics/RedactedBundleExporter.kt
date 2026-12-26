package com.github.kirer.agent.diagnostics

import android.content.Context
import android.os.Build
import com.github.kirer.agent.BuildConfig
import com.github.kirer.agent.data.AgentRepository
import com.github.kirer.agent.probe.CapabilityProbeStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.time.Instant

sealed interface ExportResult {
    data class Success(val fileName: String, val bytes: Long) : ExportResult
    data class Failure(val reason: String) : ExportResult
}

object RedactedBundleExporter {
    internal const val REDACTION_NOTICE =
        "包含精确导出时间、应用名称、包名、应用版本、设备厂商和型号、Android 版本及 API 级别，" +
            "以及计数、任务状态、能力状态和虚拟屏策略。不含消息正文、回复文本、token 或凭据。"

    suspend fun export(context: Context, repository: AgentRepository): ExportResult =
        writeBundle({ context.filesDir }) { buildReport(context, repository) }

    internal suspend fun writeBundle(root: () -> File, report: suspend () -> String): ExportResult =
        withContext(Dispatchers.IO) {
            try {
                val dir = File(root(), "exports")
                if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) {
                    return@withContext ExportResult.Failure("无法创建诊断导出目录，请检查存储空间后重试。")
                }
                val target = File(dir, "agent-diagnostics-latest.json")
                val bytes = report().toByteArray(Charsets.UTF_8)
                val temp = File.createTempFile("diagnostics-", ".tmp", dir)
                try {
                    temp.outputStream().use { stream ->
                        stream.write(bytes)
                        stream.fd.sync()
                    }
                    if (!temp.renameTo(target)) throw IOException()
                    ExportResult.Success(target.name, bytes.size.toLong())
                } finally {
                    temp.delete()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: IOException) {
                ExportResult.Failure("无法写入诊断文件，请检查存储空间后重试。")
            } catch (_: Exception) {
                ExportResult.Failure("无法生成诊断文件，请稍后重试。")
            }
        }

    private suspend fun buildReport(context: Context, repository: AgentRepository): String {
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
            .put("redaction", REDACTION_NOTICE)
        return json.toString(2)
    }
}
