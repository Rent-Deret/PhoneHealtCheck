package com.example.domain.engine

import com.example.domain.model.BatteryHealthSupplement
import com.example.domain.model.BatterySectorReport
import com.example.domain.model.BatteryTelemetry
import com.example.domain.model.DataSourceType
import com.example.domain.model.MeasurementConfidence
import com.example.domain.model.SectorAnomaly
import com.example.domain.model.SectorAnomalySeverity
import com.example.domain.model.SectorObservation
import com.example.domain.model.SectorRunState
import com.example.domain.model.SectorScanMode
import com.example.domain.model.SectorScanSession
import com.example.domain.model.SectorStatus
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Pure diagnostic engine for PhoneCareCheck's Battery Sector Scanner.
 * Evaluates real BatteryManager observations grouped into 10 virtual SoC ranges (0–100%).
 * Never fabricates measurements or marks a sector Healthy without sufficient real samples.
 */
object BatterySectorDiagnosticEngine {

    const val TOTAL_SECTORS = 10
    const val MIN_OBSERVATIONS_FOR_CLASSIFICATION = 5
    const val HIGH_CONFIDENCE_OBSERVATIONS = 15
    const val MEDIUM_CONFIDENCE_OBSERVATIONS = 8

    fun sectorNumberForSoc(percentage: Int): Int {
        val clamped = percentage.coerceIn(0, 100)
        return when {
            clamped >= 100 -> 10
            else -> (clamped / 10) + 1
        }
    }

    fun socBoundsForSector(sectorNumber: Int): Pair<Int, Int> {
        val s = sectorNumber.coerceIn(1, TOTAL_SECTORS)
        val min = (s - 1) * 10
        val max = s * 10
        return min to max
    }

    fun labelForSector(sectorNumber: Int): String = "Sector %02d".format(sectorNumber.coerceIn(1, TOTAL_SECTORS))

    fun rangeLabelForSector(sectorNumber: Int): String {
        val (min, max) = socBoundsForSector(sectorNumber)
        return "$min–$max%"
    }

    fun observationFromTelemetry(
        telemetry: BatteryTelemetry,
        sessionId: Long = 0L,
    ): SectorObservation {
        return SectorObservation(
            sessionId = sessionId,
            sectorNumber = sectorNumberForSoc(telemetry.percentage),
            timestampMs = telemetry.timestampMs,
            percentage = telemetry.percentage.coerceIn(0, 100),
            voltageMv = telemetry.voltageMv,
            currentMa = telemetry.currentNowMa,
            currentAvgMa = telemetry.currentAvgMa,
            temperatureC = telemetry.temperatureC,
            chargeCounterMah = telemetry.chargeCounterMah,
            isCharging = telemetry.isCharging,
            statusLabel = telemetry.statusLabel,
            plugTypeLabel = telemetry.plugTypeLabel,
            osHealthLabel = telemetry.osHealthLabel,
            cycleCount = telemetry.cycleCount,
        )
    }

    fun evaluateAllSectors(
        observations: List<SectorObservation>,
        activeSectorNumber: Int?,
        runState: SectorRunState,
    ): List<BatterySectorReport> {
        val grouped = observations.groupBy { it.sectorNumber }
        return (1..TOTAL_SECTORS).map { sectorNumber ->
            val list = grouped[sectorNumber].orEmpty().sortedBy { it.timestampMs }
            evaluateSector(
                sectorNumber = sectorNumber,
                observations = list,
                isActiveScanning = runState == SectorRunState.SCANNING && activeSectorNumber == sectorNumber,
                isScanActiveOrPaused = runState == SectorRunState.SCANNING || runState == SectorRunState.PAUSED,
            )
        }
    }

