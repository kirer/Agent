package com.github.kirer.agent.probe

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object CapabilityProbeStore {
    const val REPORT_FILE = "capability-report.json"
    const val SURFACE_FILE = "capability-surface.json"

    fun saveReport(context: Context, report: CapabilityReport) {
        val json = JSONObject()
            .put("generatedAt", report.generatedAt)
            .put(
                "device",
                JSONObject()
                    .put("manufacturer", report.device.manufacturer)
                    .put("model", report.device.model)
                    .put("device", report.device.device)
                    .put("androidRelease", report.device.androidRelease)
                    .put("sdkInt", report.device.sdkInt)
                    .put("buildIncremental", report.device.buildIncremental),
            )
            .put(
                "results",
                JSONArray().apply {
                    report.results.forEach { result ->
                        put(
                            JSONObject()
                                .put("id", result.id)
                                .put("title", result.title)
                                .put("status", result.status.name)
                                .put("detail", result.detail)
                                .put("evidence", result.evidence ?: JSONObject.NULL),
                        )
                    }
                },
            )
        file(context, REPORT_FILE).writeText(json.toString(2), Charsets.UTF_8)
    }

    fun loadReport(context: Context): CapabilityReport? {
        val file = file(context, REPORT_FILE)
        if (!file.isFile) return null
        return runCatching {
            val json = JSONObject(file.readText(Charsets.UTF_8))
            val device = json.getJSONObject("device")
            val resultsJson = json.getJSONArray("results")
            val results = buildList {
                for (index in 0 until resultsJson.length()) {
                    val item = resultsJson.getJSONObject(index)
                    add(
                        CapabilityProbeResult(
                            id = item.getString("id"),
                            title = item.getString("title"),
                            status = ProbeStatus.valueOf(item.getString("status")),
                            detail = item.getString("detail"),
                            evidence = item.optString("evidence").takeIf { it.isNotBlank() && it != "null" },
                        ),
                    )
                }
            }
            CapabilityReport(
                generatedAt = json.getString("generatedAt"),
                device = DeviceInfo(
                    manufacturer = device.getString("manufacturer"),
                    model = device.getString("model"),
                    device = device.getString("device"),
                    androidRelease = device.getString("androidRelease"),
                    sdkInt = device.getInt("sdkInt"),
                    buildIncremental = device.getString("buildIncremental"),
                ),
                results = results,
            )
        }.getOrNull()
    }

    fun saveSurface(context: Context, result: SurfaceProbeResult) {
        val json = JSONObject()
            .put("mode", result.mode)
            .put("status", result.status.name)
            .put("detail", result.detail)
            .put("timestamp", result.timestamp)
        file(context, SURFACE_FILE).writeText(json.toString(2), Charsets.UTF_8)
    }

    fun loadSurface(context: Context): SurfaceProbeResult? {
        val file = file(context, SURFACE_FILE)
        if (!file.isFile) return null
        return runCatching {
            val json = JSONObject(file.readText(Charsets.UTF_8))
            SurfaceProbeResult(
                mode = json.getString("mode"),
                status = ProbeStatus.valueOf(json.getString("status")),
                detail = json.getString("detail"),
                timestamp = json.getString("timestamp"),
            )
        }.getOrNull()
    }

    private fun file(context: Context, name: String): File = File(context.filesDir, name)
}

object ProbeClickTarget {
    val hits = java.util.concurrent.atomic.AtomicInteger(0)
}
