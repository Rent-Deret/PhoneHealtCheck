package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "diagnostic_reports")
data class DiagnosticReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestampMs: Long,
    val overallScore: Int,
    val deviceLabel: String,
    val summary: String,
    val batteryScore: Int,
    val storageScore: Int,
    val thermalScore: Int,
    val memoryScore: Int,
    val sensorScore: Int,
    val normalCount: Int,
    val warningCount: Int,
    val criticalCount: Int,
    val unavailableCount: Int,
    val findingsJson: String,
)

@Entity(tableName = "battery_history")
data class BatteryHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestampMs: Long,
    val percentage: Int,
    val currentMa: Int?,
    val voltageMv: Int?,
    val temperatureC: Float?,
    val isCharging: Boolean,
    val statusLabel: String,
    val chargeCounterMah: Int? = null,
    val sourceName: String = "MEASURED",
    val confidenceName: String = "MEDIUM",
    val anomaliesSummary: String = "",
)

@Entity(tableName = "thermal_history")
data class ThermalHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestampMs: Long,
    val batteryTempC: Float?,
    val cpuTempC: Float?,
    val thermalStatusLabel: String,
)

@Entity(tableName = "battery_sector_observations")
data class BatterySectorObservationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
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

@Entity(tableName = "battery_sector_scans")
data class BatterySectorScanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val modeName: String,
    val startedAtMs: Long,
    val endedAtMs: Long,
    val durationMs: Long,
    val completedSectors: Int,
    val warningSectors: Int,
    val anomalySectors: Int,
    val totalObservations: Int,
    val summary: String,
    val sectorsJson: String,
    val supplementJson: String,
)

@Entity(tableName = "battery_surface_scans")
data class BatterySurfaceScanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val modeName: String,
    val gridCols: Int,
    val gridRows: Int,
    val currentBlockIndex: Int,
    val runStateName: String,
    val startedAtMs: Long,
    val updatedAtMs: Long,
    val elapsedMs: Long,
    val totalObservations: Int,
    val blocksJson: String,
    val summary: String,
)
