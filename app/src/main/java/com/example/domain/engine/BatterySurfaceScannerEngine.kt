package com.example.domain.engine

import com.example.domain.model.MeasurementConfidence
import com.example.domain.model.SectorAnomalySeverity
import com.example.domain.model.SectorObservation
import com.example.domain.model.SurfaceBlockStatus
import com.example.domain.model.SurfaceScanBlock
import com.example.domain.model.SurfaceScanMode
import com.example.domain.model.SurfaceScanRunState
import com.example.domain.model.SurfaceScanSession
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Sequential HDD-style Battery Surface Scanner engine.
 * Maps a dense grid (e.g., 20x20 = 400 virtual diagnostic blocks) linearly across 0–100% SoC.
 * NEVER fabricates measurements or marks blocks Normal without sufficient valid real samples.
 */
object BatterySurfaceScannerEngine {

    const val DEFAULT_COLS = 20
    const val DEFAULT_ROWS = 20

    // Minimum valid observations required in a block's SoC window to avoid false healthy labels
    const val MIN_SAMPLES_FOR_EVALUATION = 2
    const val MEDIUM_CONFIDENCE_SAMPLES = 5
    const val HIGH_CONFIDENCE_SAMPLES = 10

    fun createEmptyGrid(
        cols: Int = DEFAULT_COLS,
        rows: Int = DEFAULT_ROWS,
    ): List<SurfaceScanBlock> {
        val safeCols = cols.coerceIn(8, 25)
        val safeRows = rows.coerceIn(8, 25)
        val total = safeCols * safeRows
        val span = 100f / total.toFloat()
        return (0 until total).map { index ->
            val r = index / safeCols
            val c = index % safeCols
            val minSoc = index * span
            val maxSoc = if (index == total - 1) 100f else (index + 1) * span
            SurfaceScanBlock(
                blockId = index + 1,
                row = r,
                col = c,
                minSoc = minSoc,
                maxSoc = maxSoc,
                status = SurfaceBlockStatus.NOT_SCANNED,
            )
        }
    }

    /**
     * Filters out physically impossible sensor glitch values (noise filtering)
     * without inventing replacement data.
     */
    fun filterValidObservations(observations: List<SectorObservation>): List<SectorObservation> {
        return observations.filter { obs ->
            val pctOk = obs.percentage in 0..100
            val vOk = obs.voltageMv == null || obs.voltageMv in 2000..12_000
            val iOk = obs.currentMa == null || abs(obs.currentMa) <= 30_000
            val tOk = obs.temperatureC == null || obs.temperatureC in -20f..85f
            pctOk && vOk && iOk && tOk
        }
    }

    /**
     * Matches real observations to a block's SoC range (inclusive on integer percentage boundaries
     * with a tiny +/- 0.05% float guard so 100% cleanly lands in the last block).
     */
    fun observationsForBlock(
        block: SurfaceScanBlock,
        validObservations: List<SectorObservation>,
    ): List<SectorObservation> {
        val isLast = block.maxSoc >= 99.99f
        return validObservations.filter { obs ->
            val pct = obs.percentage.toFloat()
            val insideDirect = if (isLast) {
                pct >= block.minSoc - 0.05f && pct <= 100f
            } else {
                pct >= block.minSoc - 0.05f && pct < block.maxSoc
            }
            insideDirect
        }
    }

    /**
     * For fine grids (e.g., 400 blocks = 0.25% each) where Android only reports integer % SoC (0..100),
     * we slice the valid observations recorded at that integer SoC percentage into deterministic
     * sequential time-windows across the blocks sharing that integer percentage so each block
     * represents a genuine diagnostic sampling window (NEVER random or duplicated fake healthy data).
     */
    fun observationsForWindowBlock(
        block: SurfaceScanBlock,
        totalBlocks: Int,
        validObservations: List<SectorObservation>,
    ): List<SectorObservation> {
        val socFloor = block.minSoc.toInt().coerceIn(0, 100)
        val samePct = validObservations
            .filter { obs ->
                if (block.maxSoc >= 99.99f && obs.percentage == 100) true
                else obs.percentage == socFloor
            }
            .sortedBy { it.timestampMs }

        if (samePct.isEmpty()) return emptyList()

        val blocksPerPercent = (totalBlocks / 100f).coerceAtLeast(1f)
        val slotIndex = ((block.minSoc - socFloor) * blocksPerPercent).roundToInt().coerceAtLeast(0)
        val slotsCount = blocksPerPercent.roundToInt().coerceAtLeast(1)

        if (slotsCount <= 1) return samePct

        // Distribute genuine chronological observations into non-overlapping sampling windows
        // If there are fewer observations than slots, later slots honestly stay empty (Insufficient Data)
        val perSlot = samePct.size / slotsCount
        if (perSlot == 0) {
            return if (slotIndex < samePct.size) listOf(samePct[slotIndex]) else emptyList()
        }
        val start = slotIndex * perSlot
        val end = if (slotIndex == slotsCount - 1) samePct.size else (start + perSlot).coerceAtMost(samePct.size)
        return if (start < end) samePct.subList(start, end) else emptyList()
    }

