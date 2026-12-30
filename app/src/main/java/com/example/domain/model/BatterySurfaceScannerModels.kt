package com.example.domain.model

enum class SurfaceBlockStatus(val label: String) {
    NOT_SCANNED("Not Scanned"),
    SCANNING("Scanning"),
    NORMAL("Normal"),
    MINOR_ANOMALY("Minor Anomaly"),
    SIGNIFICANT_ANOMALY("Significant Anomaly"),
    SEVERE_ANOMALY("Severe Anomaly"),
    INSUFFICIENT_DATA("Insufficient Data"),
}

enum class SurfaceScanMode(
    val label: String,
    val description: String,
) {
    QUICK(
        label = "Quick Scan",
        description = "Scans sequentially through all grid blocks using currently available and previously recorded real observations.",
    ),
    STANDARD(
        label = "Standard Scan",
        description = "Passively collects additional real BatteryManager readings during normal use and updates blocks sequentially.",
    ),
    EXTENDED(
        label = "Extended Scan",
        description = "Accumulates observations across charging and discharging sessions and lets you continue across restarts.",
    ),
}

enum class SurfaceScanRunState(val label: String) {
    IDLE("Idle"),
    SCANNING("Scanning"),
    PAUSED("Paused"),
    COMPLETED("Completed"),
    STOPPED("Stopped"),
}

data class SurfaceScanBlock(
    val blockId: Int, // 1..totalBlocks
    val row: Int,     // 0-indexed
    val col: Int,     // 0-indexed
    val minSoc: Float,
    val maxSoc: Float,
    val status: SurfaceBlockStatus = SurfaceBlockStatus.NOT_SCANNED,
    val observationCount: Int = 0,
    val avgVoltageMv: Int? = null,
    val minVoltageMv: Int? = null,
    val maxVoltageMv: Int? = null,
    val voltageSpreadMv: Int? = null,
    val avgCurrentMa: Int? = null,
    val tempMinC: Float? = null,
    val tempMaxC: Float? = null,
    val chargingInterruptions: Int = 0,
    val chargeCounterDeltaMah: Int? = null,
    val findings: List<String> = emptyList(),
    val severity: SectorAnomalySeverity = SectorAnomalySeverity.NORMAL,
    val confidence: MeasurementConfidence = MeasurementConfidence.NONE,
    val scannedAtMs: Long? = null,
) {
    val socRangeLabel: String
        get() = "%.1f–%.1f%%".format(minSoc, maxSoc)
}

data class SurfaceScanSession(
    val id: Long = 0L,
    val mode: SurfaceScanMode = SurfaceScanMode.QUICK,
    val cols: Int = 20,
    val rows: Int = 20,
    val currentBlockIndex: Int = 0, // 0..totalBlocks
    val runState: SurfaceScanRunState = SurfaceScanRunState.IDLE,
    val startedAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    val elapsedMs: Long = 0L,
    val totalObservations: Int = 0,
    val blocks: List<SurfaceScanBlock> = emptyList(),
    val summary: String = "",
) {
    val totalBlocks: Int get() = cols * rows
    val completedBlocks: Int
        get() = blocks.count {
            it.status != SurfaceBlockStatus.NOT_SCANNED && it.status != SurfaceBlockStatus.SCANNING
        }
    val normalBlocks: Int get() = blocks.count { it.status == SurfaceBlockStatus.NORMAL }
    val minorBlocks: Int get() = blocks.count { it.status == SurfaceBlockStatus.MINOR_ANOMALY }
    val significantBlocks: Int get() = blocks.count { it.status == SurfaceBlockStatus.SIGNIFICANT_ANOMALY }
    val severeBlocks: Int get() = blocks.count { it.status == SurfaceBlockStatus.SEVERE_ANOMALY }
    val insufficientBlocks: Int get() = blocks.count { it.status == SurfaceBlockStatus.INSUFFICIENT_DATA }
    val pendingBlocks: Int get() = blocks.count { it.status == SurfaceBlockStatus.NOT_SCANNED }
    val scanPercent: Float
        get() = if (totalBlocks > 0) (completedBlocks.toFloat() / totalBlocks.toFloat()) * 100f else 0f
}
