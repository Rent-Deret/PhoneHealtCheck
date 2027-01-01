package com.example.domain.engine

import com.example.domain.model.BatteryHealthCalculation
import com.example.domain.model.ChargeCounterValidation
import com.example.domain.model.DataSourceType
import com.example.domain.model.SectorObservation
import com.example.domain.model.SourceConfidence
import com.example.domain.model.ValueValidity
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Strict, transparent battery validation & health formula engine.
 *
 * Non-negotiable reliability rules:
 * - Rejects implausible charge counters (e.g., 1 mAh on a 5000 mAh pack) instead of reporting 0.02% health.
 * - Never treats instantaneous charge_counter as full-charge capacity (FCC).
 * - Applies (Full Charge Capacity / Design Capacity) * 100 only when both values are trustworthy.
 * - Reports "Battery Health: Insufficient Reliable Data" instead of fabricating a percentage.
 */
object BatteryHealthCalculator {

    const val INSUFFICIENT_HEALTH_LABEL = "Battery Health: Insufficient Reliable Data"
    const val MIN_VALID_CAPACITY_MAH = 800
    const val MAX_VALID_CAPACITY_MAH = 15_000

    /**
     * Validates a raw BatteryManager / kernel charge_counter reading (µAh or OEM-scaled mAh).
     */
    fun validateChargeCounter(
        rawValue: Long?,
        percentage: Int,
        designCapacityMah: Int?,
    ): ChargeCounterValidation {
        if (rawValue == null || rawValue == Long.MIN_VALUE || rawValue == Long.MAX_VALUE || rawValue == Int.MAX_VALUE.toLong()) {
            return ChargeCounterValidation(
                rawValue = rawValue,
                convertedMah = null,
                validity = ValueValidity.UNSUPPORTED,
                unitDetected = "None",
                explanation = "Charge counter property is not exposed by this device kernel/firmware.",
            )
        }
        if (rawValue <= 0L) {
            return ChargeCounterValidation(
                rawValue = rawValue,
                convertedMah = null,
                validity = ValueValidity.UNAVAILABLE,
                unitDetected = "Unknown",
                explanation = "Reported charge counter is $rawValue (zero or negative), which indicates an unsupported or invalid fuel-gauge register.",
            )
        }

        // Android specification uses µAh (typically 50,000 .. 15,000,000 µAh).
        // A few OEM kernels mistakenly report mAh directly (e.g. 1,500 .. 12,000),
        // so we interpret values in 1..15,000 strictly with a tight plausibility check.
        val (mah, unit) = when {
            rawValue > 15_000L -> ((rawValue / 1000L).toInt() to "µAh → mAh")
            else -> (rawValue.toInt() to "raw value (ambiguous µAh/mAh)")
        }

        val referenceDesign = designCapacityMah?.takeIf { it in MIN_VALID_CAPACITY_MAH..MAX_VALID_CAPACITY_MAH }
        if (mah < 50 && percentage >= 10) {
            val detail = if (referenceDesign != null) {
                "Reported counter ($mah mAh) is physically implausible at $percentage% for a ~$referenceDesign mAh battery."
            } else {
                "Reported counter ($mah mAh) is physically implausible at $percentage% SoC."
            }
            return ChargeCounterValidation(
                rawValue = rawValue,
                convertedMah = mah,
                validity = ValueValidity.SUSPICIOUS_OR_UNRELIABLE,
                unitDetected = unit,
                explanation = "$detail Excluded from battery health calculations.",
            )
        }

        if (referenceDesign != null && percentage >= 25) {
            val expectedMah = referenceDesign * (percentage / 100f)
            val expectedMinMah = expectedMah * 0.45f
            val expectedMaxMah = referenceDesign * 1.35f
            if (mah < expectedMinMah || mah > expectedMaxMah) {
                return ChargeCounterValidation(
                    rawValue = rawValue,
                    convertedMah = mah,
                    validity = ValueValidity.SUSPICIOUS_OR_UNRELIABLE,
                    unitDetected = unit,
                    explanation = "Charge counter ($rawValue raw / $mah mAh) diverges far from expected ~${expectedMah.roundToInt()} mAh at $percentage% (design ~$referenceDesign mAh). Excluded from health calculation.",
                )
            }
        }

        if (mah > MAX_VALID_CAPACITY_MAH * 2) {
            return ChargeCounterValidation(
                rawValue = rawValue,
                convertedMah = mah,
                validity = ValueValidity.SUSPICIOUS_OR_UNRELIABLE,
                unitDetected = unit,
                explanation = "Converted charge counter ($mah mAh) exceeds plausible smartphone battery capacity.",
            )
        }

        return ChargeCounterValidation(
            rawValue = rawValue,
            convertedMah = mah,
            validity = ValueValidity.VALID,
            unitDetected = unit,
            explanation = "Charge counter ($mah mAh) passed plausibility validation at $percentage% SoC.",
        )
    }

