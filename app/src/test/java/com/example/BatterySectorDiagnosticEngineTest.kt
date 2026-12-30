package com.example

import com.example.domain.engine.BatterySectorDiagnosticEngine
import com.example.domain.model.SectorObservation
import com.example.domain.model.SectorRunState
import com.example.domain.model.SectorStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatterySectorDiagnosticEngineTest {

    private fun obs(
        percentage: Int,
        voltageMv: Int? = 3950,
        currentMa: Int? = -400,
        tempC: Float? = 30.0f,
        isCharging: Boolean = false,
        tsMs: Long = 1000L,
        osHealth: String = "Good",
    ) = SectorObservation(
        sectorNumber = BatterySectorDiagnosticEngine.sectorNumberForSoc(percentage),
        timestampMs = tsMs,
        percentage = percentage,
        voltageMv = voltageMv,
        currentMa = currentMa,
        currentAvgMa = currentMa,
        temperatureC = tempC,
        chargeCounterMah = 2500,
        isCharging = isCharging,
        statusLabel = if (isCharging) "Charging" else "Discharging",
        plugTypeLabel = if (isCharging) "AC Adapter" else "On Battery",
        osHealthLabel = osHealth,
        cycleCount = null,
    )

    @Test
    fun `soc percentage maps cleanly to 10 virtual sectors`() {
        assertEquals(1, BatterySectorDiagnosticEngine.sectorNumberForSoc(0))
        assertEquals(1, BatterySectorDiagnosticEngine.sectorNumberForSoc(9))
        assertEquals(2, BatterySectorDiagnosticEngine.sectorNumberForSoc(10))
        assertEquals(6, BatterySectorDiagnosticEngine.sectorNumberForSoc(55))
        assertEquals(10, BatterySectorDiagnosticEngine.sectorNumberForSoc(90))
        assertEquals(10, BatterySectorDiagnosticEngine.sectorNumberForSoc(100))
    }

    @Test
    fun `never labels sector healthy without sufficient real observations`() {
        val samples = listOf(
            obs(percentage = 55, tsMs = 1_000L),
            obs(percentage = 55, tsMs = 3_000L),
            obs(percentage = 55, tsMs = 5_000L),
        )
        val report = BatterySectorDiagnosticEngine.evaluateSector(
            sectorNumber = 6,
            observations = samples,
            isActiveScanning = false,
        )
        assertEquals(SectorStatus.INSUFFICIENT_DATA, report.status)
        assertEquals(3, report.observationCount)
    }

    @Test
    fun `classifies stable sector as healthy with sufficient observations`() {
        val samples = (0..5).map { idx ->
            obs(
                percentage = 55,
                voltageMv = 3920 + (idx % 2) * 10,
                currentMa = -350,
                tempC = 31.0f,
                tsMs = idx * 2_000L,
            )
        }
        val report = BatterySectorDiagnosticEngine.evaluateSector(
            sectorNumber = 6,
            observations = samples,
            isActiveScanning = false,
        )
        assertEquals(SectorStatus.HEALTHY, report.status)
        assertEquals(0, report.anomalyCount)
    }

    @Test
    fun `detects repeated voltage instability and high temperature`() {
        val samples = listOf(
            obs(percentage = 65, voltageMv = 4050, currentMa = -300, tempC = 44.0f, tsMs = 1_000L),
            obs(percentage = 65, voltageMv = 3700, currentMa = -320, tempC = 44.5f, tsMs = 3_000L),
            obs(percentage = 65, voltageMv = 4060, currentMa = -310, tempC = 45.0f, tsMs = 5_000L),
            obs(percentage = 65, voltageMv = 3680, currentMa = -290, tempC = 44.8f, tsMs = 7_000L),
            obs(percentage = 65, voltageMv = 4030, currentMa = -305, tempC = 45.2f, tsMs = 9_000L),
        )
        val report = BatterySectorDiagnosticEngine.evaluateSector(
            sectorNumber = 7,
            observations = samples,
            isActiveScanning = false,
        )
        assertTrue(report.status == SectorStatus.WARNING || report.status == SectorStatus.DEGRADED)
        assertTrue(report.anomalies.any { it.title.contains("Voltage Instability") })
        assertTrue(report.anomalies.any { it.title.contains("Temperature") })
    }

    @Test
    fun `estimates internal resistance only when reliable paired deltas exist`() {
        val flatSamples = (0..4).map { idx ->
            obs(percentage = 50, voltageMv = 3900, currentMa = -300, tsMs = idx * 2_000L)
        }
        assertNull(BatterySectorDiagnosticEngine.estimateInternalResistanceMohm(flatSamples))

        val pairedSamples = listOf(
            obs(percentage = 50, voltageMv = 3950, currentMa = -200, tsMs = 1_000L),
            obs(percentage = 50, voltageMv = 3850, currentMa = -1000, tsMs = 3_000L), // 100mV / 800mA = 125 mΩ
            obs(percentage = 50, voltageMv = 3940, currentMa = -250, tsMs = 5_000L),  // 90mV / 750mA = 120 mΩ
            obs(percentage = 50, voltageMv = 3840, currentMa = -1050, tsMs = 7_000L), // 100mV / 800mA = 125 mΩ
        )
        val rMohm = BatterySectorDiagnosticEngine.estimateInternalResistanceMohm(pairedSamples)
        assertNotNull(rMohm)
        assertTrue("Expected ~123 mΩ, got $rMohm", rMohm!! in 100..150)
    }

    @Test
    fun `evaluateAllSectors always returns exactly 10 sectors`() {
        val all = BatterySectorDiagnosticEngine.evaluateAllSectors(
            observations = emptyList(),
            activeSectorNumber = 4,
            runState = SectorRunState.SCANNING,
        )
        assertEquals(10, all.size)
        assertEquals(SectorStatus.SCANNING, all[3].status)
        assertEquals(SectorStatus.NOT_SCANNED, all[0].status)
    }
}
