package com.example.hardware

import android.app.usage.StorageStatsManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.os.storage.StorageManager
import com.example.domain.engine.DiagnosticCoreEngine
import com.example.domain.model.StorageBenchmarkResult
import com.example.domain.model.StorageMetrics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.random.Random

interface StorageHardwareProvider {
    suspend fun readMetrics(): StorageMetrics
    suspend fun runSpeedBenchmark(sizeMb: Int = 16): StorageBenchmarkResult
    fun estimateOwnAppCacheBytes(): Long
}

class AndroidStorageProvider(private val context: Context) : StorageHardwareProvider {

    override suspend fun readMetrics(): StorageMetrics = withContext(Dispatchers.IO) {
        val dataDir = Environment.getDataDirectory()
        val statFs = StatFs(dataDir.path)
        val totalBytes = statFs.totalBytes
        val availableBytes = statFs.availableBytes
        val usedBytes = max(0L, totalBytes - availableBytes)
        val usagePct = if (totalBytes > 0L) (usedBytes.toFloat() / totalBytes.toFloat()) * 100f else 0f

        var appCacheBytes = estimateOwnAppCacheBytes()
        var appDataBytes = folderSize(context.filesDir)
        var hasUsageStats = false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val statsManager = context.getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager
                val stats = statsManager?.queryStatsForPackage(
                    StorageManager.UUID_DEFAULT,
                    context.packageName,
                    android.os.Process.myUserHandle(),
                )
                if (stats != null) {
                    appCacheBytes = stats.cacheBytes
                    appDataBytes = stats.dataBytes
                    hasUsageStats = true
                }
            } catch (_: Exception) {
                // Standard app without PACKAGE_USAGE_STATS permission falls back to own-app dirs
            }
        }

        StorageMetrics(
            totalBytes = totalBytes,
            usedBytes = usedBytes,
            availableBytes = availableBytes,
            usagePercentage = usagePct.coerceIn(0f, 100f),
            appCacheBytes = appCacheBytes,
            appDataBytes = appDataBytes,
            condition = DiagnosticCoreEngine.classifyStorageCondition(usagePct),
            hasUsageStatsAccess = hasUsageStats,
        )
    }

    override suspend fun runSpeedBenchmark(sizeMb: Int): StorageBenchmarkResult = withContext(Dispatchers.IO) {
        val safeMb = sizeMb.coerceIn(4, 32)
        val tempFile = File(context.cacheDir, "pcc_bench_${System.currentTimeMillis()}.tmp")
        val chunkSize = 256 * 1024 // 256 KB buffer
        val chunk = ByteArray(chunkSize)
        Random.nextBytes(chunk)
        val totalBytes = safeMb.toLong() * 1024L * 1024L
        val chunks = (totalBytes / chunkSize).toInt()

        try {
            val writeStartNs = SystemClock.elapsedRealtimeNanos()
            FileOutputStream(tempFile).use { fos ->
                repeat(chunks) {
                    fos.write(chunk)
                }
                fos.fd.sync()
            }
            val writeDurationNs = max(1L, SystemClock.elapsedRealtimeNanos() - writeStartNs)

            val readBuffer = ByteArray(chunkSize)
            val readStartNs = SystemClock.elapsedRealtimeNanos()
            FileInputStream(tempFile).use { fis ->
                var readTotal = 0L
                while (true) {
                    val count = fis.read(readBuffer)
                    if (count <= 0) break
                    readTotal += count
                }
            }
            val readDurationNs = max(1L, SystemClock.elapsedRealtimeNanos() - readStartNs)

            val writeSpeedMbPs = (safeMb.toDouble() / (writeDurationNs / 1_000_000_000.0)).toFloat()
            val readSpeedMbPs = (safeMb.toDouble() / (readDurationNs / 1_000_000_000.0)).toFloat()

            StorageBenchmarkResult(
                testSizeMb = safeMb,
                writeSpeedMbPs = writeSpeedMbPs,
                readSpeedMbPs = readSpeedMbPs,
                elapsedMs = (writeDurationNs + readDurationNs) / 1_000_000L,
            )
        } finally {
            // Always clean up our temporary benchmark file immediately
            runCatching { if (tempFile.exists()) tempFile.delete() }
        }
    }

    override fun estimateOwnAppCacheBytes(): Long {
        return folderSize(context.cacheDir) + (context.externalCacheDir?.let { folderSize(it) } ?: 0L)
    }

    private fun folderSize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        var size = 0L
        dir.listFiles()?.forEach { file ->
            size += if (file.isDirectory) folderSize(file) else file.length()
        }
        return size
    }
}
