package com.example.data.repository

import com.example.data.local.BatteryHistoryEntity
import com.example.data.local.DiagnosticDao
import com.example.data.local.DiagnosticReportEntity
import com.example.data.local.ThermalHistoryEntity
import com.example.domain.model.BatteryTelemetry
import com.example.domain.model.DataSourceType
import com.example.domain.model.DiagnosticFinding
import com.example.domain.model.FullDiagnosticReport
import com.example.domain.model.Severity
import com.example.domain.model.ThermalTelemetry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

class DiagnosticRepository(private val dao: DiagnosticDao) {

    val reportsFlow: Flow<List<FullDiagnosticReport>> = dao.observeReports().map { entities ->
        entities.map { it.toDomain() }
    }

    val batteryHistoryFlow: Flow<List<BatteryHistoryEntity>> = dao.observeBatteryHistory()
    val thermalHistoryFlow: Flow<List<ThermalHistoryEntity>> = dao.observeThermalHistory()

    suspend fun saveReport(report: FullDiagnosticReport): Long {
        return dao.insertReport(report.toEntity())
    }

    suspend fun deleteReport(id: Long) {
        dao.deleteReportById(id)
    }

    suspend fun clearAllHistory() {
        dao.clearReports()
        dao.clearBatteryHistory()
        dao.clearThermalHistory()
    }

    suspend fun recordBatterySample(telemetry: BatteryTelemetry) {
        dao.insertBatterySample(
            BatteryHistoryEntity(
                timestampMs = telemetry.timestampMs,
                percentage = telemetry.percentage,
                currentMa = telemetry.currentNowMa,
                voltageMv = telemetry.voltageMv,
                temperatureC = telemetry.temperatureC,
                isCharging = telemetry.isCharging,
                statusLabel = telemetry.statusLabel,
            ),
        )
        dao.trimBatteryHistory()
    }

    suspend fun recordThermalSample(telemetry: ThermalTelemetry) {
        dao.insertThermalSample(
            ThermalHistoryEntity(
                timestampMs = telemetry.timestampMs,
                batteryTempC = telemetry.batteryTempC,
                cpuTempC = telemetry.cpuTempC,
                thermalStatusLabel = telemetry.thermalCondition.label,
            ),
        )
        dao.trimThermalHistory()
    }

    private fun FullDiagnosticReport.toEntity(): DiagnosticReportEntity {
        val arr = JSONArray()
        findings.forEach { f ->
            arr.put(
                JSONObject().apply {
                    put("id", f.id)
                    put("component", f.component)
                    put("currentReading", f.currentReading)
                    put("expectedCondition", f.expectedCondition)
                    put("detectedIssue", f.detectedIssue)
                    put("severity", f.severity.name)
                    put("explanation", f.explanation)
                    put("recommendedAction", f.recommendedAction)
                    put("sourceType", f.sourceType.name)
                },
            )
        }
        return DiagnosticReportEntity(
            id = id,
            timestampMs = timestampMs,
            overallScore = overallScore,
            deviceLabel = deviceLabel,
            summary = summary,
            batteryScore = batteryScore,
            storageScore = storageScore,
            thermalScore = thermalScore,
            memoryScore = memoryScore,
            sensorScore = sensorScore,
            normalCount = normalCount,
            warningCount = warningCount,
            criticalCount = criticalCount,
            unavailableCount = unavailableCount,
            findingsJson = arr.toString(),
        )
    }

    private fun DiagnosticReportEntity.toDomain(): FullDiagnosticReport {
        val list = mutableListOf<DiagnosticFinding>()
        runCatching {
            val arr = JSONArray(findingsJson)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    DiagnosticFinding(
                        id = obj.optString("id"),
                        component = obj.optString("component"),
                        currentReading = obj.optString("currentReading"),
                        expectedCondition = obj.optString("expectedCondition"),
                        detectedIssue = obj.optString("detectedIssue"),
                        severity = runCatching { Severity.valueOf(obj.optString("severity")) }.getOrDefault(Severity.INFORMATION),
                        explanation = obj.optString("explanation"),
                        recommendedAction = obj.optString("recommendedAction"),
                        sourceType = runCatching { DataSourceType.valueOf(obj.optString("sourceType")) }.getOrDefault(DataSourceType.MEASURED),
                    ),
                )
            }
        }
        return FullDiagnosticReport(
            id = id,
            timestampMs = timestampMs,
            overallScore = overallScore,
            deviceLabel = deviceLabel,
            summary = summary,
            batteryScore = batteryScore,
            storageScore = storageScore,
            thermalScore = thermalScore,
            memoryScore = memoryScore,
            sensorScore = sensorScore,
            findings = list,
            normalCount = normalCount,
            warningCount = warningCount,
            criticalCount = criticalCount,
            unavailableCount = unavailableCount,
        )
    }
}
