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
)

@Entity(tableName = "thermal_history")
data class ThermalHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestampMs: Long,
    val batteryTempC: Float?,
    val cpuTempC: Float?,
    val thermalStatusLabel: String,
)
