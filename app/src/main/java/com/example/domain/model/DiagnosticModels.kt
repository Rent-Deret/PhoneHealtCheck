package com.example.domain.model

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light"),
}

enum class TempUnit(val symbol: String) {
    CELSIUS("°C"),
    FAHRENHEIT("°F"),
}

enum class DataSourceType(val label: String) {
    MEASURED("MEASURED"),
    CALCULATED("CALCULATED"),
    ESTIMATED("ESTIMATED"),
    MANUFACTURER_REPORTED("OEM REPORTED"),
    UNSUPPORTED("UNAVAILABLE"),
}

enum class Severity(val label: String, val weight: Int) {
    NORMAL("Normal", 0),
    INFORMATION("Info", 1),
    WARNING("Warning", 2),
    SERIOUS("Serious", 3),
    CRITICAL("Critical", 4),
}

enum class BatteryHealthRating(val label: String) {
    EXCELLENT("Excellent"),
    GOOD("Good"),
    FAIR("Fair"),
    POOR("Poor"),
    CRITICAL("Critical"),
    UNKNOWN("Unknown / Unsupported"),
}

enum class StorageCondition(val label: String) {
    HEALTHY("Healthy"),
    NORMAL("Normal"),
    WARNING("Warning"),
    CRITICAL("Critical"),
}

enum class ThermalCondition(val label: String) {
    NORMAL("Normal"),
    LIGHT("Light"),
    MODERATE("Moderate"),
    SEVERE("Severe"),
    CRITICAL("Critical"),
    EMERGENCY("Emergency"),
    SHUTDOWN("Shutdown Imminent"),
    UNKNOWN("Unavailable"),
}

data class DiagnosticFinding(
    val id: String,
    val component: String,
    val currentReading: String,
    val expectedCondition: String,
    val detectedIssue: String,
    val severity: Severity,
    val explanation: String,
    val recommendedAction: String,
    val sourceType: DataSourceType,
)

data class BatteryTelemetry(
    val percentage: Int,
    val statusCode: Int,
    val statusLabel: String,
    val isCharging: Boolean,
    val plugTypeLabel: String,
    val chargingTechLabel: String,
    val healthCode: Int,
    val osHealthLabel: String,
    val healthRating: BatteryHealthRating,
    val technology: String?,
    val voltageMv: Int?,
    val temperatureC: Float?,
    val currentNowMa: Int?,
    val currentAvgMa: Int?,
    val rawCurrentNow: Int?,
    val chargeCounterMah: Int?,
    val cycleCount: Int?,
    val estimatedDesignCapacityMah: Int?,
    val estimatedCapacitySource: DataSourceType,
    val estimatedDegradationPct: Float?,
    val estimatedPowerWatts: Float?,
    val estimatedTimeMinutes: Int?,
    val isTimeToFull: Boolean,
    val currentDirectionLabel: String,
    val isPresent: Boolean,
    val powerSaveMode: Boolean,
    val timestampMs: Long = System.currentTimeMillis(),
)

data class BatterySamplePoint(
    val timestampMs: Long,
    val currentMa: Float?,
    val voltageMv: Float?,
    val temperatureC: Float?,
    val percentage: Int,
    val isCharging: Boolean,
)

data class BatteryCalibrationAnalysis(
    val accuracyScore: Int,
    val consistencyLabel: String,
    val voltageExpectedRangeMv: String,
    val voltageStatus: String,
    val percentageJumpDetected: Boolean,
    val sensorConsistencyNote: String,
    val chargingBehaviorNote: String,
    val safeResetSteps: List<String>,
    val recommendations: List<String>,
)

data class StorageMetrics(
    val totalBytes: Long,
    val usedBytes: Long,
    val availableBytes: Long,
    val usagePercentage: Float,
    val appCacheBytes: Long,
    val appDataBytes: Long,
    val condition: StorageCondition,
    val hasUsageStatsAccess: Boolean,
    val lastUpdatedMs: Long = System.currentTimeMillis(),
)

data class StorageBenchmarkResult(
    val testSizeMb: Int,
    val writeSpeedMbPs: Float,
    val readSpeedMbPs: Float,
    val elapsedMs: Long,
    val timestampMs: Long = System.currentTimeMillis(),
)