    fun evaluateSector(
        sectorNumber: Int,
        observations: List<SectorObservation>,
        isActiveScanning: Boolean,
        isScanActiveOrPaused: Boolean = false,
    ): BatterySectorReport {
        val (minSoc, maxSoc) = socBoundsForSector(sectorNumber)
        val label = labelForSector(sectorNumber)
        val rangeLabel = rangeLabelForSector(sectorNumber)

        if (observations.isEmpty()) {
            val status = if (isActiveScanning) SectorStatus.SCANNING else SectorStatus.NOT_SCANNED
            return BatterySectorReport(
                sectorNumber = sectorNumber,
                label = label,
                socRangeLabel = rangeLabel,
                minSoc = minSoc,
                maxSoc = maxSoc,
                status = status,
                observationCount = 0,
                avgVoltageMv = null,
                minVoltageMv = null,
                maxVoltageMv = null,
                voltageFluctuationMv = null,
                avgCurrentMa = null,
                avgChargingCurrentMa = null,
                avgDischargingCurrentMa = null,
                currentFluctuationMa = null,
                tempMinC = null,
                tempMaxC = null,
                chargingInterruptions = 0,
                chargeCounterDeltaMah = null,
                estimatedInternalResistanceMohm = null,
                anomalies = emptyList(),
                resultSummary = if (isActiveScanning) {
                    "Collecting first live measurement in $rangeLabel…"
                } else {
                    "Awaiting real observations during normal charging or use."
                },
                confidence = MeasurementConfidence.NONE,
                lastUpdatedMs = null,
            )
        }

        val sorted = observations.sortedBy { it.timestampMs }
        val count = sorted.size

        // Normalize dual-cell series voltage (>5500 mV) to per-cell estimate safely
        val voltages = sorted.mapNotNull { obs ->
            obs.voltageMv?.let { if (it > 5500) it / 2 else it }
        }
        val avgVoltage = if (voltages.isNotEmpty()) voltages.average().roundToInt() else null
        val minVoltage = voltages.minOrNull()
        val maxVoltage = voltages.maxOrNull()
        val voltageSpread = if (minVoltage != null && maxVoltage != null) maxVoltage - minVoltage else null
        val voltageStdDev = if (voltages.size >= 2) stdDev(voltages.map { it.toDouble() }) else 0.0

        val currents = sorted.mapNotNull { it.currentMa }
        val avgCurrent = if (currents.isNotEmpty()) currents.average().roundToInt() else null
        val chargingCurrents = sorted.filter { it.isCharging }.mapNotNull { it.currentMa }
        val dischargingCurrents = sorted.filter { !it.isCharging }.mapNotNull { it.currentMa }
        val avgChargingCurrent = if (chargingCurrents.isNotEmpty()) chargingCurrents.average().roundToInt() else null
        val avgDischargingCurrent = if (dischargingCurrents.isNotEmpty()) dischargingCurrents.average().roundToInt() else null
        val currentSpread = if (currents.size >= 2) {
            (currents.maxOrNull()!! - currents.minOrNull()!!)
        } else null

        val temps = sorted.mapNotNull { it.temperatureC }
        val tempMin = temps.minOrNull()
        val tempMax = temps.maxOrNull()

        val counters = sorted.mapNotNull { it.chargeCounterMah }
        val counterDelta = if (counters.size >= 2) counters.last() - counters.first() else null

        // Count rapid charge-state toggles (interruptions) inside this sector
        var chargingInterruptions = 0
        for (i in 1 until sorted.size) {
            val prev = sorted[i - 1]
            val curr = sorted[i]
            val dtSec = (curr.timestampMs - prev.timestampMs) / 1000.0
            if (dtSec in 0.5..300.0 && prev.isCharging != curr.isCharging) {
                chargingInterruptions++
            }
        }

        // Estimate internal resistance ONLY when reliable paired ΔV/ΔI samples exist
        val estimatedResistanceMohm = estimateInternalResistanceMohm(sorted)

        val confidence = when {
            count >= HIGH_CONFIDENCE_OBSERVATIONS -> MeasurementConfidence.HIGH
            count >= MEDIUM_CONFIDENCE_OBSERVATIONS -> MeasurementConfidence.MEDIUM
            count >= MIN_OBSERVATIONS_FOR_CLASSIFICATION -> MeasurementConfidence.LOW
            else -> MeasurementConfidence.LOW
        }

        val anomalies = mutableListOf<SectorAnomaly>()
        val hasEnoughSamples = count >= MIN_OBSERVATIONS_FOR_CLASSIFICATION

        if (hasEnoughSamples) {
            // 1. OS battery health critical flag (if repeated)
            val abnormalHealthCount = sorted.count {
                it.osHealthLabel.equals("Overheat", true) ||
                    it.osHealthLabel.equals("Over Voltage", true) ||
                    it.osHealthLabel.equals("Dead", true) ||
                    it.osHealthLabel.equals("Unspecified Failure", true)
            }
            if (abnormalHealthCount >= 2) {
                anomalies.add(
                    SectorAnomaly(
                        title = "Abnormal OS Battery Health Flag",
                        severity = SectorAnomalySeverity.CRITICAL,
                        explanation = "Android reported an abnormal battery hardware status across $abnormalHealthCount readings in $rangeLabel.",
                        sourceType = DataSourceType.MANUFACTURER_REPORTED,
                    ),
                )
            }

            // 2. Repeated voltage instability (noise-aware: higher threshold if current fluctuates heavily)
            val highLoadSwing = (currentSpread ?: 0) >= 800
            val instabilityStdThreshold = if (highLoadSwing) 160.0 else 95.0
            val instabilitySpreadThreshold = if (highLoadSwing) 420 else 260
            if (voltages.size >= 4 && (voltageStdDev >= instabilityStdThreshold || (voltageSpread ?: 0) >= instabilitySpreadThreshold)) {
                val severity = if (voltageStdDev >= instabilityStdThreshold * 1.5 || (voltageSpread ?: 0) >= instabilitySpreadThreshold * 1.4) {
                    SectorAnomalySeverity.SEVERE_ANOMALY
                } else {
                    SectorAnomalySeverity.WARNING
                }
                anomalies.add(
                    SectorAnomaly(
                        title = "Repeated Voltage Instability",
                        severity = severity,
                        explanation = "Measured cell voltage varied by ${voltageSpread ?: 0} mV (σ ≈ ${voltageStdDev.roundToInt()} mV) across ${voltages.size} readings in $rangeLabel." +
                            if (highLoadSwing) " Current load also swung by ${currentSpread} mA, which accounts for part of this sag." else "",
                        sourceType = DataSourceType.MEASURED,
                    ),
                )
            }

            // 3. Repeated unusual voltage drops below expected Li-ion SoC curve
            var belowCurveCount = 0
            var aboveCurveCount = 0
            sorted.forEach { obs ->
                val rawV = obs.voltageMv ?: return@forEach
                val v = if (rawV > 5500) rawV / 2 else rawV
                val expected = DiagnosticCoreEngine.expectedLiIonVoltageRangeMv(obs.percentage, obs.isCharging)
                // Account generously for heavy load sag (-180 mV)
                val sagMargin = if (!obs.isCharging && abs(obs.currentMa ?: 0) > 1000) 240 else 160
                if (v < expected.first - sagMargin) belowCurveCount++
                if (v > expected.last + 180) aboveCurveCount++
            }
            if (belowCurveCount >= 3 && belowCurveCount.toFloat() / voltages.size.coerceAtLeast(1) >= 0.4f) {
                anomalies.add(
                    SectorAnomaly(
                        title = "Unusual Voltage Drop vs SoC",
                        severity = if (belowCurveCount >= 5) SectorAnomalySeverity.SEVERE_ANOMALY else SectorAnomalySeverity.WARNING,
                        explanation = "$belowCurveCount of ${voltages.size} readings sat noticeably below the expected Li-ion voltage curve for $rangeLabel. Repeated low voltage can indicate aging impedance or optimistic fuel-gauge calibration.",
                        sourceType = DataSourceType.MEASURED,
                    ),
                )
            } else if (aboveCurveCount >= 3 && aboveCurveCount.toFloat() / voltages.size.coerceAtLeast(1) >= 0.45f) {
                anomalies.add(
                    SectorAnomaly(
                        title = "Elevated Voltage vs SoC",
                        severity = SectorAnomalySeverity.MINOR_DEGRADATION,
                        explanation = "$aboveCurveCount readings measured above the typical curve for $rangeLabel. Common during high-rate charging or immediately after unplugging.",
                        sourceType = DataSourceType.MEASURED,
                    ),
                )
            }

            // 4. Abnormal current fluctuations while steadily charging
            if (chargingCurrents.size >= 4) {
                val absChg = chargingCurrents.map { abs(it) }
                val avgChgAbs = absChg.average()
                val chgSwing = (absChg.maxOrNull() ?: 0) - (absChg.minOrNull() ?: 0)
                if (avgChgAbs > 250 && chgSwing > avgChgAbs * 0.95) {
                    anomalies.add(
                        SectorAnomaly(
                            title = "Unstable Charging Current",
                            severity = SectorAnomalySeverity.WARNING,
                            explanation = "Charging current fluctuated by ~$chgSwing mA around an average of ${avgChgAbs.roundToInt()} mA. Possible causes include active screen load, cable resistance, adapter throttling, or thermal limits.",
                            sourceType = DataSourceType.MEASURED,
                        ),
                    )
                }
            }

            // 5. Unexpected battery percentage drops
            var suddenDropEvents = 0
            for (i in 1 until sorted.size) {
                val prev = sorted[i - 1]
                val curr = sorted[i]
                val dtSec = (curr.timestampMs - prev.timestampMs) / 1000.0
                val drop = prev.percentage - curr.percentage
                if (dtSec in 0.5..90.0 && (drop >= 4 || (curr.isCharging && prev.isCharging && drop >= 2))) {
                    suddenDropEvents++
                }
            }
            if (suddenDropEvents >= 2) {
                anomalies.add(
                    SectorAnomaly(
                        title = "Repeated Sudden SoC Drops",
                        severity = SectorAnomalySeverity.SEVERE_ANOMALY,
                        explanation = "Observed $suddenDropEvents rapid percentage drops within short intervals inside $rangeLabel, suggesting fuel-gauge drift or cell sag.",
                        sourceType = DataSourceType.MEASURED,
                    ),
                )
            } else if (suddenDropEvents == 1) {
                anomalies.add(
                    SectorAnomaly(
                        title = "Single Rapid Percentage Drop",
                        severity = SectorAnomalySeverity.MINOR_DEGRADATION,
                        explanation = "One rapid percentage drop occurred in $rangeLabel. Continued monitoring is needed before treating this as a fault.",
                        sourceType = DataSourceType.MEASURED,
                    ),
                )
            }

            // 6. Abnormal temperature behavior
            if (temps.size >= 2) {
                val highCount = temps.count { it >= 43f }
                val severeTempCount = temps.count { it >= 46f }
                val criticalTempCount = temps.count { it >= 49f }
                val tempRise = (tempMax ?: 0f) - (tempMin ?: 0f)

                when {
                    criticalTempCount >= 2 -> anomalies.add(
                        SectorAnomaly(
                            title = "Critical Battery Temperature",
                            severity = SectorAnomalySeverity.CRITICAL,
                            explanation = "Temperature reached ≥49 °C multiple times (peak ${"%.1f".format(tempMax)} °C) in $rangeLabel. Pause charging or heavy use immediately.",
                            sourceType = DataSourceType.MEASURED,
                        ),
                    )
                    severeTempCount >= 2 -> anomalies.add(
                        SectorAnomaly(
                            title = "Severe Thermal Stress",
                            severity = SectorAnomalySeverity.SEVERE_ANOMALY,
                            explanation = "Temperature sustained ≥46 °C (peak ${"%.1f".format(tempMax)} °C) in $rangeLabel, accelerating cell wear.",
                            sourceType = DataSourceType.MEASURED,
                        ),
                    )
                    highCount >= 2 -> anomalies.add(
                        SectorAnomaly(
                            title = "Elevated Operating Temperature",
                            severity = SectorAnomalySeverity.WARNING,
                            explanation = "Temperature reached ≥43 °C (peak ${"%.1f".format(tempMax)} °C) across multiple samples in $rangeLabel.",
                            sourceType = DataSourceType.MEASURED,
                        ),
                    )
                }
                if (tempRise >= 5f) {
                    anomalies.add(
                        SectorAnomaly(
                            title = "Rapid Temperature Rise",
                            severity = SectorAnomalySeverity.WARNING,
                            explanation = "Battery temperature rose by ${"%.1f".format(tempRise)} °C within $rangeLabel (from ${"%.1f".format(tempMin)} °C to ${"%.1f".format(tempMax)} °C).",
                            sourceType = DataSourceType.MEASURED,
                        ),
                    )
                }
            }

            // 7. Charging interruptions
            if (chargingInterruptions >= 3) {
                anomalies.add(
                    SectorAnomaly(
                        title = "Repeated Charging Interruptions",
                        severity = SectorAnomalySeverity.WARNING,
                        explanation = "Charge state toggled $chargingInterruptions times inside $rangeLabel. Inspect cable/port contact, adapter stability, or charging protection limits.",
                        sourceType = DataSourceType.MEASURED,
                    ),
                )
            }
        }

        // Determine final status strictly from verified sample count & anomalies
        val maxSeverity = anomalies.maxByOrNull { it.severity.weight }?.severity
        val status = when {
            !hasEnoughSamples && isActiveScanning -> SectorStatus.SCANNING
            !hasEnoughSamples -> SectorStatus.INSUFFICIENT_DATA
            maxSeverity == SectorAnomalySeverity.CRITICAL -> SectorStatus.CRITICAL
            maxSeverity == SectorAnomalySeverity.SEVERE_ANOMALY -> SectorStatus.DEGRADED
            maxSeverity == SectorAnomalySeverity.WARNING -> SectorStatus.WARNING
            maxSeverity == SectorAnomalySeverity.MINOR_DEGRADATION -> SectorStatus.WARNING
            isActiveScanning && isScanActiveOrPaused -> SectorStatus.SCANNING
            else -> SectorStatus.HEALTHY
        }

        val summary = when (status) {
            SectorStatus.NOT_SCANNED -> "No observations yet."
            SectorStatus.SCANNING -> "Actively collecting real readings ($count/$MIN_OBSERVATIONS_FOR_CLASSIFICATION min samples for classification)."
            SectorStatus.INSUFFICIENT_DATA -> "Collected $count/$MIN_OBSERVATIONS_FOR_CLASSIFICATION minimum observations. Keep scanning during normal use for a reliable result."
            SectorStatus.HEALTHY -> "Stable voltage, thermal, and current readings across $count observations."
            SectorStatus.WARNING -> anomalies.firstOrNull()?.title ?: "Minor anomaly observed; keep monitoring."
            SectorStatus.DEGRADED -> anomalies.maxByOrNull { it.severity.weight }?.title ?: "Repeated abnormal readings detected."
            SectorStatus.CRITICAL -> anomalies.maxByOrNull { it.severity.weight }?.title ?: "Critical condition observed."
        }

        return BatterySectorReport(
            sectorNumber = sectorNumber,
            label = label,
            socRangeLabel = rangeLabel,
            minSoc = minSoc,
            maxSoc = maxSoc,
            status = status,
            observationCount = count,
            avgVoltageMv = avgVoltage,
            minVoltageMv = minVoltage,
            maxVoltageMv = maxVoltage,
            voltageFluctuationMv = voltageSpread,
            avgCurrentMa = avgCurrent,
            avgChargingCurrentMa = avgChargingCurrent,
            avgDischargingCurrentMa = avgDischargingCurrent,
            currentFluctuationMa = currentSpread,
            tempMinC = tempMin,
            tempMaxC = tempMax,
            chargingInterruptions = chargingInterruptions,
            chargeCounterDeltaMah = counterDelta,
            estimatedInternalResistanceMohm = estimatedResistanceMohm,
            anomalies = anomalies,
            resultSummary = summary,
            confidence = confidence,
            lastUpdatedMs = sorted.last().timestampMs,
        )
    }

