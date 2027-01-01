package com.example.data.repository

import com.example.data.local.BatteryHistoryEntity
import com.example.data.local.BatterySectorObservationEntity
import com.example.data.local.BatterySectorScanEntity
import com.example.data.local.BatterySurfaceScanEntity
import com.example.data.local.DiagnosticDao
import com.example.data.local.DiagnosticReportEntity
import com.example.data.local.ThermalHistoryEntity
import com.example.domain.model.BatteryHealthSupplement
import com.example.domain.model.BatterySectorReport
import com.example.domain.model.BatteryTelemetry
import com.example.domain.model.DataSourceType
import com.example.domain.model.DiagnosticFinding
import com.example.domain.model.FullDiagnosticReport
import com.example.domain.model.MeasurementConfidence
import com.example.domain.model.SectorAnomaly
import com.example.domain.model.SectorAnomalySeverity
import com.example.domain.model.SectorObservation
import com.example.domain.model.SectorScanMode
import com.example.domain.model.SectorScanSession
import com.example.domain.model.SectorStatus
import com.example.domain.model.Severity
import com.example.domain.model.SurfaceBlockStatus
import com.example.domain.model.SurfaceScanBlock
import com.example.domain.model.SurfaceScanMode
import com.example.domain.model.SurfaceScanRunState
import com.example.domain.model.SurfaceScanSession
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

    val sectorObservationsFlow: Flow<List<SectorObservation>> = dao.observeSectorObservations().map { list ->
        list.map { it.toDomain() }
    }

    val sectorScansFlow: Flow<List<SectorScanSession>> = dao.observeSectorScans().map { list ->
        list.map { it.toDomain() }
    }

    val surfaceScansFlow: Flow<List<SurfaceScanSession>> = dao.observeSurfaceScans().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun saveReport(report: FullDiagnosticReport): Long {
        return dao.insertReport(report.toEntity())
    }

    suspend fun deleteReport(id: Long) {
        dao.deleteReportById(id)
    }

    suspend fun recordSectorObservation(obs: SectorObservation): Long {
        val id = dao.insertSectorObservation(obs.toEntity())
        dao.trimSectorObservations()
        return id
    }

    suspend fun saveSectorScanSession(session: SectorScanSession): Long {
        return dao.insertSectorScan(session.toEntity())
    }

    suspend fun deleteSectorScanSession(id: Long) {
        dao.deleteSectorScanById(id)
    }

    suspend fun clearSectorObservations() {
        dao.clearSectorObservations()
    }

    suspend fun upsertSurfaceScanSession(session: SurfaceScanSession): Long {
        return dao.upsertSurfaceScan(session.toEntity())
    }

    suspend fun deleteSurfaceScanSession(id: Long) {
        dao.deleteSurfaceScanById(id)
    }

    suspend fun clearAllHistory() {
        dao.clearReports()
        dao.clearBatteryHistory()
        dao.clearThermalHistory()
        dao.clearSectorObservations()
        dao.clearSectorScans()
        dao.clearSurfaceScans()
    }

    suspend fun recordBatterySample(
        telemetry: BatteryTelemetry,
        sourceName: String = "MEASURED",
        confidenceName: String = "MEDIUM",
        anomalies: List<String> = emptyList(),
        minIntervalMs: Long = 10_000L,
    ): Boolean {
        val latest = dao.getLatestBatterySample()
        if (latest != null) {
            val dt = telemetry.timestampMs - latest.timestampMs
            val exactDuplicate = latest.percentage == telemetry.percentage &&
                latest.voltageMv == telemetry.voltageMv &&
                latest.currentMa == telemetry.currentNowMa &&
                latest.temperatureC == telemetry.temperatureC &&
                latest.isCharging == telemetry.isCharging &&
                dt in 0L..60_000L
            if (dt in 0L until minIntervalMs || exactDuplicate) {
                return false
            }
        }
        dao.insertBatterySample(
            BatteryHistoryEntity(
                timestampMs = telemetry.timestampMs,
                percentage = telemetry.percentage,
                currentMa = telemetry.currentNowMa,
                voltageMv = telemetry.voltageMv,
                temperatureC = telemetry.temperatureC,
                isCharging = telemetry.isCharging,
                statusLabel = telemetry.statusLabel,
                chargeCounterMah = telemetry.chargeCounterMah,
                sourceName = sourceName,
                confidenceName = confidenceName,
                anomaliesSummary = anomalies.joinToString(" | ").take(240),
            ),
        )
        dao.trimBatteryHistory()
        return true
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

    private fun SectorObservation.toEntity() = BatterySectorObservationEntity(
        id = id,
        sessionId = sessionId,
        sectorNumber = sectorNumber,
        timestampMs = timestampMs,
        percentage = percentage,
        voltageMv = voltageMv,
        currentMa = currentMa,
        currentAvgMa = currentAvgMa,
        temperatureC = temperatureC,
        chargeCounterMah = chargeCounterMah,
        isCharging = isCharging,
        statusLabel = statusLabel,
        plugTypeLabel = plugTypeLabel,
        osHealthLabel = osHealthLabel,
        cycleCount = cycleCount,
    )

    private fun BatterySectorObservationEntity.toDomain() = SectorObservation(
        id = id,
        sessionId = sessionId,
        sectorNumber = sectorNumber,
        timestampMs = timestampMs,
        percentage = percentage,
        voltageMv = voltageMv,
        currentMa = currentMa,
        currentAvgMa = currentAvgMa,
        temperatureC = temperatureC,
        chargeCounterMah = chargeCounterMah,
        isCharging = isCharging,
        statusLabel = statusLabel,
        plugTypeLabel = plugTypeLabel,
        osHealthLabel = osHealthLabel,
        cycleCount = cycleCount,
    )

    private fun SectorScanSession.toEntity(): BatterySectorScanEntity {
        val sectorsArr = JSONArray()
        sectors.forEach { s ->
            val anomaliesArr = JSONArray()
            s.anomalies.forEach { a ->
                anomaliesArr.put(
                    JSONObject().apply {
                        put("title", a.title)
                        put("severity", a.severity.name)
                        put("explanation", a.explanation)
                        put("sourceType", a.sourceType.name)
                    },
                )
            }
            sectorsArr.put(
                JSONObject().apply {
                    put("sectorNumber", s.sectorNumber)
                    put("label", s.label)
                    put("socRangeLabel", s.socRangeLabel)
                    put("minSoc", s.minSoc)
                    put("maxSoc", s.maxSoc)
                    put("status", s.status.name)
                    put("observationCount", s.observationCount)
                    putNullableInt("avgVoltageMv", s.avgVoltageMv)
                    putNullableInt("minVoltageMv", s.minVoltageMv)
                    putNullableInt("maxVoltageMv", s.maxVoltageMv)
                    putNullableInt("voltageFluctuationMv", s.voltageFluctuationMv)
                    putNullableInt("avgCurrentMa", s.avgCurrentMa)
                    putNullableInt("avgChargingCurrentMa", s.avgChargingCurrentMa)
                    putNullableInt("avgDischargingCurrentMa", s.avgDischargingCurrentMa)
                    putNullableInt("currentFluctuationMa", s.currentFluctuationMa)
                    putNullableDouble("tempMinC", s.tempMinC?.toDouble())
                    putNullableDouble("tempMaxC", s.tempMaxC?.toDouble())
                    put("chargingInterruptions", s.chargingInterruptions)
                    putNullableInt("chargeCounterDeltaMah", s.chargeCounterDeltaMah)
                    putNullableInt("estimatedInternalResistanceMohm", s.estimatedInternalResistanceMohm)
                    put("anomalies", anomaliesArr)
                    put("resultSummary", s.resultSummary)
                    put("confidence", s.confidence.name)
                    putNullableLong("lastUpdatedMs", s.lastUpdatedMs)
                },
            )
        }
        val supObj = JSONObject().apply {
            put("voltageStabilityLabel", supplement.voltageStabilityLabel)
            put("chargingConsistencyLabel", supplement.chargingConsistencyLabel)
            put("dischargingConsistencyLabel", supplement.dischargingConsistencyLabel)
            put("capacityDegradationNote", supplement.capacityDegradationNote)
            putNullableInt("estimatedInternalResistanceMohm", supplement.estimatedInternalResistanceMohm)
            put("percentageConsistencyLabel", supplement.percentageConsistencyLabel)
            put("observedSectorCount", supplement.observedSectorCount)
        }
        return BatterySectorScanEntity(
            id = id,
            modeName = mode.name,
            startedAtMs = startedAtMs,
            endedAtMs = endedAtMs,
            durationMs = durationMs,
            completedSectors = completedSectors,
            warningSectors = warningSectors,
            anomalySectors = anomalySectors,
            totalObservations = totalObservations,
            summary = summary,
            sectorsJson = sectorsArr.toString(),
            supplementJson = supObj.toString(),
        )
    }

    private fun BatterySectorScanEntity.toDomain(): SectorScanSession {
        val sectors = mutableListOf<BatterySectorReport>()
        runCatching {
            val arr = JSONArray(sectorsJson)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val anomalies = mutableListOf<SectorAnomaly>()
                val aArr = o.optJSONArray("anomalies")
                if (aArr != null) {
                    for (j in 0 until aArr.length()) {
                        val ao = aArr.getJSONObject(j)
                        anomalies.add(
                            SectorAnomaly(
                                title = ao.optString("title"),
                                severity = runCatching { SectorAnomalySeverity.valueOf(ao.optString("severity")) }
                                    .getOrDefault(SectorAnomalySeverity.WARNING),
                                explanation = ao.optString("explanation"),
                                sourceType = runCatching { DataSourceType.valueOf(ao.optString("sourceType")) }
                                    .getOrDefault(DataSourceType.MEASURED),
                            ),
                        )
                    }
                }
                sectors.add(
                    BatterySectorReport(
                        sectorNumber = o.optInt("sectorNumber"),
                        label = o.optString("label"),
                        socRangeLabel = o.optString("socRangeLabel"),
                        minSoc = o.optInt("minSoc"),
                        maxSoc = o.optInt("maxSoc"),
                        status = runCatching { SectorStatus.valueOf(o.optString("status")) }
                            .getOrDefault(SectorStatus.NOT_SCANNED),
                        observationCount = o.optInt("observationCount"),
                        avgVoltageMv = o.optNullableInt("avgVoltageMv"),
                        minVoltageMv = o.optNullableInt("minVoltageMv"),
                        maxVoltageMv = o.optNullableInt("maxVoltageMv"),
                        voltageFluctuationMv = o.optNullableInt("voltageFluctuationMv"),
                        avgCurrentMa = o.optNullableInt("avgCurrentMa"),
                        avgChargingCurrentMa = o.optNullableInt("avgChargingCurrentMa"),
                        avgDischargingCurrentMa = o.optNullableInt("avgDischargingCurrentMa"),
                        currentFluctuationMa = o.optNullableInt("currentFluctuationMa"),
                        tempMinC = o.optNullableDouble("tempMinC")?.toFloat(),
                        tempMaxC = o.optNullableDouble("tempMaxC")?.toFloat(),
                        chargingInterruptions = o.optInt("chargingInterruptions"),
                        chargeCounterDeltaMah = o.optNullableInt("chargeCounterDeltaMah"),
                        estimatedInternalResistanceMohm = o.optNullableInt("estimatedInternalResistanceMohm"),
                        anomalies = anomalies,
                        resultSummary = o.optString("resultSummary"),
                        confidence = runCatching { MeasurementConfidence.valueOf(o.optString("confidence")) }
                            .getOrDefault(MeasurementConfidence.NONE),
                        lastUpdatedMs = o.optNullableLong("lastUpdatedMs"),
                    ),
                )
            }
        }
        val supplement = runCatching {
            val s = JSONObject(supplementJson)
            BatteryHealthSupplement(
                voltageStabilityLabel = s.optString("voltageStabilityLabel", "Insufficient Data"),
                chargingConsistencyLabel = s.optString("chargingConsistencyLabel", "Insufficient Data"),
                dischargingConsistencyLabel = s.optString("dischargingConsistencyLabel", "Insufficient Data"),
                capacityDegradationNote = s.optString("capacityDegradationNote", ""),
                estimatedInternalResistanceMohm = s.optNullableInt("estimatedInternalResistanceMohm"),
                percentageConsistencyLabel = s.optString("percentageConsistencyLabel", "Insufficient Data"),
                observedSectorCount = s.optInt("observedSectorCount"),
            )
        }.getOrElse {
            BatteryHealthSupplement(
                voltageStabilityLabel = "Insufficient Data",
                chargingConsistencyLabel = "Insufficient Data",
                dischargingConsistencyLabel = "Insufficient Data",
                capacityDegradationNote = "",
                estimatedInternalResistanceMohm = null,
                percentageConsistencyLabel = "Insufficient Data",
                observedSectorCount = 0,
            )
        }
        return SectorScanSession(
            id = id,
            mode = runCatching { SectorScanMode.valueOf(modeName) }.getOrDefault(SectorScanMode.STANDARD),
            startedAtMs = startedAtMs,
            endedAtMs = endedAtMs,
            durationMs = durationMs,
            completedSectors = completedSectors,
            warningSectors = warningSectors,
            anomalySectors = anomalySectors,
            totalObservations = totalObservations,
            summary = summary,
            sectors = sectors,
            supplement = supplement,
        )
    }

    private fun JSONObject.putNullableInt(key: String, value: Int?) {
        if (value != null) put(key, value) else put(key, JSONObject.NULL)
    }

    private fun JSONObject.putNullableLong(key: String, value: Long?) {
        if (value != null) put(key, value) else put(key, JSONObject.NULL)
    }

    private fun JSONObject.putNullableDouble(key: String, value: Double?) {
        if (value != null) put(key, value) else put(key, JSONObject.NULL)
    }

    private fun JSONObject.optNullableInt(key: String): Int? =
        if (!has(key) || isNull(key)) null else optInt(key)

    private fun JSONObject.optNullableLong(key: String): Long? =
        if (!has(key) || isNull(key)) null else optLong(key)

    private fun JSONObject.optNullableDouble(key: String): Double? =
        if (!has(key) || isNull(key)) null else optDouble(key)

    private fun SurfaceScanSession.toEntity(): BatterySurfaceScanEntity {
        val arr = JSONArray()
        blocks.forEach { b ->
            val fArr = JSONArray()
            b.findings.forEach { fArr.put(it) }
            arr.put(
                JSONObject().apply {
                    put("blockId", b.blockId)
                    put("row", b.row)
                    put("col", b.col)
                    put("minSoc", b.minSoc.toDouble())
                    put("maxSoc", b.maxSoc.toDouble())
                    put("status", b.status.name)
                    put("observationCount", b.observationCount)
                    putNullableInt("avgVoltageMv", b.avgVoltageMv)
                    putNullableInt("minVoltageMv", b.minVoltageMv)
                    putNullableInt("maxVoltageMv", b.maxVoltageMv)
                    putNullableInt("voltageSpreadMv", b.voltageSpreadMv)
                    putNullableInt("avgCurrentMa", b.avgCurrentMa)
                    putNullableDouble("tempMinC", b.tempMinC?.toDouble())
                    putNullableDouble("tempMaxC", b.tempMaxC?.toDouble())
                    put("chargingInterruptions", b.chargingInterruptions)
                    putNullableInt("chargeCounterDeltaMah", b.chargeCounterDeltaMah)
                    put("findings", fArr)
                    put("severity", b.severity.name)
                    put("confidence", b.confidence.name)
                    putNullableLong("scannedAtMs", b.scannedAtMs)
                },
            )
        }
        return BatterySurfaceScanEntity(
            id = id,
            modeName = mode.name,
            gridCols = cols,
            gridRows = rows,
            currentBlockIndex = currentBlockIndex,
            runStateName = runState.name,
            startedAtMs = startedAtMs,
            updatedAtMs = updatedAtMs,
            elapsedMs = elapsedMs,
            totalObservations = totalObservations,
            blocksJson = arr.toString(),
            summary = summary,
        )
    }

    private fun BatterySurfaceScanEntity.toDomain(): SurfaceScanSession {
        val blocks = mutableListOf<SurfaceScanBlock>()
        runCatching {
            val arr = JSONArray(blocksJson)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val fList = mutableListOf<String>()
                val fArr = o.optJSONArray("findings")
                if (fArr != null) {
                    for (j in 0 until fArr.length()) {
                        fList.add(fArr.optString(j))
                    }
                }
                blocks.add(
                    SurfaceScanBlock(
                        blockId = o.optInt("blockId"),
                        row = o.optInt("row"),
                        col = o.optInt("col"),
                        minSoc = o.optDouble("minSoc", 0.0).toFloat(),
                        maxSoc = o.optDouble("maxSoc", 0.0).toFloat(),
                        status = runCatching { SurfaceBlockStatus.valueOf(o.optString("status")) }
                            .getOrDefault(SurfaceBlockStatus.NOT_SCANNED),
                        observationCount = o.optInt("observationCount"),
                        avgVoltageMv = o.optNullableInt("avgVoltageMv"),
                        minVoltageMv = o.optNullableInt("minVoltageMv"),
                        maxVoltageMv = o.optNullableInt("maxVoltageMv"),
                        voltageSpreadMv = o.optNullableInt("voltageSpreadMv"),
                        avgCurrentMa = o.optNullableInt("avgCurrentMa"),
                        tempMinC = o.optNullableDouble("tempMinC")?.toFloat(),
                        tempMaxC = o.optNullableDouble("tempMaxC")?.toFloat(),
                        chargingInterruptions = o.optInt("chargingInterruptions"),
                        chargeCounterDeltaMah = o.optNullableInt("chargeCounterDeltaMah"),
                        findings = fList,
                        severity = runCatching { SectorAnomalySeverity.valueOf(o.optString("severity")) }
                            .getOrDefault(SectorAnomalySeverity.NORMAL),
                        confidence = runCatching { MeasurementConfidence.valueOf(o.optString("confidence")) }
                            .getOrDefault(MeasurementConfidence.NONE),
                        scannedAtMs = o.optNullableLong("scannedAtMs"),
                    ),
                )
            }
        }
        return SurfaceScanSession(
            id = id,
            mode = runCatching { SurfaceScanMode.valueOf(modeName) }.getOrDefault(SurfaceScanMode.QUICK),
            cols = gridCols,
            rows = gridRows,
            currentBlockIndex = currentBlockIndex,
            runState = runCatching { SurfaceScanRunState.valueOf(runStateName) }.getOrDefault(SurfaceScanRunState.PAUSED),
            startedAtMs = startedAtMs,
            updatedAtMs = updatedAtMs,
            elapsedMs = elapsedMs,
            totalObservations = totalObservations,
            blocks = blocks,
            summary = summary,
        )
    }
}
