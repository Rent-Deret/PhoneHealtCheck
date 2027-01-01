package com.example.domain.model

/**
 * Multi-layer source confidence required for every displayed diagnostic measurement.
 */
enum class SourceConfidence(val label: String) {
    HIGH("HIGH"),
    MEDIUM("MEDIUM"),
    LOW("LOW"),
    UNAVAILABLE("UNAVAILABLE"),
}

enum class KernelNodeStatus(val label: String) {
    READABLE("Readable"),
    PERMISSION_DENIED("Permission Denied"),
    MISSING("Not Present"),
    EMPTY("Empty / Zero"),
    INVALID_FORMAT("Invalid Format"),
}

/**
 * Read-only audit result for a single Linux kernel sysfs/proc node.
 */
data class KernelNodeProbe(
    val path: String,
    val subsystem: String,
    val status: KernelNodeStatus,
    val rawValue: String? = null,
    val detail: String = "",
    val timestampMs: Long = System.currentTimeMillis(),
)

/**
 * Snapshot of Layer 2 read-only Linux kernel telemetry probed safely without root.
 */
data class KernelSnapshot(
    val probes: List<KernelNodeProbe> = emptyList(),
    val powerSupplyDirName: String? = null,
    val powerSupplyVoltageUv: Long? = null,
    val powerSupplyCurrentUa: Long? = null,
    val powerSupplyTempDeciC: Int? = null,
    val powerSupplyChargeCounterUah: Long? = null,
    val powerSupplyChargeFullUah: Long? = null,
    val powerSupplyChargeFullDesignUah: Long? = null,
    val powerSupplyCycleCount: Int? = null,
    val powerSupplyCapacityPct: Int? = null,
    val powerSupplyStatus: String? = null,
    val powerSupplyHealth: String? = null,
    val powerSupplyTechnology: String? = null,
    val memTotalKb: Long? = null,
    val memAvailableKb: Long? = null,
    val memFreeKb: Long? = null,
    val cpuUsagePercent: Float? = null,
    val uptimeSeconds: Long? = null,
    val cpuOnlineCores: Int? = null,
    val cpuMaxFreqKhz: Long? = null,
    val cpuCurFreqKhz: Long? = null,
    val readableNodeCount: Int = 0,
    val deniedNodeCount: Int = 0,
    val missingNodeCount: Int = 0,
    val timestampMs: Long = System.currentTimeMillis(),
)

/**
 * Transparent wrapper for every displayed hardware measurement.
 */
data class MeasuredValue<T>(
    val key: String,
    val label: String,
    val value: T? = null,
    val displayValue: String,
    val rawValue: String = "—",
    val convertedValue: String = "—",
    val source: DataSourceType,
    val sourceDetail: String,
    val confidence: SourceConfidence,
    val reliabilityNote: String,
    val unavailableReason: String? = null,
    val alternativeSuggestion: String? = null,
    val timestampMs: Long = System.currentTimeMillis(),
    val isSuspicious: Boolean = false,
)

enum class ValueValidity {
    VALID,
    SUSPICIOUS_OR_UNRELIABLE,
    STALE,
    UNSUPPORTED,
    UNAVAILABLE,
}

data class ChargeCounterValidation(
    val rawValue: Long?,
    val convertedMah: Int?,
    val validity: ValueValidity,
    val unitDetected: String,
    val explanation: String,
)

data class BatteryHealthCalculation(
    val measuredFullChargeMah: Int?,
    val estimatedFullChargeMah: Int?,
    val designCapacityMah: Int?,
    val healthPercent: Float?,
    val degradationPercent: Float?,
    val isMeasuredHealth: Boolean,
    val hasReliableHealth: Boolean,
    val displayStatus: String,
    val explanation: String,
    val source: DataSourceType,
    val confidence: SourceConfidence,
)

data class BatteryMeasurementReport(
    val telemetry: BatteryTelemetry,
    val metrics: List<MeasuredValue<*>>,
    val chargeCounterValidation: ChargeCounterValidation,
    val healthCalculation: BatteryHealthCalculation,
    val energyCounterNwh: Long?,
    val anomalies: List<String>,
    val isStale: Boolean,
    val timestampMs: Long = System.currentTimeMillis(),
)

enum class PermissionCategory(val label: String) {
    READ_ACCESS("Read Access"),
    USER_AUTHORIZED_SETTINGS("User-Authorized Settings"),
    PROTECTED_SYSTEM_KERNEL("Protected System / Kernel"),
}

data class PermissionCapabilityItem(
    val id: String,
    val title: String,
    val category: PermissionCategory,
    val isGrantedOrAvailable: Boolean,
    val statusLabel: String,
    val explanation: String,
    val safeAlternative: String? = null,
    val settingsAction: String? = null,
    val requiresWriteSettings: Boolean = false,
)

enum class OperationAccessLabel(val label: String) {
    READ_ONLY("READ ONLY"),
    USER_ACTION_REQUIRED("USER ACTION REQUIRED"),
    SETTINGS_ACCESS("SETTINGS ACCESS"),
    PERMISSION_REQUIRED("PERMISSION REQUIRED"),
    ROOT_REQUIRED("ROOT REQUIRED"),
    NOT_SUPPORTED("NOT SUPPORTED"),
}

enum class VerificationStatus(val label: String) {
    NOT_RUN("Not Verified"),
    VERIFIED_IMPROVED("Verified"),
    AWAITING_USER_ACTION("Manual Action Pending"),
    UNVERIFIABLE("Cannot Verify"),
    BLOCKED_PRIVILEGE("Requires Privileged Access"),
}

data class DisplayConditionInfo(
    val brightnessRaw: Int? = null,
    val brightnessModeAuto: Boolean? = null,
    val screenTimeoutMs: Int? = null,
    val ambientLightLux: Float? = null,
    val canWriteSettings: Boolean = false,
)

data class OptimizationAction(
    val id: String,
    val title: String,
    val category: String,
    val severity: Severity,
    val detectedCondition: String,
    val diagnosticEvidence: String,
    val possibleCause: String,
    val recommendedSolution: String,
    val steps: List<String>,
    val requiredPermission: String,
    val isAutomatic: Boolean,
    val operationLabel: OperationAccessLabel,
    val settingsAction: String? = null,
    val settingsLabel: String? = null,
    val requiresUserConfirmation: Boolean = false,
    val verificationStatus: VerificationStatus = VerificationStatus.NOT_RUN,
    val verificationNote: String? = null,
)
