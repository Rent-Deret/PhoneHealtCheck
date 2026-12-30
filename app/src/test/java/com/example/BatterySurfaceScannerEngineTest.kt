package com.example

import com.example.domain.engine.BatterySurfaceScannerEngine
import com.example.domain.model.MeasurementConfidence
import com.example.domain.model.SectorObservation
import com.example.domain.model.SurfaceBlockStatus
import com.example.domain.model.SurfaceScanMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BatterySurfaceScannerEngineTest {

    private fun obs(
        ts: Long,
        pct: Int = 55,
        voltageMv: Int? = 3900,
        currentMa: Int? = -450,
        tempC: Float? = 31.0f,
        isCharging: Boolean = false,
        osHealth: String = "Good",
    ) = SectorObservation(
        sectorNumber = (pct / 10).coerceIn(0, 9) + 1,
        timestampMs = ts,
        percentage = pct,
        voltageMv = voltageMv,
        currentMa = currentMa,
        currentAvgMa = currentMa,
        temperatureC = tempC,
        chargeCounterMah = 2500,
        isCharging = isCharging,
        statusLabel = if (isCharging) "Charging" else "Discharging",
        plugTypeLabel = if (isCharging) "AC" else "On Battery",
        osHealthLabel = osHealth,
        cycleCount = null,
    )

    @Test
    fun createEmptyGrid_default20x20Produces400SequentialBlocks() {
        val grid = BatterySurfaceScannerEngine.createEmptyGrid(20, 20)
        assertEquals(400, grid.size)
        assertEquals(1, grid.first().blockId)
        assertEquals(0, grid.first().row)
        assertEquals(0, grid.first().col)
        assertEquals(0f, grid.first().minSoc, 0.001f)
        assertEquals(400, grid.last().blockId)
        assertEquals(19, grid.last().row)
        assertEquals(19, grid.last().col)
        assertEquals(100f, grid.last().maxSoc, 0.001f)
        assertTrue(grid.all { it.status == SurfaceBlockStatus.NOT_SCANNED })
    }

    @Test
    fun filterValidObservations_dropsInvalidSensorGlitches() {
        val input = listOf(
            obs(1_000L, pct = 50, voltageMv = 3900, currentMa = -500, tempC = 30f),
            obs(2_000L, pct = 120, voltageMv = 3900, currentMa = -500, tempC = 30f),
            obs(3_000L, pct = 50, voltageMv = 900, currentMa = -500, tempC = 30f),
            obs(4_000L, pct = 50, voltageMv = 3900, currentMa = 45_000, tempC = 30f),
            obs(5_000L, pct = 50, voltageMv = 3900, currentMa = -500, tempC = 110f),
        )
        val filtered = BatterySurfaceScannerEngine.filterValidObservations(input)
        assertEquals(1, filtered.size)
        assertEquals(1_000L, filtered.first().timestampMs)
    }

    @Test
    fun evaluateBlock_emptyAndSingleSampleReturnInsufficientData() {
        val block = BatterySurfaceScannerEngine.createEmptyGrid(20, 20).first()
        val emptyEval = BatterySurfaceScannerEngine.evaluateBlock(block, emptyList(), nowMs = 10_000L)
        assertEquals(SurfaceBlockStatus.INSUFFICIENT_DATA, emptyEval.status)
        assertEquals(MeasurementConfidence.NONE, emptyEval.confidence)

        val singleEval = BatterySurfaceScannerEngine.evaluateBlock(block, listOf(obs(1_000L, pct = 0)), nowMs = 10_000L)
        assertEquals(SurfaceBlockStatus.INSUFFICIENT_DATA, singleEval.status)
        assertEquals(1, singleEval.observationCount)
        assertEquals(MeasurementConfidence.LOW, singleEval.confidence)
    }

    @Test
    fun evaluateBlock_stableMultiSampleIsNormal() {
        val block = BatterySurfaceScannerEngine.createEmptyGrid(20, 20)[220] // around 55%
        val samples = listOf(
            obs(1_000L, pct = 55, voltageMv = 3910, currentMa = -300, tempC = 30.5f),
            obs(2_000L, pct = 55, voltageMv = 3905, currentMa = -320, tempC = 30.7f),
            obs(3_000L, pct = 55, voltageMv = 3900, currentMa = -310, tempC = 30.8f),
            obs(4_000L, pct = 55, voltageMv = 3908, currentMa = -305, tempC = 30.9f),
            obs(5_000L, pct = 55, voltageMv = 3902, currentMa = -315, tempC = 31.0f),
        )
        val result = BatterySurfaceScannerEngine.evaluateBlock(block, samples, nowMs = 20_000L)
        assertEquals(SurfaceBlockStatus.NORMAL, result.status)
        assertEquals(MeasurementConfidence.MEDIUM, result.confidence)
        assertEquals(5, result.observationCount)
    }

    @Test
    fun evaluateBlock_chargingInstabilityProducesMinorAnomaly() {
        val block = BatterySurfaceScannerEngine.createEmptyGrid(20, 20)[200]
        val samples = listOf(
            obs(1_000L, pct = 50, voltageMv = 4010, currentMa = 300, tempC = 32f, isCharging = true),
            obs(2_000L, pct = 50, voltageMv = 4020, currentMa = 1800, tempC = 32.5f, isCharging = true),
            obs(3_000L, pct = 50, voltageMv = 4015, currentMa = 450, tempC = 33f, isCharging = true),
        )
        val result = BatterySurfaceScannerEngine.evaluateBlock(block, samples, nowMs = 20_000L)
        assertEquals(SurfaceBlockStatus.MINOR_ANOMALY, result.status)
    }

    @Test
    fun evaluateBlock_elevatedTempOrModerateSpreadProducesSignificantAnomaly() {
        val block = BatterySurfaceScannerEngine.createEmptyGrid(20, 20)[200]
        val warmSamples = listOf(
            obs(1_000L, pct = 50, voltageMv = 3900, currentMa = -400, tempC = 42.5f),
            obs(2_000L, pct = 50, voltageMv = 3895, currentMa = -420, tempC = 43.2f),
        )
        assertEquals(
            SurfaceBlockStatus.SIGNIFICANT_ANOMALY,
            BatterySurfaceScannerEngine.evaluateBlock(block, warmSamples).status,
        )
    }

    @Test
    fun evaluateBlock_severeTempOrBadOsFlagProducesSevereAnomaly() {
        val block = BatterySurfaceScannerEngine.createEmptyGrid(20, 20)[200]
        val overheated = listOf(
            obs(1_000L, pct = 50, voltageMv = 3900, currentMa = -500, tempC = 46.0f),
            obs(2_000L, pct = 50, voltageMv = 3890, currentMa = -500, tempC = 46.2f),
        )
        assertEquals(
            SurfaceBlockStatus.SEVERE_ANOMALY,
            BatterySurfaceScannerEngine.evaluateBlock(block, overheated).status,
        )

        val badOs = listOf(
            obs(1_000L, pct = 50, voltageMv = 3900, currentMa = -300, tempC = 32f, osHealth = "Overheat"),
            obs(2_000L, pct = 50, voltageMv = 3900, currentMa = -300, tempC = 32f, osHealth = "Good"),
        )
        assertEquals(
            SurfaceBlockStatus.SEVERE_ANOMALY,
            BatterySurfaceScannerEngine.evaluateBlock(block, badOs).status,
        )
    }

    @Test
    fun observationsForWindowBlock_leavesUnfilledSlotsEmpty() {
        val grid = BatterySurfaceScannerEngine.createEmptyGrid(20, 20)
        // Only 2 samples at 50% SoC across 4 sub-blocks (0.25% each)
        val samples = listOf(
            obs(1_000L, pct = 50, voltageMv = 3900),
            obs(2_000L, pct = 50, voltageMv = 3905),
        )
        val blocksAt50 = grid.filter { it.minSoc >= 50f && it.minSoc < 51f }
        assertEquals(4, blocksAt50.size)

        val assignedCounts = blocksAt50.map { block ->
            BatterySurfaceScannerEngine.observationsForWindowBlock(block, 400, samples).size
        }
        assertEquals(listOf(1, 1, 0, 0), assignedCounts)
    }

    @Test
    fun buildSummary_reportsCountsAccurately() {
        val session = BatterySurfaceScannerEngine.createNewSession(SurfaceScanMode.QUICK, 20, 20)
        assertTrue(BatterySurfaceScannerEngine.buildSummary(session).contains("400"))

        val updated = session.copy(
            blocks = session.blocks.mapIndexed { idx, b ->
                when (idx) {
                    0 -> b.copy(status = SurfaceBlockStatus.NORMAL)
                    1 -> b.copy(status = SurfaceBlockStatus.MINOR_ANOMALY)
                    2 -> b.copy(status = SurfaceBlockStatus.SEVERE_ANOMALY)
                    3 -> b.copy(status = SurfaceBlockStatus.INSUFFICIENT_DATA)
                    else -> b
                }
            },
        )
        val summary = BatterySurfaceScannerEngine.buildSummary(updated)
        assertTrue(summary.contains("4/400"))
        assertTrue(summary.contains("1 severe"))
        assertTrue(summary.contains("1 minor"))
    }
}
