package com.example.domain.engine

import com.example.data.local.BatteryHistoryEntity
import com.example.domain.model.BatterySamplePoint
import kotlin.math.abs
import kotlin.math.roundToInt

data class BatteryPowerReading(
    val signedWatts: Float,
    val magnitudeWatts: Float,
    val isCharging: Boolean,
)

data class BatteryUsageRateResult(
    val ratePctPerHour: Float?,
    val elapsedMinutes: Int,
    val percentageDelta: Int,
    val isCharging: Boolean,
    val hasSufficientData: Boolean,
)

/**
 * Pure, unit-testable battery electrical power and usage-rate calculations.
 *
 * Formulas:
 * - Instantaneous electrical power: P (W) = V (V) × I (A) = (voltageMv / 1000) × (currentMa / 1000)
 * - Usage / charge rate (%/hr): |ΔSoC%| / (Δtime_ms / 3_600_000)
 *
 * Guards:
 * - Rejects null, zero, or physically implausible voltage/current values.
 * - Requires at least 2 minutes of elapsed timestamped observations and >= 1% change
 *   before computing a usage-rate or time prediction from historical percentage deltas.
 * - Never derives battery health or capacity from unreliable charge-counter readings.
 */
object BatteryUsageCalculator {

    const val MIN_VALID_VOLTAGE_MV = 2_000
    const val MAX_VALID_VOLTAGE_MV = 12_000
    const val MIN_VALID_CURRENT_MA = 1
    const val MAX_VALID_CURRENT_MA = 30_000
    const val MAX_VALID_POWER_WATTS = 250f
    const val MIN_RATE_WINDOW_MS = 120_000L // 2 minutes minimum for %/hr estimate

    fun calculateInstantPower(
        voltageMv: Int?,
        currentMa: Int?,
        isCharging: Boolean,
    ): BatteryPowerReading? {
        if (voltageMv == null || currentMa == null) return null
        if (voltageMv !in MIN_VALID_VOLTAGE_MV..MAX_VALID_VOLTAGE_MV) return null
        val absMa = abs(currentMa)
        if (absMa !in MIN_VALID_CURRENT_MA..MAX_VALID_CURRENT_MA) return null
        val watts = (voltageMv / 1000f) * (absMa / 1000f)
        if (watts <= 0f || watts > MAX_VALID_POWER_WATTS || watts.isNaN() || watts.isInfinite()) return null
        val signed = if (isCharging) watts else -watts
        return BatteryPowerReading(
            signedWatts = signed,
            magnitudeWatts = watts,
            isCharging = isCharging,
        )
    }

    fun calculatePowerSeriesWatts(samples: List<BatterySamplePoint>): List<Float> {
        return samples.mapNotNull { s ->
            val v = s.voltageMv?.roundToInt()
            val i = s.currentMa?.roundToInt()
            calculateInstantPower(v, i, s.isCharging)?.magnitudeWatts
        }
    }

    fun calculateAveragePowerWatts(
        samples: List<BatterySamplePoint>,
        charging: Boolean,
    ): Float? {
        val values = samples
            .filter { it.isCharging == charging }
            .mapNotNull { s ->
                calculateInstantPower(s.voltageMv?.roundToInt(), s.currentMa?.roundToInt(), s.isCharging)?.magnitudeWatts
            }
        return if (values.isNotEmpty()) values.average().toFloat() else null
    }

    fun calculateUsageRate(
        liveSamples: List<BatterySamplePoint>,
        historyRecords: List<BatteryHistoryEntity>,
        isCharging: Boolean,
    ): BatteryUsageRateResult {
        data class Point(val timestampMs: Long, val pct: Int, val charging: Boolean)

        val allSorted = (
            liveSamples.map { Point(it.timestampMs, it.percentage, it.isCharging) } +
                historyRecords.map { Point(it.timestampMs, it.percentage, it.isCharging) }
            )
            .filter { it.pct in 0..100 && it.timestampMs > 0L }
            .sortedBy { it.timestampMs }

        if (allSorted.size < 2) {
            return BatteryUsageRateResult(null, 0, 0, isCharging, hasSufficientData = false)
        }

        // Isolate the most recent contiguous segment matching the current charging state
        val session = mutableListOf<Point>()
        for (idx in allSorted.lastIndex downTo 0) {
            val pt = allSorted[idx]
            if (pt.charging != isCharging) {
                if (session.isNotEmpty()) break else continue
            }
            val prev = session.lastOrNull()
            if (prev != null && (prev.timestampMs - pt.timestampMs) > 30 * 60_000L) break
            session.add(pt)
        }
        if (session.size < 2) {
            return BatteryUsageRateResult(null, 0, 0, isCharging, hasSufficientData = false)
        }

        val first = session.last()
        val last = session.first()
        val elapsedMs = last.timestampMs - first.timestampMs
        if (elapsedMs < MIN_RATE_WINDOW_MS) {
            return BatteryUsageRateResult(
                ratePctPerHour = null,
                elapsedMinutes = (elapsedMs / 60_000L).toInt(),
                percentageDelta = 0,
                isCharging = isCharging,
                hasSufficientData = false,
            )
        }

        val deltaPct = if (isCharging) last.pct - first.pct else first.pct - last.pct
        if (deltaPct <= 0) {
            return BatteryUsageRateResult(
                ratePctPerHour = null,
                elapsedMinutes = (elapsedMs / 60_000L).toInt(),
                percentageDelta = 0,
                isCharging = isCharging,
                hasSufficientData = false,
            )
        }

        val hours = elapsedMs / 3_600_000f
        val rate = (deltaPct / hours).takeIf { it in 0.1f..200f && !it.isNaN() && !it.isInfinite() }
        return BatteryUsageRateResult(
            ratePctPerHour = rate,
            elapsedMinutes = (elapsedMs / 60_000L).toInt(),
            percentageDelta = deltaPct,
            isCharging = isCharging,
            hasSufficientData = rate != null,
        )
    }

    fun estimateTimeMinutesFromRate(
        currentPercentage: Int,
        ratePctPerHour: Float?,
        isCharging: Boolean,
    ): Int? {
        if (ratePctPerHour == null || ratePctPerHour <= 0.1f) return null
        val remainingPct = if (isCharging) (100 - currentPercentage) else currentPercentage
        if (remainingPct <= 0) return null
        val minutes = ((remainingPct / ratePctPerHour) * 60f).roundToInt()
        return minutes.takeIf { it in 1..(if (isCharging) 960 else 6000) }
    }
}