    /**
     * Estimates effective DC internal resistance (mΩ) using ΔV / ΔI across closely spaced
     * real paired measurements inside the same SoC sector. Returns null unless data is reliable.
     */
    fun estimateInternalResistanceMohm(observations: List<SectorObservation>): Int? {
        if (observations.size < 4) return null
        val estimates = mutableListOf<Double>()
        for (i in 1 until observations.size) {
            val prev = observations[i - 1]
            val curr = observations[i]
            val dtSec = (curr.timestampMs - prev.timestampMs) / 1000.0
            if (dtSec !in 0.5..30.0) continue
            val v1Raw = prev.voltageMv ?: continue
            val v2Raw = curr.voltageMv ?: continue
            val i1 = prev.currentMa ?: continue
            val i2 = curr.currentMa ?: continue
            val v1 = if (v1Raw > 5500) v1Raw / 2 else v1Raw
            val v2 = if (v2Raw > 5500) v2Raw / 2 else v2Raw
            val dI = abs(i2 - i1)
            val dV = abs(v2 - v1)
            if (dI >= 250 && dV >= 8) {
                // mV / mA * 1000 = mΩ
                val mohm = (dV.toDouble() / dI.toDouble()) * 1000.0
                if (mohm in 15.0..800.0) {
                    estimates.add(mohm)
                }
            }
        }
        return if (estimates.size >= 2) estimates.average().roundToInt() else null
    }

