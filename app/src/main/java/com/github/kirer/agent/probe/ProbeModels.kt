package com.github.kirer.agent.probe

enum class ProbeStatus {
    PASS,
    FAIL,
    BLOCKED,
    UNVERIFIED,
}

data class DeviceInfo(
    val manufacturer: String,
    val model: String,
    val device: String,
    val androidRelease: String,
    val sdkInt: Int,
    val buildIncremental: String,
)

data class CapabilityProbeResult(
    val id: String,
    val title: String,
    val status: ProbeStatus,
    val detail: String,
    val evidence: String? = null,
)

data class CapabilityReport(
    val generatedAt: String,
    val device: DeviceInfo,
    val results: List<CapabilityProbeResult>,
)

data class AccessibilitySnapshot(
    val serviceConnected: Boolean,
    val rootAvailable: Boolean,
    val nodeCount: Int = 0,
    val clickableCount: Int = 0,
    val packageName: String? = null,
    val expectedTextFound: Boolean? = null,
    val error: String? = null,
)

data class NotificationSummary(
    val listenerConnected: Boolean,
    val totalNotifications: Int = 0,
    val totalActions: Int = 0,
    val remoteInputActions: Int = 0,
    val error: String? = null,
)

data class SurfaceProbeResult(
    val mode: String,
    val status: ProbeStatus,
    val detail: String,
    val timestamp: String,
)