    /**
     * Evaluates a single virtual diagnostic block strictly from real observations.
     */
    fun evaluateBlock(
        block: SurfaceScanBlock,
        windowObservations: List<SectorObservation>,
        nowMs: Long = System.currentTimeMillis(),
    ): SurfaceScanBlock {
        if (windowObservations.isEmpty()) {
            return block.copy(
                status = SurfaceBlockStatus.INSUFFICIENT_DATA,
                observationCount = 0,
                avgVoltageMv = null,
                minVoltageMv = null,
                maxVoltageMv = null,
                voltageSpreadMv = null,
                avgCurrentMa = null,
                tempMinC = null,
                tempMaxC = null,
                chargingInterruptions = 0,
                chargeCounterDeltaMah = null,
                findings = listOf("No real BatteryManager observations collected inside this sampling window."),
                severity = SectorAnomalySeverity.NORMAL,
                confidence = MeasurementConfidence.NONE,
                scannedAtMs = nowMs,
            )
        }

        val sorted = windowObservations.sortedBy { it.timestampMs }
        val count = sorted.size

        // Normalize dual-cell series packs (>5500 mV) to single-cell equivalent
        val voltages = sorted.mapNotNull { obs ->
            obs.voltageMv?.let { if (it > 5500) it / 2 else it }
        }
        val avgVoltage = if (voltages.isNotEmpty()) voltages.average().roundToInt() else null
        val minVoltage = voltages.minOrNull()
        val maxVoltage = voltages.maxOrNull()
        val spreadMv = if (minVoltage != null && maxVoltage != null) maxVoltage - minVoltage else null
        val stdMv = if (voltages.size >= 2) stdDev(voltages.map { it.toDouble() }) else 0.0

        val currents = sorted.mapNotNull { it.currentMa }
        val avgCurrent = if (currents.isNotEmpty()) currents.average().roundToInt() else null
        val currentSpread = if (currents.size >= 2) currents.maxOrNull()!! - currents.minOrNull()!! else 0

        val temps = sorted.mapNotNull { it.temperatureC }
        val tempMin = temps.minOrNull()
        val tempMax = temps.maxOrNull()

        val counters = sorted.mapNotNull { it.chargeCounterMah }
        val counterDelta = if (counters.size >= 2) counters.last() - counters.first() else null

        var interruptions = 0
        for (i in 1 until sorted.size) {
            val prev = sorted[i - 1]
            val curr = sorted[i]
            val dtSec = (curr.timestampMs - prev.timestampMs) / 1000.0
            if (dtSec in 0.5..300.0 && prev.isCharging != curr.isCharging) interruptions++
        }

        val confidence = when {
            count >= HIGH_CONFIDENCE_SAMPLES -> MeasurementConfidence.HIGH
            count >= MEDIUM_CONFIDENCE_SAMPLES -> MeasurementConfidence.MEDIUM
            count >= MIN_SAMPLES_FOR_EVALUATION -> MeasurementConfidence.LOW
            else -> MeasurementConfidence.NONE
        }

        if (count < MIN_SAMPLES_FOR_EVALUATION) {
            return block.copy(
                status = SurfaceBlockStatus.INSUFFICIENT_DATA,
                observationCount = count,
                avgVoltageMv = avgVoltage,
                minVoltageMv = minVoltage,
                maxVoltageMv = maxVoltage,
                voltageSpreadMv = spreadMv,
                avgCurrentMa = avgCurrent,
                tempMinC = tempMin,
                tempMaxC = tempMax,
                chargingInterruptions = interruptions,
                chargeCounterDeltaMah = counterDelta,
                findings = listOf(
                    "Only $count sample collected (needs ≥$MIN_SAMPLES_FOR_EVALUATION valid observations before assigning Normal/Anomaly).",
                ),
                severity = SectorAnomalySeverity.NORMAL,
                confidence = MeasurementConfidence.LOW,
                scannedAtMs = nowMs,
            )
        }

        val findings = mutableListOf<String>()
        var maxSeverity = SectorAnomalySeverity.NORMAL

        fun bumpSeverity(s: SectorAnomalySeverity) {
            if (s.weight > maxSeverity.weight) maxSeverity = s
        }

        // 1. Abnormal OS hardware health flags
        val badOsFlags = sorted.count {
            it.osHealthLabel.equals("Overheat", true) ||
                it.osHealthLabel.equals("Over Voltage", true) ||
                it.osHealthLabel.equals("Dead", true) ||
                it.osHealthLabel.equals("Unspecified Failure", true)
        }
        if (badOsFlags >= 1) {
            findings.add("OS reported abnormal battery health flag ($badOsFlags reading(s)).")
            bumpSeverity(if (badOsFlags >= 2) SectorAnomalySeverity.CRITICAL else SectorAnomalySeverity.SEVERE_ANOMALY)
        }

        // 2. Voltage stability adjusted for external load current swings
        val highLoadSwing = currentSpread >= 800
        val spreadWarn = if (highLoadSwing) 340 else 190
        val spreadSig = if (highLoadSwing) 520 else 320
        val stdWarn = if (highLoadSwing) 140.0 else 80.0
        if (voltages.size >= 2 && spreadMv != null) {
            when {
                spreadMv >= spreadSig || stdMv >= stdWarn * 1.6 -> {
                    findings.add("High voltage fluctuation (${spreadMv} mV spread, σ≈${stdMv.roundToInt()} mV)" +
                        if (highLoadSwing) " even after accounting for ${currentSpread} mA load swing." else ".")
                    bumpSeverity(SectorAnomalySeverity.SEVERE_ANOMALY)
                }
                spreadMv >= spreadWarn || stdMv >= stdWarn -> {
                    findings.add("Moderate voltage fluctuation (${spreadMv} mV spread)." +
                        if (highLoadSwing) " Note: current load shifted by ${currentSpread} mA." else "")
                    bumpSeverity(SectorAnomalySeverity.WARNING)
                }
            }
        }

        // 3. Voltage vs expected Li-ion SoC curve (load-sag compensated)
        val outOfCurveLow = sorted.count { obs ->
            val rawV = obs.voltageMv ?: return@count false
            val v = if (rawV > 5500) rawV / 2 else rawV
            val expected = DiagnosticCoreEngine.expectedLiIonVoltageRangeMv(obs.percentage, obs.isCharging)
            val sagMargin = if (!obs.isCharging && abs(obs.currentMa ?: 0) > 1000) 240 else 160
            v < expected.first - sagMargin
        }
        if (outOfCurveLow >= 2) {
            findings.add("Measured voltage dipped below expected curve in $outOfCurveLow of ${voltages.size} samples.")
            bumpSeverity(if (outOfCurveLow >= 4) SectorAnomalySeverity.SEVERE_ANOMALY else SectorAnomalySeverity.WARNING)
        }

        // 4. Current instability while charging
        val chgCurrents = sorted.filter { it.isCharging }.mapNotNull { it.currentMa?.let { c -> abs(c) } }
        if (chgCurrents.size >= 3) {
            val avgAbs = chgCurrents.average()
            val swing = (chgCurrents.maxOrNull() ?: 0) - (chgCurrents.minOrNull() ?: 0)
            if (avgAbs > 250 && swing > avgAbs * 0.95) {
                findings.add("Charging current fluctuated by ~$swing mA (avg ${avgAbs.roundToInt()} mA).")
                bumpSeverity(SectorAnomalySeverity.MINOR_DEGRADATION)
            }
        }

        // 5. Temperature behavior
        if (temps.isNotEmpty()) {
            val peak = tempMax ?: 0f
            val rise = (tempMax ?: 0f) - (tempMin ?: 0f)
            when {
                peak >= 48f -> {
                    findings.add("Critical battery temperature observed (peak ${"%.1f".format(peak)} °C).")
                    bumpSeverity(SectorAnomalySeverity.CRITICAL)
                }
                peak >= 45f -> {
                    findings.add("Severe operating temperature observed (peak ${"%.1f".format(peak)} °C).")
                    bumpSeverity(SectorAnomalySeverity.SEVERE_ANOMALY)
                }
                peak >= 42f -> {
                    findings.add("Elevated temperature observed (peak ${"%.1f".format(peak)} °C).")
                    bumpSeverity(SectorAnomalySeverity.WARNING)
                }
                peak <= 5f -> {
                    findings.add("Cold temperature (${"%.1f".format(peak)} °C) increases cell resistance temporarily.")
                    bumpSeverity(SectorAnomalySeverity.MINOR_DEGRADATION)
                }
            }
            if (rise >= 4.5f) {
                findings.add("Rapid temperature rise (+${"%.1f".format(rise)} °C) within this window.")
                bumpSeverity(SectorAnomalySeverity.WARNING)
            }
        }

        // 6. Charging interruptions
        if (interruptions >= 2) {
            findings.add("Charge state interrupted $interruptions times inside this sampling window.")
            bumpSeverity(SectorAnomalySeverity.WARNING)
        }

        val status = when (maxSeverity) {
            SectorAnomalySeverity.NORMAL -> SurfaceBlockStatus.NORMAL
            SectorAnomalySeverity.MINOR_DEGRADATION -> SurfaceBlockStatus.MINOR_ANOMALY
            SectorAnomalySeverity.WARNING -> SurfaceBlockStatus.SIGNIFICANT_ANOMALY
            SectorAnomalySeverity.SEVERE_ANOMALY,
            SectorAnomalySeverity.CRITICAL,
            -> SurfaceBlockStatus.SEVERE_ANOMALY
        }

        if (findings.isEmpty()) {
            findings.add("Stable voltage, current, and temperature across $count real observations.")
        }

        return block.copy(
            status = status,
            observationCount = count,
            avgVoltageMv = avgVoltage,
            minVoltageMv = minVoltage,
            maxVoltageMv = maxVoltage,
            voltageSpreadMv = spreadMv,
            avgCurrentMa = avgCurrent,
            tempMinC = tempMin,
            tempMaxC = tempMax,
            chargingInterruptions = interruptions,
            chargeCounterDeltaMah = counterDelta,
            findings = findings,
            severity = maxSeverity,
            confidence = confidence,
            scannedAtMs = nowMs,
        )
    }