    fun buildHealthSupplement(
        sectors: List<BatterySectorReport>,
        observations: List<SectorObservation>,
    ): BatteryHealthSupplement {
        val evaluated = sectors.filter {
            it.status != SectorStatus.NOT_SCANNED &&
                it.status != SectorStatus.INSUFFICIENT_DATA &&
                it.status != SectorStatus.SCANNING
        }
        val voltageUnstable = evaluated.count { sector ->
            sector.anomalies.any { it.title.contains("Voltage", true) }
        }
        val voltageStabilityLabel = when {
            evaluated.isEmpty() -> "Insufficient Data"
            voltageUnstable == 0 -> "Stable"
            voltageUnstable <= 2 -> "Moderate Variation"
            else -> "Unstable Across Ranges"
        }

        val chargingAnomalies = evaluated.count { sector ->
            sector.anomalies.any { it.title.contains("Charging", true) }
        }
        val hasChargingSamples = observations.any { it.isCharging && it.currentMa != null }
        val chargingConsistencyLabel = when {
            !hasChargingSamples -> "No Charging Current Data"
            chargingAnomalies == 0 -> "Consistent"
            else -> "Fluctuations Noted ($chargingAnomalies sector(s))"
        }

        val dischargingAnomalies = evaluated.count { sector ->
            sector.anomalies.any { it.title.contains("Drop", true) }
        }
        val hasDischargingSamples = observations.any { !it.isCharging }
        val dischargingConsistencyLabel = when {
            !hasDischargingSamples -> "No Discharging Data"
            dischargingAnomalies == 0 -> "Consistent"
            else -> "Drops Noted ($dischargingAnomalies sector(s))"
        }

        val resistances = sectors.mapNotNull { it.estimatedInternalResistanceMohm }
        val avgResistance = if (resistances.isNotEmpty()) resistances.average().roundToInt() else null

        val jumpCount = evaluated.count { sector ->
            sector.anomalies.any { it.title.contains("SoC Drop", true) || it.title.contains("Percentage", true) }
        }
        val percentageConsistencyLabel = when {
            evaluated.isEmpty() -> "Insufficient Data"
            jumpCount == 0 -> "Consistent"
            else -> "Drift Signals ($jumpCount sector(s))"
        }

        val degradationNote = when {
            evaluated.isEmpty() -> "Collect ≥5 real observations in at least one sector to supplement Battery Health."
            avgResistance != null && avgResistance >= 260 -> "Elevated estimated internal impedance (~$avgResistance mΩ) may indicate cell aging."
            voltageUnstable >= 2 || dischargingAnomalies >= 2 -> "Multiple sectors showed voltage/percentage anomalies; monitor capacity wear."
            else -> "No supplemental sector-level degradation markers detected so far."
        }

        return BatteryHealthSupplement(
            voltageStabilityLabel = voltageStabilityLabel,
            chargingConsistencyLabel = chargingConsistencyLabel,
            dischargingConsistencyLabel = dischargingConsistencyLabel,
            capacityDegradationNote = degradationNote,
            estimatedInternalResistanceMohm = avgResistance,
            percentageConsistencyLabel = percentageConsistencyLabel,
            observedSectorCount = evaluated.size,
        )
    }

