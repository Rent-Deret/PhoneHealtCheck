package com.example.hardware

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Debug
import android.os.Environment
import android.os.StatFs
import com.example.domain.model.CpuCoreInfo
import com.example.domain.model.CpuMonitorSnapshot
import com.example.domain.model.MemoryMonitorSnapshot
import com.example.domain.model.StorageVolumeInfo
import java.io.File
import kotlin.math.max

/**
 * Centralized, non-root, read-only Device Monitor telemetry engine.
 *
 * Guarantees:
 * - Calculates CPU % strictly from consecutive /proc/stat tick deltas ((ΔTotal - ΔIdle) / ΔTotal * 100).
 * - Never estimates per-core usage from frequency or fabricates unavailable counters.
 * - Keeps bounded 60-sample in-memory history buffers and caches static hardware metadata.
 * - Never modifies CPU, GPU, RAM, storage, or kernel settings.
 */
class DeviceMonitorEngine(
    private val context: Context?,
    private val rootPrefix: String = "",
) {
    internal data class CpuTicks(val total: Long, val idle: Long)

    @Volatile
    private var cachedCpuModel: String? = null

    @Volatile
    private var cachedCpuArch: String? = null

    @Volatile
    private var cachedCoreCount: Int = 0

    private var prevTotalTicks: CpuTicks? = null
    private val prevCoreTicks = mutableMapOf<Int, CpuTicks>()

    fun sampleCpu(
        previousHistory: List<Float> = emptyList(),
        previousFrequencyHistory: List<Float> = emptyList(),
    ): CpuMonitorSnapshot {
        val now = System.currentTimeMillis()
        val model = cachedCpuModel ?: readCpuModel().also { cachedCpuModel = it }
        val arch = cachedCpuArch ?: readCpuArchitecture().also { cachedCpuArch = it }
        val cores = cachedCoreCount.takeIf { it > 0 } ?: readCoreCount().also { cachedCoreCount = it }

        val statResult = readProcStatDeltas()
        val totalUsage = statResult.totalUsagePct
        val perCoreUsage = statResult.perCoreUsagePct
        val loadAvg = readLoadAverage()
        val cpuTemp = readCpuTemperatureC()

        val coreInfos = (0 until cores).map { idx ->
            val curFreq = readLongFile("/sys/devices/system/cpu/cpu$idx/cpufreq/scaling_cur_freq")?.takeIf { it > 0L }
            val maxFreq = readLongFile("/sys/devices/system/cpu/cpu$idx/cpufreq/cpuinfo_max_freq")?.takeIf { it > 0L }
            val online = readLongFile("/sys/devices/system/cpu/cpu$idx/online")?.let { it == 1L }
            val freqRatio = computeFrequencyRatioPct(curFreq, maxFreq)
            CpuCoreInfo(
                coreIndex = idx,
                usagePct = perCoreUsage[idx],
                currentFreqKhz = curFreq,
                maxFreqKhz = maxFreq,
                frequencyRatioPct = freqRatio,
                isOnline = online,
            )
        }

        val (totalCurKhz, totalMaxKhz, aggregateRatioPct) = computeAggregateFrequencyActivity(coreInfos)

        val onlineCount = parseCpuRangeCount(readTextFile("/sys/devices/system/cpu/online"))
            ?: coreInfos.count { it.isOnline == true }.takeIf { it > 0 }
        val curFreqPrimary = coreInfos.firstNotNullOfOrNull { it.currentFreqKhz }
        val maxFreqPrimary = coreInfos.mapNotNull { it.maxFreqKhz }.maxOrNull()

        val nextHistory = if (totalUsage != null) {
            (previousHistory + totalUsage).takeLast(HISTORY_LIMIT)
        } else {
            previousHistory
        }
        val nextFreqHistory = if (aggregateRatioPct != null) {
            (previousFrequencyHistory + aggregateRatioPct).takeLast(HISTORY_LIMIT)
        } else {
            previousFrequencyHistory
        }

        val note = when {
            totalUsage != null && perCoreUsage.isNotEmpty() ->
                "Real CPU total and per-core utilization computed from /proc/stat deltas."
            totalUsage != null ->
                "Real total CPU utilization from /proc/stat delta. Per-core counters unavailable."
            !statResult.fileReadable ->
                "Live CPU % unavailable: /proc/stat is restricted by Android SELinux (non-root). Frequency activity shown when exposed."
            else ->
                "Baseline /proc/stat sample recorded; waiting for next tick delta."
        }

        return CpuMonitorSnapshot(
            modelName = model,
            architecture = arch,
            coreCount = cores,
            onlineCoreCount = onlineCount,
            totalUsagePct = totalUsage,
            perCoreInfo = coreInfos,
            perCoreUsageSupported = perCoreUsage.isNotEmpty(),
            currentFreqKhz = curFreqPrimary,
            maxFreqKhz = maxFreqPrimary,
            totalCurrentFreqKhz = totalCurKhz,
            totalMaxFreqKhz = totalMaxKhz,
            aggregateFrequencyRatioPct = aggregateRatioPct,
            frequencyHistory = nextFreqHistory,
            temperatureC = cpuTemp,
            loadAverage = loadAvg,
            usageHistory = nextHistory,
            statusNote = note,
            timestampMs = now,
        )
    }

    fun sampleMemory(previousHistory: List<Float> = emptyList()): MemoryMonitorSnapshot {
        val now = System.currentTimeMillis()
        val memInfoMap = parseProcMemInfo(fileFor("/proc/meminfo"))

        var totalBytes = (memInfoMap["MemTotal"] ?: 0L) * 1024L
        var availableBytes = (memInfoMap["MemAvailable"] ?: 0L) * 1024L
        var isLowMemory = false
        var sourceNote = if (memInfoMap.isNotEmpty()) "/proc/meminfo" else "Unavailable"

        if (context != null) {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            if (am != null) {
                val info = ActivityManager.MemoryInfo()
                am.getMemoryInfo(info)
                if (totalBytes <= 0L) totalBytes = info.totalMem
                if (availableBytes <= 0L) availableBytes = info.availMem
                isLowMemory = info.lowMemory
                sourceNote = if (memInfoMap.isNotEmpty()) {
                    "ActivityManager + /proc/meminfo"
                } else {
                    "ActivityManager.MemoryInfo"
                }
            }
        }

        val usedBytes = max(0L, totalBytes - availableBytes)
        val usagePct = computeMemoryUsagePercent(totalBytes, availableBytes)
        val nextHistory = if (totalBytes > 0L) {
            (previousHistory + usagePct).takeLast(HISTORY_LIMIT)
        } else {
            previousHistory
        }

        val freeBytes = memInfoMap["MemFree"]?.let { it * 1024L }
        val cachedBytes = memInfoMap["Cached"]?.let { it * 1024L }
        val buffersBytes = memInfoMap["Buffers"]?.let { it * 1024L }
        val swapTotalBytes = memInfoMap["SwapTotal"]?.let { it * 1024L }
        val swapFreeBytes = memInfoMap["SwapFree"]?.let { it * 1024L }

        val ownPssBytes = runCatching {
            val dbg = Debug.MemoryInfo()
            Debug.getMemoryInfo(dbg)
            dbg.totalPss.toLong() * 1024L
        }.getOrDefault(0L)

        return MemoryMonitorSnapshot(
            totalBytes = totalBytes,
            usedBytes = usedBytes,
            availableBytes = availableBytes,
            freeBytes = freeBytes,
            cachedBytes = cachedBytes,
            buffersBytes = buffersBytes,
            swapTotalBytes = swapTotalBytes,
            swapFreeBytes = swapFreeBytes,
            ownAppPssBytes = ownPssBytes,
            usagePct = usagePct,
            isLowMemory = isLowMemory,
            usageHistory = nextHistory,
            sourceNote = sourceNote,
            timestampMs = now,
        )
    }

    fun readStorageVolumes(): List<StorageVolumeInfo> {
        val volumes = mutableListOf<StorageVolumeInfo>()
        val internalPath = Environment.getDataDirectory()
        statFsVolume("Internal Storage", internalPath, isExternal = false)?.let { volumes.add(it) }

        val ctx = context
        if (ctx != null) {
            val externalDirs = runCatching { ctx.getExternalFilesDirs(null) }.getOrNull().orEmpty()
            val internalCanonical = runCatching { internalPath.canonicalPath }.getOrDefault(internalPath.absolutePath)
            val seenPaths = mutableSetOf(internalCanonical)
            externalDirs.filterNotNull().forEachIndexed { idx, dir ->
                val state = runCatching { Environment.getExternalStorageState(dir) }.getOrNull()
                if (state != Environment.MEDIA_MOUNTED && state != Environment.MEDIA_MOUNTED_READ_ONLY) return@forEachIndexed
                // Skip emulated primary volume that mirrors internal storage capacity
                val isRemovable = runCatching { Environment.isExternalStorageRemovable(dir) }.getOrDefault(false)
                if (!isRemovable) return@forEachIndexed
                val canonical = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
                if (seenPaths.add(canonical)) {
                    val label = if (idx == 0) "External Storage" else "SD Card / Volume ${idx + 1}"
                    statFsVolume(label, dir, isExternal = true)?.let { volumes.add(it) }
                }
            }
        }
        return volumes
    }

    private fun statFsVolume(label: String, dir: File, isExternal: Boolean): StorageVolumeInfo? {
        return runCatching {
            val stat = StatFs(dir.path)
            val total = stat.totalBytes
            val avail = stat.availableBytes
            if (total <= 0L) return@runCatching null
            val used = max(0L, total - avail)
            val pct = ((used.toFloat() / total.toFloat()) * 100f).coerceIn(0f, 100f)
            StorageVolumeInfo(
                label = label,
                path = dir.absolutePath,
                isExternal = isExternal,
                totalBytes = total,
                usedBytes = used,
                availableBytes = avail,
                usagePct = pct,
            )
        }.getOrNull()
    }

    private data class ProcStatResult(
        val fileReadable: Boolean,
        val totalUsagePct: Float?,
        val perCoreUsagePct: Map<Int, Float>,
    )

    private fun readProcStatDeltas(): ProcStatResult {
        val file = fileFor("/proc/stat")
        if (!runCatching { file.exists() && file.canRead() }.getOrDefault(false)) {
            return ProcStatResult(false, null, emptyMap())
        }
        return try {
            val lines = file.useLines { seq -> seq.take(64).toList() }
            var totalPct: Float? = null
            val corePcts = mutableMapOf<Int, Float>()

            for (line in lines) {
                val trimmed = line.trim()
                if (trimmed.startsWith("cpu ")) {
                    val ticks = parseCpuStatLine(trimmed) ?: continue
                    val prev = prevTotalTicks
                    prevTotalTicks = ticks
                    if (prev != null) {
                        totalPct = computeCpuUsagePercent(prev, ticks)
                    }
                } else if (trimmed.startsWith("cpu") && trimmed.getOrNull(3)?.isDigit() == true) {
                    val token = trimmed.substringBefore(' ')
                    val coreIndex = token.removePrefix("cpu").toIntOrNull() ?: continue
                    val ticks = parseCpuStatLine(trimmed) ?: continue
                    val prev = prevCoreTicks[coreIndex]
                    prevCoreTicks[coreIndex] = ticks
                    if (prev != null) {
                        computeCpuUsagePercent(prev, ticks)?.let { corePcts[coreIndex] = it }
                    }
                }
            }
            ProcStatResult(true, totalPct, corePcts)
        } catch (_: Exception) {
            ProcStatResult(false, null, emptyMap())
        }
    }

    private fun readCpuModel(): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val socModel = Build.SOC_MODEL
            val socMfg = Build.SOC_MANUFACTURER
            if (!socModel.isNullOrBlank() && !socModel.equals("unknown", true)) {
                return if (!socMfg.isNullOrBlank() && !socMfg.equals("unknown", true)) {
                    "$socMfg $socModel"
                } else socModel
            }
        }
        val cpuInfo = readTextFile("/proc/cpuinfo")
        if (!cpuInfo.isNullOrBlank()) {
            val lines = cpuInfo.lines()
            val candidate = lines.firstOrNull { it.startsWith("Hardware", true) }
                ?: lines.firstOrNull { it.startsWith("model name", true) }
            val parsed = candidate?.substringAfter(":")?.trim()
            if (!parsed.isNullOrBlank()) return parsed
        }
        return Build.HARDWARE?.takeIf { it.isNotBlank() } ?: "Unavailable"
    }

    private fun readCpuArchitecture(): String {
        val abis = Build.SUPPORTED_ABIS?.filter { !it.isNullOrBlank() }.orEmpty()
        return if (abis.isNotEmpty()) abis.joinToString(", ") else System.getProperty("os.arch") ?: "Unavailable"
    }

    private fun readCoreCount(): Int {
        return max(1, Runtime.getRuntime().availableProcessors())
    }

    private fun readLoadAverage(): String? {
        val raw = readTextFile("/proc/loadavg") ?: return null
        val parts = raw.split(Regex("\\s+")).take(3)
        return if (parts.size == 3) parts.joinToString("  ") else null
    }

    private fun readCpuTemperatureC(): Float? {
        val thermalDir = fileFor("/sys/class/thermal")
        if (!runCatching { thermalDir.exists() && thermalDir.canRead() }.getOrDefault(false)) return null
        return runCatching {
            val zones = thermalDir.listFiles { f -> f.name.startsWith("thermal_zone") }.orEmpty().take(24)
            for (zone in zones) {
                val type = File(zone, "type").takeIf { it.canRead() }?.readText()?.trim()?.lowercase().orEmpty()
                if ("cpu" in type || "soc" in type || "ap" in type || "tsens" in type) {
                    val tempRaw = File(zone, "temp").takeIf { it.canRead() }?.readText()?.trim()?.toFloatOrNull() ?: continue
                    val normalized = when {
                        tempRaw >= 1000f -> tempRaw / 1000f
                        tempRaw >= 150f -> tempRaw / 10f
                        else -> tempRaw
                    }
                    if (normalized in 5f..125f) return@runCatching normalized
                }
            }
            null
        }.getOrNull()
    }

    private fun readTextFile(path: String): String? {
        val file = fileFor(path)
        return runCatching {
            if (!file.exists() || !file.canRead()) return@runCatching null
            file.readText().trim().takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    private fun readLongFile(path: String): Long? {
        return readTextFile(path)?.split(Regex("\\s+"))?.firstOrNull()?.toLongOrNull()
    }

    private fun fileFor(path: String): File {
        return if (rootPrefix.isEmpty()) File(path) else File(rootPrefix, path.removePrefix("/"))
    }

    companion object {
        const val HISTORY_LIMIT = 60

        internal fun parseCpuStatLine(line: String): CpuTicks? {
            val tokens = line.trim().split(Regex("\\s+")).drop(1).mapNotNull { it.toLongOrNull() }
            if (tokens.size < 4) return null
            val idle = tokens[3] + (tokens.getOrNull(4) ?: 0L)
            val total = tokens.sum()
            return CpuTicks(total = total, idle = idle)
        }

        internal fun computeCpuUsagePercent(previous: CpuTicks, current: CpuTicks): Float? {
            val dTotal = current.total - previous.total
            if (dTotal <= 0L) return null
            val dIdle = (current.idle - previous.idle).coerceIn(0L, dTotal)
            return (((dTotal - dIdle).toFloat() / dTotal.toFloat()) * 100f).coerceIn(0f, 100f)
        }

        internal fun computeFrequencyRatioPct(currentFreqKhz: Long?, maxFreqKhz: Long?): Float? {
            if (currentFreqKhz == null || maxFreqKhz == null || currentFreqKhz <= 0L || maxFreqKhz <= 0L) {
                return null
            }
            return ((currentFreqKhz.toFloat() / maxFreqKhz.toFloat()) * 100f).coerceIn(0f, 100f)
        }

        internal fun computeAggregateFrequencyActivity(
            cores: List<CpuCoreInfo>,
        ): Triple<Long?, Long?, Float?> {
            val onlineWithBoth = cores.filter { core ->
                core.isOnline != false &&
                    core.currentFreqKhz != null && core.currentFreqKhz > 0L &&
                    core.maxFreqKhz != null && core.maxFreqKhz > 0L
            }
            if (onlineWithBoth.isEmpty()) return Triple(null, null, null)
            val totalCur = onlineWithBoth.sumOf { it.currentFreqKhz!! }
            val totalMax = onlineWithBoth.sumOf { it.maxFreqKhz!! }
            val ratio = if (totalMax > 0L) {
                ((totalCur.toFloat() / totalMax.toFloat()) * 100f).coerceIn(0f, 100f)
            } else null
            return Triple(totalCur, totalMax, ratio)
        }

        internal fun computeMemoryUsagePercent(totalBytes: Long, availableBytes: Long): Float {
            if (totalBytes <= 0L) return 0f
            val used = max(0L, totalBytes - availableBytes.coerceIn(0L, totalBytes))
            return ((used.toFloat() / totalBytes.toFloat()) * 100f).coerceIn(0f, 100f)
        }

        internal fun parseProcMemInfo(file: File): Map<String, Long> {
            val result = mutableMapOf<String, Long>()
            return runCatching {
                if (!file.exists() || !file.canRead()) return@runCatching emptyMap()
                file.useLines { lines ->
                    for (line in lines.take(64)) {
                        val parts = line.split(":")
                        if (parts.size < 2) continue
                        val key = parts[0].trim()
                        val value = parts[1].trim().split(Regex("\\s+")).firstOrNull()?.toLongOrNull() ?: continue
                        result[key] = value
                    }
                }
                result
            }.getOrDefault(emptyMap())
        }

        internal fun parseCpuRangeCount(raw: String?): Int? {
            if (raw.isNullOrBlank()) return null
            return try {
                raw.split(",").sumOf { part ->
                    val trimmed = part.trim()
                    if (trimmed.contains("-")) {
                        val bounds = trimmed.split("-")
                        val start = bounds.getOrNull(0)?.toIntOrNull() ?: return null
                        val end = bounds.getOrNull(1)?.toIntOrNull() ?: return null
                        (end - start + 1).coerceAtLeast(0)
                    } else {
                        trimmed.toIntOrNull()?.let { 1 } ?: return null
                    }
                }.takeIf { it > 0 }
            } catch (_: Exception) {
                null
            }
        }
    }
}
