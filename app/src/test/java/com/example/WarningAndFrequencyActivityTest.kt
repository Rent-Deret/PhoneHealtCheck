package com.example

import com.example.domain.model.CpuCoreInfo
import com.example.domain.model.WarningCategory
import com.example.domain.model.WarningRegistry
import com.example.hardware.DeviceMonitorEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WarningAndFrequencyActivityTest {

    @Test
    fun warningRegistry_hasUniqueIdsAndPreservesOriginalMessages() {
        val all = WarningRegistry.allStaticWarnings
        assertEquals(all.size, all.map { it.id }.toSet().size)
        assertTrue(all.all { it.title.isNotBlank() && it.message.isNotBlank() && it.section.isNotBlank() })

        assertTrue(WarningRegistry.hardwareTestPermissions.message.contains("Permissions (Camera, Microphone)"))
        assertTrue(WarningRegistry.hardwareTestPermissions.message.contains("does not record or save audio/video"))
        assertEquals(WarningCategory.PERMISSION, WarningRegistry.hardwareTestPermissions.category)

        assertTrue(WarningRegistry.batteryCalibration.message.contains("Software cannot physically recalibrate lithium-ion cell hardware"))
        assertTrue(WarningRegistry.batteryKernelAccess().message.contains("Entry-level kernels frequently omit battery current"))
        assertTrue(WarningRegistry.deviceMonitorSampling.message.contains("Sampling modes adjust monitoring refresh frequency only"))
        assertTrue(WarningRegistry.repairDriverKernel.message.contains("Driver or kernel modifications require manufacturer-authorized system privileges"))

        // Lookup by unique ID returns exact entry
        val resolved = WarningRegistry.findById("device_monitor_sampling")
        assertNotNull(resolved)
        assertEquals(WarningRegistry.deviceMonitorSampling.message, resolved!!.message)
        assertNull(WarningRegistry.findById("non_existent_warning_id"))
    }

    @Test
    fun computeFrequencyRatioPct_handlesValidZeroAndNullInputs() {
        assertEquals(50.0f, DeviceMonitorEngine.computeFrequencyRatioPct(1_000_000L, 2_000_000L)!!, 0.01f)
        assertEquals(100.0f, DeviceMonitorEngine.computeFrequencyRatioPct(2_400_000L, 2_400_000L)!!, 0.01f)
        assertNull(DeviceMonitorEngine.computeFrequencyRatioPct(null, 2_000_000L))
        assertNull(DeviceMonitorEngine.computeFrequencyRatioPct(1_000_000L, 0L))
        assertNull(DeviceMonitorEngine.computeFrequencyRatioPct(0L, 2_000_000L))
    }

    @Test
    fun computeAggregateFrequencyActivity_sumsOnlyOnlineCoresWithValidBounds() {
        val cores = listOf(
            CpuCoreInfo(coreIndex = 0, currentFreqKhz = 1_000_000L, maxFreqKhz = 2_000_000L, isOnline = true),
            CpuCoreInfo(coreIndex = 1, currentFreqKhz = 2_000_000L, maxFreqKhz = 2_000_000L, isOnline = true),
            CpuCoreInfo(coreIndex = 2, currentFreqKhz = 500_000L, maxFreqKhz = 2_000_000L, isOnline = false), // excluded: offline
            CpuCoreInfo(coreIndex = 3, currentFreqKhz = null, maxFreqKhz = 2_000_000L, isOnline = true),      // excluded: missing current
        )
        val (curTotal, maxTotal, ratio) = DeviceMonitorEngine.computeAggregateFrequencyActivity(cores)
        assertEquals(3_000_000L, curTotal)
        assertEquals(4_000_000L, maxTotal)
        assertEquals(75.0f, ratio!!, 0.01f)
    }

    @Test
    fun computeAggregateFrequencyActivity_returnsNullsWhenNoValidCoresExist() {
        val cores = listOf(
            CpuCoreInfo(coreIndex = 0, currentFreqKhz = null, maxFreqKhz = null, isOnline = true),
        )
        val (curTotal, maxTotal, ratio) = DeviceMonitorEngine.computeAggregateFrequencyActivity(cores)
        assertNull(curTotal)
        assertNull(maxTotal)
        assertNull(ratio)
    }
}