    fun buildSessionSnapshot(
        mode: SectorScanMode,
        startedAtMs: Long,
        endedAtMs: Long,
        observations: List<SectorObservation>,
        sectors: List<BatterySectorReport>,
    ): SectorScanSession {
        val completed = sectors.count {
            it.status in setOf(
                SectorStatus.HEALTHY,
                SectorStatus.WARNING,
                SectorStatus.DEGRADED,
                SectorStatus.CRITICAL,
            )
        }
        val warnings = sectors.count { it.status == SectorStatus.WARNING }
        val anomalies = sectors.count { it.status == SectorStatus.DEGRADED || it.status == SectorStatus.CRITICAL }
        val supplement = buildHealthSupplement(sectors, observations)
        val summary = when {
            completed == 0 -> "Collected ${observations.size} real observation(s). More samples are needed to classify sectors."
            anomalies > 0 -> "$completed/10 sectors evaluated · $anomalies degraded/critical, $warnings warning(s)."
            warnings > 0 -> "$completed/10 sectors evaluated · $warnings warning(s) noted."
            else -> "$completed/10 sectors evaluated · All evaluated ranges look healthy."
        }
        return SectorScanSession(
            mode = mode,
            startedAtMs = startedAtMs,
            endedAtMs = endedAtMs,
            durationMs = (endedAtMs - startedAtMs).coerceAtLeast(0L),
            completedSectors = completed,
            warningSectors = warnings,
            anomalySectors = anomalies,
            totalObservations = observations.size,
            summary = summary,
            sectors = sectors,
            supplement = supplement,
        )
    }

    private fun stdDev(values: List<Double>): Double {
        if (values.size < 2) return 0.0
        val mean = values.average()
        val variance = values.sumOf { (it - mean) * (it - mean) } / values.size
        return sqrt(variance)
    }
}
