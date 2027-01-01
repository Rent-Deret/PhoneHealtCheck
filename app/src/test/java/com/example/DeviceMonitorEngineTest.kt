package com.example

import com.example.domain.model.MemoryMonitorSnapshot
import com.example.hardware.DeviceMonitorEngine
import com.example.hardware.GpuInfoProvider
import com.example.hardware.SafeJunkScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DeviceMonitorEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun parseCpuStatLine_andComputeDeltaUtilization() {
        val t1 = DeviceMonitorEngine.parseCpuStatLine("cpu  1000 0 500 2500 500 0 0 0")
        val t2 = DeviceMonitorEngine.parseCpuStatLine("cpu  1300 0 700 2900 600 0 0 0")
        assertNotNull(t1)
        assertNotNull(t2)
        // dTotal = (1300+700+2900+600) - (1000+500+2500+500) = 5500 - 4500 = 1000
        // dIdle = (2900+600) - (2500+500) = 3500 - 3000 = 500
        val pct = DeviceMonitorEngine.computeCpuUsagePercent(t1!!, t2!!)
        assertNotNull(pct)
        assertEquals(50.0f, pct!!, 0.01f)
    }

    @Test
    fun computeCpuUsagePercent_returnsNullWhenTotalDoesNotAdvance() {
        val same = DeviceMonitorEngine.CpuTicks(total = 4000L, idle = 2000L)
        assertNull(DeviceMonitorEngine.computeCpuUsagePercent(same, same))
    }

    @Test
    fun deviceMonitorEngine_readsTotalAndPerCoreDeltasFromProcStat() {
        val root = tempFolder.newFolder("proc_root")
        val procDir = File(root, "proc").apply { mkdirs() }
        val statFile = File(procDir, "stat")
        statFile.writeText(
            """
            cpu  100 0 100 800 0 0 0 0
            cpu0 50 0 50 400 0 0 0 0
            cpu1 50 0 50 400 0 0 0 0
            """.trimIndent(),
        )
        val engine = DeviceMonitorEngine(context = null, rootPrefix = root.absolutePath)

        // First call captures baseline only
        val first = engine.sampleCpu()
        assertNull(first.totalUsagePct)
        assertFalse(first.perCoreUsageSupported)

        // Second call computes real deltas
        statFile.writeText(
            """
            cpu  200 0 100 900 0 0 0 0
            cpu0 100 0 50 450 0 0 0 0
            cpu1 100 0 50 450 0 0 0 0
            """.trimIndent(),
        )
        val second = engine.sampleCpu(first.usageHistory)
        assertNotNull(second.totalUsagePct)
        assertEquals(50.0f, second.totalUsagePct!!, 0.5f)
        assertTrue(second.perCoreUsageSupported)
        assertEquals(50.0f, second.perCoreInfo.first { it.coreIndex == 0 }.usagePct!!, 0.5f)
    }

    @Test
    fun computeMemoryUsagePercent_usesTotalMinusAvailable() {
        val pct = DeviceMonitorEngine.computeMemoryUsagePercent(totalBytes = 8_000L, availableBytes = 2_000L)
        assertEquals(75.0f, pct, 0.01f)
        assertEquals(0f, DeviceMonitorEngine.computeMemoryUsagePercent(0L, 0L), 0.01f)
    }

    @Test
    fun parseProcMemInfo_parsesSwapAndCachedFields() {
        val memFile = tempFolder.newFile("meminfo")
        memFile.writeText(
            """
            MemTotal:        8192000 kB
            MemFree:         1024000 kB
            MemAvailable:    4096000 kB
            Buffers:          128000 kB
            Cached:          2048000 kB
            SwapTotal:       4194304 kB
            SwapFree:        3145728 kB
            """.trimIndent(),
        )
        val parsed = DeviceMonitorEngine.parseProcMemInfo(memFile)
        assertEquals(8192000L, parsed["MemTotal"])
        assertEquals(4096000L, parsed["MemAvailable"])
        assertEquals(2048000L, parsed["Cached"])
        assertEquals(4194304L, parsed["SwapTotal"])
        assertEquals(3145728L, parsed["SwapFree"])
    }

    @Test
    fun gpuArchitectureClassifier_identifiesCommonVendors() {
        assertEquals("Qualcomm Adreno", GpuInfoProvider.classifyArchitecture("Adreno (TM) 740", "Qualcomm"))
        assertEquals("ARM Mali", GpuInfoProvider.classifyArchitecture("Mali-G710 MC10", "ARM"))
        assertEquals("ARM Immortalis", GpuInfoProvider.classifyArchitecture("Immortalis-G715", "ARM"))
        assertEquals("Imagination PowerVR", GpuInfoProvider.classifyArchitecture("PowerVR Rogue GE8320", "Imagination"))
        assertEquals("Unavailable", GpuInfoProvider.classifyArchitecture("Unavailable", "Unavailable"))
    }

    @Test
    fun safeJunkScanner_protectsPersonalFilesAndRestrictsDeletionToCacheRoots() {
        val cacheRoot = tempFolder.newFolder("app_cache")
        val externalCacheRoot = tempFolder.newFolder("ext_cache")
        val outsideDir = tempFolder.newFolder("DCIM")
        val safeTempFile = File(cacheRoot, "pcc_bench_123.tmp").apply { writeText("temp") }
        val dbFile = File(cacheRoot, "phonecarecheck.db").apply { writeText("db") }
        val photoFile = File(outsideDir, "IMG_0001.jpg").apply { writeText("photo") }

        val allowedRoots = listOf(cacheRoot.canonicalPath, externalCacheRoot.canonicalPath)

        assertTrue(SafeJunkScanner.isPathAllowedForDeletion(safeTempFile.absolutePath, allowedRoots))
        assertFalse(SafeJunkScanner.isPathAllowedForDeletion(dbFile.absolutePath, allowedRoots))
        assertFalse(SafeJunkScanner.isPathAllowedForDeletion(photoFile.absolutePath, allowedRoots))
        assertTrue(SafeJunkScanner.isProtectedName("DCIM"))
        assertTrue(SafeJunkScanner.isProtectedName("Documents"))
        assertTrue(SafeJunkScanner.isProtectedName("phonecarecheck.db"))
    }

    @Test
    fun analyzeMemory_explicitlyWarnsCachedMemoryIsNotJunk() {
        val report = SafeJunkScanner.analyzeMemory(
            snapshot = MemoryMonitorSnapshot(
                totalBytes = 8_000_000_000L,
                usedBytes = 5_000_000_000L,
                availableBytes = 3_000_000_000L,
                cachedBytes = 1_500_000_000L,
                ownAppPssBytes = 64_000_000L,
                usagePct = 62.5f,
            ),
            ownCacheBytes = 204_800L,
        )
        assertTrue(report.warnings.any { it.contains("NOT junk") })
        assertTrue(report.warnings.any { it.contains("cannot force-stop") })
    }
}