    fun buildSummary(session: SurfaceScanSession): String {
        val evaluatedWithData = session.normalBlocks + session.minorBlocks + session.significantBlocks + session.severeBlocks
        return when {
            session.completedBlocks == 0 -> "Ready to scan ${session.totalBlocks} virtual blocks."
            evaluatedWithData == 0 -> "Processed ${session.completedBlocks}/${session.totalBlocks} blocks; all need more real samples (Insufficient Data)."
            session.severeBlocks > 0 -> "${session.completedBlocks}/${session.totalBlocks} processed · ${session.severeBlocks} severe, ${session.significantBlocks} significant, ${session.minorBlocks} minor."
            session.significantBlocks > 0 || session.minorBlocks > 0 -> "${session.completedBlocks}/${session.totalBlocks} processed · ${session.normalBlocks} normal, ${session.significantBlocks + session.minorBlocks} anomaly/warning(s)."
            else -> "${session.completedBlocks}/${session.totalBlocks} processed · ${session.normalBlocks} normal, ${session.insufficientBlocks} awaiting more samples."
        }
    }

    fun createNewSession(
        mode: SurfaceScanMode,
        cols: Int = DEFAULT_COLS,
        rows: Int = DEFAULT_ROWS,
        nowMs: Long = System.currentTimeMillis(),
    ): SurfaceScanSession {
        val blocks = createEmptyGrid(cols, rows)
        val base = SurfaceScanSession(
            mode = mode,
            cols = cols,
            rows = rows,
            currentBlockIndex = 0,
            runState = SurfaceScanRunState.IDLE,
            startedAtMs = nowMs,
            updatedAtMs = nowMs,
            elapsedMs = 0L,
            totalObservations = 0,
            blocks = blocks,
        )
        return base.copy(summary = buildSummary(base))
    }

    private fun stdDev(values: List<Double>): Double {
        if (values.size < 2) return 0.0
        val mean = values.average()
        val variance = values.sumOf { (it - mean) * (it - mean) } / values.size
        return sqrt(variance)
    }
}
