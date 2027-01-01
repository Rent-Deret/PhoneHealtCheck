package com.example

import com.example.domain.engine.BatteryHealthCalculator
import com.example.domain.model.DataSourceType
import com.example.domain.model.SectorObservation
import com.example.domain.model.SourceConfidence
import com.example.domain.model.ValueValidity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryHealthCalculatorTest {

    @Test
    fun validateChargeCounter_rejects1mAhOn5000mAhPack() {
        val result = BatteryHealthCalculator.validateChargeCounter(
            rawValue = 1L,
            percentage = 60,
            designCapacityMah = 5000,
        )
        assertEquals(ValueValidity.SUSPICIOUS_OR_UNRELIABLE, result.validity)
        assertTrue(result.explanation.contains("implausible", ignoreCase = true))

        // Also reject 1000 µAh (converts to 1 mAh)
        val resultUah = BatteryHealthCalculator.validateChargeCounter(
            rawValue = 1000L,
            percentage = 70,
            designCapacityMah = 5000,
        )
        assertEquals(ValueValidity.SUSPICIOUS_OR_UNRELIABLE, resultUah.validity)
    }

    @Test
    fun validateChargeCounter_handlesNullZeroNegativeAndSentinel() {
        assertEquals(
            ValueValidity.UNSUPPORTED,
            BatteryHealthCalculator.validateChargeCounter(null, 50, 5000).validity,
        )
        assertEquals(
            ValueValidity.UNSUPPORTED,
            BatteryHealthCalculator.validateChargeCounter(Int.MAX_VALUE.toLong(), 50, 5000).validity,
        )
        assertEquals(
            ValueValidity.UNAVAILABLE,
            BatteryHealthCalculator.validateChargeCounter(0L, 50, 5000).validity,
        )
        assertEquals(
            ValueValidity.UNAVAILABLE,
            BatteryHealthCalculator.validateChargeCounter(-500L, 50, 5000).validity,
        )
    }

    @Test
    fun validateChargeCounter_acceptsPlausibleMicroAmpHours() {
        val result = BatteryHealthCalculator.validateChargeCounter(
            rawValue = 3_250_000L,
            percentage = 65,
            designCapacityMah = 5000,
        )
        assertEquals(ValueValidity.VALID, result.validity)
        assertEquals(3250, result.convertedMah)
    }

    @Test
    fun calculateHealth_usesMeasuredFccOverDesignCapacity() {
        val calc = BatteryHealthCalculator.calculateHealth(
            measuredFullChargeMah = 4250,
            estimatedFullChargeMah = null,
            designCapacityMah = 5000,
            isPresent = true,
        )
        assertTrue(calc.hasReliableHealth)
        assertTrue(calc.isMeasuredHealth)
        assertEquals(85.0f, calc.healthPercent!!, 0.05f)
        assertEquals(15.0f, calc.degradationPercent!!, 0.05f)
        assertEquals(DataSourceType.MEASURED, calc.source)
        assertEquals(SourceConfidence.HIGH, calc.confidence)
    }

    @Test
    fun calculateHealth_returnsInsufficientDataWhenFccMissing() {
        val calc = BatteryHealthCalculator.calculateHealth(
            measuredFullChargeMah = null,
            estimatedFullChargeMah = null,
            designCapacityMah = 5000,
            isPresent = true,
        )
        assertFalse(calc.hasReliableHealth)
        assertNull(calc.healthPercent)
        assertNull(calc.degradationPercent)
        assertEquals(BatteryHealthCalculator.INSUFFICIENT_HEALTH_LABEL, calc.displayStatus)
        assertEquals(SourceConfidence.UNAVAILABLE, calc.confidence)
    }

    @Test
    fun calculateHealth_usesHistoricalEstimateAsLowConfidence() {
        val base = 1_000_000L
        val obs = listOf(
            SectorObservation(sectorNumber = 3, timestampMs = base, percentage = 25, voltageMv = 3780, currentMa = 1800, currentAvgMa = 1800, temperatureC = 31f, chargeCounterMah = 1100, isCharging = true, statusLabel = "Charging", plugTypeLabel = "AC", osHealthLabel = "Good", cycleCount = null),
            SectorObservation(sectorNumber = 4, timestampMs = base + 900_000L, percentage = 35, voltageMv = 3850, currentMa = 1750, currentAvgMa = 1750, temperatureC = 32f, chargeCounterMah = 1540, isCharging = true, statusLabel = "Charging", plugTypeLabel = "AC", osHealthLabel = "Good", cycleCount = null),
            SectorObservation(sectorNumber = 5, timestampMs = base + 1_800_000L, percentage = 45, voltageMv = 3920, currentMa = 1700, currentAvgMa = 1700, temperatureC = 33f, chargeCounterMah = 1980, isCharging = true, statusLabel = "Charging", plugTypeLabel = "AC", osHealthLabel = "Good", cycleCount = null),
            SectorObservation(sectorNumber = 6, timestampMs = base + 2_700_000L, percentage = 55, voltageMv = 4000, currentMa = 1650, currentAvgMa = 1650, temperatureC = 33f, chargeCounterMah = 2420, isCharging = true, statusLabel = "Charging", plugTypeLabel = "AC", osHealthLabel = "Good", cycleCount = null),
        )
        val estFcc = BatteryHealthCalculator.estimateFullCapacityFromHistory(obs, designCapacityMah = 5000)
        assertEquals(4400, estFcc)

        val calc = BatteryHealthCalculator.calculateHealth(
            measuredFullChargeMah = null,
            estimatedFullChargeMah = estFcc,
            designCapacityMah = 5000,
            isPresent = true,
        )
        assertTrue(calc.hasReliableHealth)
        assertFalse(calc.isMeasuredHealth)
        assertEquals(88.0f, calc.healthPercent!!, 0.2f)
        assertEquals(DataSourceType.ESTIMATED, calc.source)
        assertEquals(SourceConfidence.LOW, calc.confidence)
    }

    @Test
    fun calculateHealth_rejectsNotPresentBattery() {
        val calc = BatteryHealthCalculator.calculateHealth(
            measuredFullChargeMah = 4500,
            estimatedFullChargeMah = null,
            designCapacityMah = 5000,
            isPresent = false,
        )
        assertFalse(calc.hasReliableHealth)
        assertEquals(BatteryHealthCalculator.INSUFFICIENT_HEALTH_LABEL, calc.displayStatus)
    }
}