    /**
     * Converts kernel µAh/mAh capacity values (such as charge_full or charge_full_design) into mAh
     * strictly if physically plausible.
     */
    fun normalizeCapacityToMah(raw: Long?): Int? {
        if (raw == null || raw <= 0L) return null
        val mah = if (raw > 20_000L) (raw / 1000L).toInt() else raw.toInt()
        return mah.takeIf { it in MIN_VALID_CAPACITY_MAH..MAX_VALID_CAPACITY_MAH }
    }

    /**
     * Adaptive historical capacity estimation using multiple real observations collected across
     * charging sessions (requires at least 4 distinct % increments spanning >= 20% SoC).
     */
    fun estimateFullCapacityFromHistory(
        observations: List<SectorObservation>,
        designCapacityMah: Int?,
    ): Int? {
        val valid = observations
            .filter { obs ->
                obs.percentage in 10..100 &&
                    obs.chargeCounterMah != null &&
                    obs.chargeCounterMah >= 250
            }
            .sortedBy { it.timestampMs }

        if (valid.size < 4) return null

        // Strategy 1: Δcharge_counter / ΔSoC across rising charging pairs (>= 15% span)
        val sessionEstimates = mutableListOf<Float>()
        for (i in 0 until valid.size) {
            for (j in i + 1 until valid.size) {
                val a = valid[i]
                val b = valid[j]
                val dtHours = (b.timestampMs - a.timestampMs) / 3_600_000.0
                if (dtHours !in 0.05..12.0) continue
                val dPct = b.percentage - a.percentage
                val dMah = (b.chargeCounterMah ?: 0) - (a.chargeCounterMah ?: 0)
                if (dPct >= 15 && dMah >= 200) {
                    val fcc = dMah / (dPct / 100f)
                    if (isPlausibleFcc(fcc, designCapacityMah)) {
                        sessionEstimates.add(fcc)
                    }
                }
            }
        }

        // Strategy 2: Integrated charging current (∫|I|dt / ΔSoC) when current sensors exist
        if (sessionEstimates.isEmpty()) {
            val chargingSeq = observations
                .filter { it.isCharging && it.currentMa != null && abs(it.currentMa) in 100..15_000 && it.percentage in 10..99 }
                .sortedBy { it.timestampMs }
            if (chargingSeq.size >= 4) {
                var integratedMah = 0.0
                var totalDeltaPct = 0
                for (i in 1 until chargingSeq.size) {
                    val prev = chargingSeq[i - 1]
                    val curr = chargingSeq[i]
                    val dtHours = (curr.timestampMs - prev.timestampMs) / 3_600_000.0
                    if (dtHours in 0.0005..0.15) {
                        val avgI = (abs(prev.currentMa!!) + abs(curr.currentMa!!)) / 2.0
                        integratedMah += avgI * dtHours
                        totalDeltaPct += (curr.percentage - prev.percentage)
                    }
                }
                if (totalDeltaPct >= 18 && integratedMah >= 250.0) {
                    val fcc = (integratedMah / (totalDeltaPct / 100.0)).toFloat()
                    if (isPlausibleFcc(fcc, designCapacityMah)) {
                        sessionEstimates.add(fcc)
                    }
                }
            }
        }

        if (sessionEstimates.isEmpty()) return null
        val sorted = sessionEstimates.sorted()
        val median = sorted[sorted.size / 2]
        return median.roundToInt().takeIf { it in MIN_VALID_CAPACITY_MAH..MAX_VALID_CAPACITY_MAH }
    }