data class ThermalZoneReading(
    val name: String,
    val temperatureC: Float,
    val source: DataSourceType,
)

data class ThermalTelemetry(
    val batteryTempC: Float?,
    val cpuTempC: Float?,
    val cpuTempSource: DataSourceType,
    val gpuTempC: Float?,
    val gpuTempSource: DataSourceType,
    val thermalStatusCode: Int,
    val thermalCondition: ThermalCondition,
    val thermalHeadroom: Float?,
    val isCharging: Boolean,
    val zones: List<ThermalZoneReading>,
    val timestampMs: Long = System.currentTimeMillis(),
)

data class DeviceSpecInfo(
    val manufacturer: String,
    val brand: String,
    val model: String,
    val product: String,
    val deviceCodename: String,
    val androidVersion: String,
    val sdkVersion: Int,
    val securityPatch: String,
    val kernelVersion: String,
    val buildNumber: String,
    val bootloader: String,
    val hardware: String,
    val socInfo: String,
    val cpuAbi: String,
    val cpuCoreCount: Int,
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val lowMemory: Boolean,
    val displayResolution: String,
    val refreshRateHz: Float,
    val supportedRefreshRates: List<Float>,
    val screenDensityDpi: Int,
    val batteryTechnology: String?,
    val sensorCount: Int,
    val networkStatus: String,
    val wifiSsidOrStatus: String,
    val hasFingerprint: Boolean,
    val hasCameraFront: Boolean,
    val hasCameraRear: Boolean,
    val hasFlash: Boolean,
    val hasMicrophone: Boolean,
    val hasNfc: Boolean,
    val hasBluetooth: Boolean,
    val hasGyroscope: Boolean,
    val hasBarometer: Boolean,
    val hasProximity: Boolean,
    val hasLightSensor: Boolean,
    val hasStepCounter: Boolean,
    val isEmulatorLikely: Boolean,
)

data class SensorSummary(
    val type: Int,
    val name: String,
    val vendor: String,
    val version: Int,
    val maxRange: Float,
    val resolution: Float,
    val powerMa: Float,
    val minDelayUs: Int,
    val isWakeUp: Boolean,
)

data class SensorLiveReading(
    val type: Int,
    val values: List<Float>,
    val accuracy: Int,
    val timestampNs: Long,
)

data class SystemCheckItem(
    val id: String,
    val title: String,
    val category: String,
    val status: Severity,
    val valueText: String,
    val explanation: String,
    val recommendation: String,
    val sourceType: DataSourceType,
    val settingsAction: String? = null,
)

data class RepairRecommendation(
    val id: String,
    val title: String,
    val category: String,
    val severity: Severity,
    val summary: String,
    val steps: List<String>,
    val settingsAction: String? = null,
    val settingsLabel: String? = null,
    val requiresUserConfirmation: Boolean = false,
)

data class FullDiagnosticReport(
    val id: Long = 0L,
    val timestampMs: Long,
    val overallScore: Int,
    val deviceLabel: String,
    val summary: String,
    val batteryScore: Int,
    val storageScore: Int,
    val thermalScore: Int,
    val memoryScore: Int,
    val sensorScore: Int,
    val findings: List<DiagnosticFinding>,
    val normalCount: Int,
    val warningCount: Int,
    val criticalCount: Int,
    val unavailableCount: Int,
)

enum class HardwareTestResult(val label: String) {
    UNTESTED("Untested"),
    PASSED("Passed"),
    ISSUE("Issue Noted"),
    UNSUPPORTED("Unavailable"),
}

data class HardwareTestItem(
    val id: String,
    val title: String,
    val description: String,
    val isAvailable: Boolean,
    val requiresPermission: String? = null,
    val result: HardwareTestResult = HardwareTestResult.UNTESTED,
)

data class OemProfile(
    val key: String,
    val displayName: String,
    val batteryOptimizationNote: String,
    val displayCalibrationNote: String,
    val currentReportingNote: String,
    val supportsStandardBatteryIntent: Boolean = true,
)
