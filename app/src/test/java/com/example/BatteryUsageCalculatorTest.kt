package com.example

import com.example.data.local.BatteryHistoryEntity
import com.example.domain.engine.BatteryUsageCalculator
import com.example.domain.model.BatterySamplePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryUsageCalculatorTest {

    @Test
    fun calculateInstantPower_computesSignedWattsAndRejectsInvalidInputs() {
        val charging = BatteryUsageCalculator.calculateInstantPower(voltageMv = 4200, currentMa = 3000, isCharging = true)
        assertNotNull(charging)
        assertEquals(12.6f, charging!!.magnitudeWatts, 0.01f)
        assertEquals(12.6f, charging.signedWatts, 0.01f)
        assertTrue(charging.isCharging)

        val discharging = BatteryUsageCalculator.calculateInstantPower(voltageMv = 3800, currentMa = -500, isCharging = false)
        assertNotNull(discharging)
        assertEquals(1.9f, discharging!!.magnitudeWatts, 0.01f)
        assertEquals(-1.9f, discharging.signedWatts, 0.01f)
        assertFalse(discharging.isCharging)

        // Null, zero, and implausible inputs rejected
        assertNull(BatteryUsageCalculator.calculateInstantPower(null, 1000, true))
        assertNull(BatteryUsageCalculator.calculateInstantPower(4000, null, true))
        assertNull(BatteryUsageCalculator.calculateInstantPower(4000, 0, false))
        assertNull(BatteryUsageCalculator.calculateInstantPower(500, 1000, false))
        assertNull(BatteryUsageCalculator.calculateInstantPower(4000, 50_000, true))
    }

    @Test
    fun calculatePowerSeriesAndAverage_separateChargingFromDischarging() {
        val samples = listOf(
            BatterySamplePoint(1000L, currentMa = 2000f, voltageMv = 4000f, temperatureC = 32f, percentage = 40, isCharging = true),
            BatterySamplePoint(2000L, currentMa = 2500f, voltageMv = 4000f, temperatureC = 33f, percentage = 41, isCharging = true),
            BatterySamplePoint(3000L, currentMa = -500f, voltageMv = 4000f, temperatureC = 31f, percentage = 41, isCharging = false),
        )
        val series = BatteryUsageCalculator.calculatePowerSeriesWatts(samples)
        assertEquals(3, series.size)
        assertEquals(8.0f, series[0], 0.01f)
        assertEquals(10.0f, series[1], 0.01f)
        assertEquals(2.0f, series[2], 0.01f)

        assertEquals(9.0f, BatteryUsageCalculator.calculateAveragePowerWatts(samples, charging = true)!!, 0.01f)
        assertEquals(2.0f, BatteryUsageCalculator.calculateAveragePowerWatts(samples, charging = false)!!, 0.01f)
    }

    @Test
    fun calculateUsageRate_isolatesLatestContiguousSessionAndEstimatesTimeRemaining() {
        val base = 1_000_000L
        val oldChargingHistory = listOf(
            BatteryHistoryEntity(
                timestampMs = base,
                percentage = 50,
                currentMa = 2000,
                voltageMv = 4100,
                temperatureC = 33f,
                isCharging = true,
                statusLabel = "Charging",
            ),
        )
        // Latest discharging session: 80% -> 70% over 60 minutes => 10%/hr
        val liveDischarging = listOf(
            BatterySamplePoint(base + 10 * 60_000L, -400f, 4050f, 30f, 80, isCharging = false),
            BatterySamplePoint(base + 40 * 60_000L, -420f, 3980f, 31f, 75, isCharging = false),
            BatterySamplePoint(base + 70 * 60_000L, -410f, 3920f, 31f, 70, isCharging = false),
        )
        val rate = BatteryUsageCalculator.calculateUsageRate(
            liveSamples = liveDischarging,
            historyRecords = oldChargingHistory,
            isCharging = false,
        )
        assertTrue(rate.hasSufficientData)
        assertEquals(10.0f, rate.ratePctPerHour!!, 0.01f)
        assertEquals(60, rate.elapsedMinutes)
        assertEquals(10, rate.percentageDelta)

        // At 70% remaining and 10%/hr => 420 minutes (7h)
        assertEquals(420, BatteryUsageCalculator.estimateTimeMinutesFromRate(70, rate.ratePctPerHour, isCharging = false))
    }

    @Test
    fun calculateUsageRate_returnsInsufficientForShortWindowOrZeroDelta() {
        val base = 1_000_000L
        val shortWindow = listOf(
            BatterySamplePoint(base, -400f, 3900f, 30f, 80, isCharging = false),
            BatterySamplePoint(base + 30_000L, -400f, 3890f, 30f, 79, isCharging = false),
        )
        val shortResult = BatteryUsageCalculator.calculateUsageRate(shortWindow, emptyList(), isCharging = false)
        assertFalse(shortResult.hasSufficientData)
        assertNull(shortResult.ratePctPerHour)

        val flatWindow = listOf(
            BatterySamplePoint(base, -400f, 3900f, 30f, 80, isCharging = false),
            BatterySamplePoint(base + 600_000L, -400f, 3890f, 30f, 80, isCharging = false),
        )
        val flatResult = BatteryUsageCalculator.calculateUsageRate(flatWindow, emptyList(), isCharging = false)
        assertFalse(flatResult.hasSufficientData)
        assertNull(flatResult.ratePctPerHour)
    }
}