    /**
     * Computes Battery Health (%) and Degradation (%) using:
     *   Battery Health (%) = (Full Charge Capacity / Design Capacity) × 100
     *   Battery Degradation (%) = 100 - Battery Health (%)
     *
     * Never uses instantaneous charge counter as FCC.
     */
    fun calculateHealth(
        measuredFullChargeMah: Int?,
        estimatedFullChargeMah: Int?,
        designCapacityMah: Int?,
        isPresent: Boolean,
    ): BatteryHealthCalculation {
        if (!isPresent) {
            return BatteryHealthCalculation(
                measuredFullChargeMah = null,
                estimatedFullChargeMah = null,
                designCapacityMah = designCapacityMah,
                healthPercent = null,
                degradationPercent = null,
                isMeasuredHealth = false,
                hasReliableHealth = false,
                displayStatus = INSUFFICIENT_HEALTH_LABEL,
                explanation = "No battery reported as present by Android BatteryManager.",
                source = DataSourceType.UNSUPPORTED,
                confidence = SourceConfidence.UNAVAILABLE,
            )
        }

        val validDesign = designCapacityMah?.takeIf { it in MIN_VALID_CAPACITY_MAH..MAX_VALID_CAPACITY_MAH }
        val validMeasuredFcc = measuredFullChargeMah?.takeIf {
            it in MIN_VALID_CAPACITY_MAH..MAX_VALID_CAPACITY_MAH &&
                (validDesign == null || it in (validDesign * 0.35f).roundToInt()..(validDesign * 1.15f).roundToInt())
        }

        if (validMeasuredFcc != null && validDesign != null) {
            val healthPct = ((validMeasuredFcc.toFloat() / validDesign.toFloat()) * 100f).coerceIn(0f, 100f)
            val degradationPct = (100f - healthPct).coerceIn(0f, 100f)
            return BatteryHealthCalculation(
                measuredFullChargeMah = validMeasuredFcc,
                estimatedFullChargeMah = estimatedFullChargeMah,
                designCapacityMah = validDesign,
                healthPercent = healthPct,
                degradationPercent = degradationPct,
                isMeasuredHealth = true,
                hasReliableHealth = true,
                displayStatus = "%.1f%% (Measured FCC)".format(healthPct),
                explanation = "Computed from kernel full-charge capacity ($validMeasuredFcc mAh) ÷ design capacity ($validDesign mAh).",
                source = DataSourceType.MEASURED,
                confidence = SourceConfidence.HIGH,
            )
        }

        val validEstFcc = estimatedFullChargeMah?.takeIf {
            it in MIN_VALID_CAPACITY_MAH..MAX_VALID_CAPACITY_MAH &&
                (validDesign == null || it in (validDesign * 0.35f).roundToInt()..(validDesign * 1.15f).roundToInt())
        }
        if (validEstFcc != null && validDesign != null) {
            val healthPct = ((validEstFcc.toFloat() / validDesign.toFloat()) * 100f).coerceIn(0f, 100f)
            val degradationPct = (100f - healthPct).coerceIn(0f, 100f)
            return BatteryHealthCalculation(
                measuredFullChargeMah = null,
                estimatedFullChargeMah = validEstFcc,
                designCapacityMah = validDesign,
                healthPercent = healthPct,
                degradationPercent = degradationPct,
                isMeasuredHealth = false,
                hasReliableHealth = true,
                displayStatus = "~%.1f%% (Estimated)".format(healthPct),
                explanation = "Estimated from repeated historical charging observations ($validEstFcc mAh est. ÷ $validDesign mAh design). Not a direct hardware FCC register.",
                source = DataSourceType.ESTIMATED,
                confidence = SourceConfidence.LOW,
            )
        }

        val missingReason = when {
            validDesign == null && validMeasuredFcc == null ->
                "Neither full-charge capacity nor design capacity is reliably exposed by this device."
            validMeasuredFcc == null ->
                "Kernel full-charge capacity (charge_full) is unavailable or restricted, and insufficient historical charging sessions exist yet."
            else ->
                "Design capacity could not be determined reliably to compute a health ratio."
        }
        return BatteryHealthCalculation(
            measuredFullChargeMah = validMeasuredFcc,
            estimatedFullChargeMah = validEstFcc,
            designCapacityMah = validDesign,
            healthPercent = null,
            degradationPercent = null,
            isMeasuredHealth = false,
            hasReliableHealth = false,
            displayStatus = INSUFFICIENT_HEALTH_LABEL,
            explanation = "$missingReason Instantaneous charge_counter is never substituted as full-charge capacity.",
            source = DataSourceType.UNSUPPORTED,
            confidence = SourceConfidence.UNAVAILABLE,
        )
    }

    private fun isPlausibleFcc(fccMah: Float, designMah: Int?): Boolean {
        if (fccMah !in MIN_VALID_CAPACITY_MAH.toFloat()..MAX_VALID_CAPACITY_MAH.toFloat()) return false
        return if (designMah != null && designMah in MIN_VALID_CAPACITY_MAH..MAX_VALID_CAPACITY_MAH) {
            fccMah in (designMah * 0.35f)..(designMah * 1.15f)
        } else true
    }
}
