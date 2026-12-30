package com.example.domain.model

enum class SectorStatus(val label: String) {
    NOT_SCANNED("Not Scanned"),
    SCANNING("Scanning"),
    HEALTHY("Healthy"),
    WARNING("Warning"),
    DEGRADED("Degraded"),
    CRITICAL("Critical"),
    INSUFFICIENT_DATA("Insufficient Data"),
}

enum class SectorScanMode(
    val label: String,
    val description: String,
) {
    QUICK(
        label = "Quick Scan",
        description = "Evaluates currently available real battery readings and the active SoC sector.",
    ),
    STANDARD(
        label = "Standard Scan",
        description = "Passively records live readings during normal use or charging and maps them to sectors.",
    ),
    FULL(
        label = "Full Sector Scan",
        description = "Collects observations across all 10 SoC sectors across normal charge/discharge cycles.",
    ),
}

enum class SectorRunState(val label: String) {
    IDLE("Idle"),
    SCANNING("Scanning"),
    PAUSED("Paused"),
    COMPLETED("Completed"),
    STOPPED("Stopped"),
}

enum class SectorAnomalySeverity(val label: String, val weight: Int) {
    NORMAL("Normal", 0),
    MINOR_DEGRADATION("Minor Degradation", 1),
    WARNING("Warning", 2),
    SEVERE_ANOMALY("Severe Anomaly", 3),
    CRITICAL("Critical", 4),
}

enum class MeasurementConfidence(val label: String) {
    NONE("None"),
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High"),
}

data class SectorObservation(
    val id: Long = 0L,
    val sessionId: Long = 0L,
    val sectorNumber: Int,
    val timestampMs: Long,
    val percentage: Int,
    val voltageMv: Int?,
    val currentMa: Int?,
    val currentAvgMa: Int?,
    val temperatureC: Float?,
    val chargeCounterMah: Int?,
    val isCharging: Boolean,
    val statusLabel: String,
    val plugTypeLabel: String,
    val osHealthLabel: String,
    val cycleCount: Int?,
)

data class SectorAnomaly(
    val title: String,
    val severity: SectorAnomalySeverity,
    val explanation: String,
    val sourceType: DataSourceType,
)

data class BatterySectorReport(
    val sectorNumber: Int,
    val label: String,
    val socRangeLabel: String,
    val minSoc: Int,
    val maxSoc: Int,
    val status: SectorStatus,
    val observationCount: Int,
    val avgVoltageMv: Int?,
    val minVoltageMv: Int?,
    val maxVoltageMv: Int?,
    val voltageFluctuationMv: Int?,
    val avgCurrentMa: Int?,
    val avgChargingCurrentMa: Int?,
    val avgDischargingCurrentMa: Int?,
    val currentFluctuationMa: Int?,
    val tempMinC: Float?,
    val tempMaxC: Float?,
    val chargingInterruptions: Int,
    val chargeCounterDeltaMah: Int?,
    val estimatedInternalResistanceMohm: Int?,
    val anomalies: List<SectorAnomaly>,
    val resultSummary: String,
    val confidence: MeasurementConfidence,
    val lastUpdatedMs: Long?,
) {
    val anomalyCount: Int
        get() = anomalies.count { it.severity != SectorAnomalySeverity.NORMAL }
}

data class BatteryHealthSupplement(
    val voltageStabilityLabel: String,
    val chargingConsistencyLabel: String,
    val dischargingConsistencyLabel: String,
    val capacityDegradationNote: String,
    val estimatedInternalResistanceMohm: Int?,
    val percentageConsistencyLabel: String,
    val observedSectorCount: Int,
)

data class SectorScanSession(
    val id: Long = 0L,
    val mode: SectorScanMode,
    val startedAtMs: Long,
    val endedAtMs: Long,
    val durationMs: Long,
    val completedSectors: Int,
    val warningSectors: Int,
    val anomalySectors: Int,
    val totalObservations: Int,
    val summary: String,
    val sectors: List<BatterySectorReport>,
    val supplement: BatteryHealthSupplement,
)
