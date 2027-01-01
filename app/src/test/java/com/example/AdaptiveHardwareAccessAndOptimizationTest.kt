package com.example

import com.example.domain.engine.ConditionBasedOptimizationEngine
import com.example.domain.model.BatteryHealthRating
import com.example.domain.model.BatteryTelemetry
import com.example.domain.model.DataSourceType
import com.example.domain.model.DeviceSpecInfo
import com.example.domain.model.DisplayConditionInfo
import com.example.domain.model.KernelNodeStatus
import com.example.domain.model.KernelSnapshot
import com.example.domain.model.OemProfile
import com.example.domain.model.OperationAccessLabel
import com.example.domain.model.Severity
import com.example.domain.model.StorageCondition
import com.example.domain.model.StorageMetrics
import com.example.domain.model.ThermalCondition
import com.example.domain.model.ThermalTelemetry
import com.example.hardware.AdaptiveHardwareAccessManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AdaptiveHardwareAccessAndOptimizationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun kernelAccess_handlesMissingDirectoryGracefully() {
        val emptyRoot = tempFolder.newFolder("empty_sys")
        val manager = AdaptiveHardwareAccessManager(rootPrefix = emptyRoot.absolutePath)
        val snap = manager.probeKernelSnapshot()
        assertEquals(0, snap.readableNodeCount)
        assertTrue(snap.missingNodeCount > 0)
        assertTrue(snap.probes.all { it.status == KernelNodeStatus.MISSING })
    }

    @Test
    fun kernelAccess_parsesReadablePowerSupplyAndProcNodes() {
        val root = tempFolder.newFolder("fake_sys")
        val batDir = File(root, "sys/class/power_supply/battery").apply { mkdirs() }
        File(batDir, "voltage_now").writeText("4120000\n")
        File(batDir, "current_now").writeText("1500000\n")
        File(batDir, "temp").writeText("325\n")
        File(batDir, "charge_full").writeText("4600000\n")
        File(batDir, "charge_full_design").writeText("5000000\n")
        File(batDir, "cycle_count").writeText("142\n")
        File(batDir, "capacity").writeText("78\n")
        File(batDir, "status").writeText("Charging\n")

        val procDir = File(root, "proc").apply { mkdirs() }
        File(procDir, "meminfo").writeText("MemTotal:       8192000 kB\nMemAvailable:   4096000 kB\n")
        File(procDir, "uptime").writeText("3665.42 12345.00\n")

        val cpuDir = File(root, "sys/devices/system/cpu").apply { mkdirs() }
        File(cpuDir, "online").writeText("0-7\n")

        val manager = AdaptiveHardwareAccessManager(rootPrefix = root.absolutePath)
        val snap = manager.probeKernelSnapshot()
        assertEquals(4_120_000L, snap.powerSupplyVoltageUv)
        assertEquals(4_600_000L, snap.powerSupplyChargeFullUah)
        assertEquals(5_000_000L, snap.powerSupplyChargeFullDesignUah)
        assertEquals(142, snap.powerSupplyCycleCount)
        assertEquals(78, snap.powerSupplyCapacityPct)
        assertEquals(8_192_000L, snap.memTotalKb)
        assertEquals(4_096_000L, snap.memAvailableKb)
        assertEquals(3665L, snap.uptimeSeconds)
        assertEquals(8, snap.cpuOnlineCores)
        assertEquals(6, manager.parseCpuRangeCount("0-3,6-7"))
    }

    @Test
    fun conditionEngine_flagsHeatHighBrightnessLowStorageAndMarksRootBlocked() {
        val device = DeviceSpecInfo(
            manufacturer = "Test", brand = "Test", model = "T1", product = "t1", deviceCodename = "t1",
            androidVersion = "14", sdkVersion = 34, securityPatch = "2026-01-01", kernelVersion = "6.1",
            buildNumber = "B1", bootloader = "BL", hardware = "HW", socInfo = "SoC", cpuAbi = "arm64-v8a",
            cpuCoreCount = 8, totalRamBytes = 8_000_000_000L, availableRamBytes = 500_000_000L, lowMemory = true,
            displayResolution = "1080x2400", refreshRateHz = 120f, supportedRefreshRates = listOf(60f, 120f),
            screenDensityDpi = 420, batteryTechnology = "Li-ion", sensorCount = 12, networkStatus = "Wi-Fi",
            wifiSsidOrStatus = "Wi-Fi", hasFingerprint = true, hasCameraFront = true, hasCameraRear = true,
            hasFlash = true, hasMicrophone = true, hasNfc = true, hasBluetooth = true, hasGyroscope = true,
            hasBarometer = false, hasProximity = true, hasLightSensor = true, hasStepCounter = true,
            isEmulatorLikely = false,
        )
        val battery = BatteryTelemetry(
            percentage = 48, statusCode = 2, statusLabel = "Charging", isCharging = true,
            plugTypeLabel = "AC", chargingTechLabel = "Fast Charge", healthCode = 2, osHealthLabel = "Good",
            healthRating = BatteryHealthRating.GOOD, technology = "Li-ion", voltageMv = 4050, temperatureC = 44.0f,
            currentNowMa = 2100, currentAvgMa = 2000, rawCurrentNow = 2100, chargeCounterMah = null, cycleCount = null,
            estimatedDesignCapacityMah = 5000, estimatedCapacitySource = DataSourceType.MANUFACTURER_REPORTED,
            estimatedDegradationPct = null, estimatedPowerWatts = 8.5f, estimatedTimeMinutes = 50,
            isTimeToFull = true, currentDirectionLabel = "Charging (+)", isPresent = true, powerSaveMode = false,
        )
        val storage = StorageMetrics(
            totalBytes = 100L, usedBytes = 94L, availableBytes = 6L, usagePercentage = 94f,
            appCacheBytes = 4096L, appDataBytes = 8192L, condition = StorageCondition.CRITICAL,
            hasUsageStatsAccess = false,
        )
        val thermal = ThermalTelemetry(
            batteryTempC = 44.0f, cpuTempC = null, cpuTempSource = DataSourceType.UNSUPPORTED,
            gpuTempC = null, gpuTempSource = DataSourceType.UNSUPPORTED, thermalStatusCode = 3,
            thermalCondition = ThermalCondition.SEVERE, thermalHeadroom = null, isCharging = true, zones = emptyList(),
        )
        val oem = OemProfile("generic", "Generic", "Check Battery.", "Check Display.", "Note.")
        val displayInfo = DisplayConditionInfo(
            brightnessRaw = 240,
            brightnessModeAuto = false,
            screenTimeoutMs = 300_000,
            ambientLightLux = 120f,
            canWriteSettings = false,
        )

        val actions = ConditionBasedOptimizationEngine.evaluate(
            device = device,
            battery = battery,
            storage = storage,
            thermal = thermal,
            oemProfile = oem,
            kernel = KernelSnapshot(),
            displayInfo = displayInfo,
            batteryAnomalies = listOf("Unreliable charge counter rejected"),
        )

        assertTrue(actions.any { it.id == "opt_thermal_load" && it.severity == Severity.SERIOUS })
        assertTrue(actions.any { it.id == "opt_storage" && it.severity == Severity.CRITICAL })
        assertTrue(actions.any { it.id == "opt_display" && it.severity == Severity.WARNING })
        assertTrue(actions.any { it.operationLabel == OperationAccessLabel.ROOT_REQUIRED })
        assertTrue(actions.any { it.operationLabel == OperationAccessLabel.NOT_SUPPORTED })
    }
}
