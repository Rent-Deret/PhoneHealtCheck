package com.example.hardware

import com.example.domain.model.KernelNodeProbe
import com.example.domain.model.KernelNodeStatus
import com.example.domain.model.KernelSnapshot
import java.io.File
import java.io.IOException

/**
 * Layer 2 — Permission-aware, strictly READ-ONLY Linux kernel probe manager.
 *
 * Security & non-root guarantees:
 * - Never executes su/magisk or attempts privilege escalation.
 * - Never writes to sysfs, procfs, or battery driver registers.
 * - Gracefully handles missing nodes, SELinux denials (SecurityException),
 *   I/O errors (IOException), empty files, and malformed values.
 */
interface AdaptiveHardwareAccess {
    fun probeKernelSnapshot(): KernelSnapshot
    fun readNode(path: String, subsystem: String, detail: String = ""): KernelNodeProbe
}

class AdaptiveHardwareAccessManager(
    private val rootPrefix: String = "",
) : AdaptiveHardwareAccess {

    private var prevCpuTotal: Long? = null
    private var prevCpuIdle: Long? = null

    override fun readNode(path: String, subsystem: String, detail: String): KernelNodeProbe {
        val now = System.currentTimeMillis()
        val file = if (rootPrefix.isEmpty()) File(path) else File(rootPrefix, path.removePrefix("/"))
        return try {
            if (!file.exists()) {
                return KernelNodeProbe(
                    path = path,
                    subsystem = subsystem,
                    status = KernelNodeStatus.MISSING,
                    detail = detail.ifBlank { "Node does not exist on this device kernel." },
                    timestampMs = now,
                )
            }
            if (!file.canRead()) {
                return KernelNodeProbe(
                    path = path,
                    subsystem = subsystem,
                    status = KernelNodeStatus.PERMISSION_DENIED,
                    detail = detail.ifBlank { "Restricted by Android SELinux or kernel file permissions (non-root)." },
                    timestampMs = now,
                )
            }
            val text = file.bufferedReader().use { reader ->
                val sb = StringBuilder()
                var chars = 0
                val buf = CharArray(256)
                while (chars < 4096) {
                    val read = reader.read(buf)
                    if (read <= 0) break
                    sb.append(buf, 0, read)
                    chars += read
                }
                sb.toString().trim()
            }
            if (text.isEmpty()) {
                KernelNodeProbe(
                    path = path,
                    subsystem = subsystem,
                    status = KernelNodeStatus.EMPTY,
                    detail = detail.ifBlank { "Node exists and is readable, but returned an empty value." },
                    timestampMs = now,
                )
            } else {
                KernelNodeProbe(
                    path = path,
                    subsystem = subsystem,
                    status = KernelNodeStatus.READABLE,
                    rawValue = text.lines().firstOrNull()?.take(180) ?: text.take(180),
                    detail = detail.ifBlank { "Read-only kernel value retrieved successfully." },
                    timestampMs = now,
                )
            }
        } catch (_: SecurityException) {
            KernelNodeProbe(
                path = path,
                subsystem = subsystem,
                status = KernelNodeStatus.PERMISSION_DENIED,
                detail = "Access denied by SELinux policy (SecurityException).",
                timestampMs = now,
            )
        } catch (e: IOException) {
            KernelNodeProbe(
                path = path,
                subsystem = subsystem,
                status = KernelNodeStatus.PERMISSION_DENIED,
                detail = "Read blocked or unsupported by kernel (${e.javaClass.simpleName}).",
                timestampMs = now,
            )
        } catch (_: Exception) {
            KernelNodeProbe(
                path = path,
                subsystem = subsystem,
                status = KernelNodeStatus.INVALID_FORMAT,
                detail = "Unexpected error while probing node safely.",
                timestampMs = now,
            )
        }
    }

    override fun probeKernelSnapshot(): KernelSnapshot {
        val probes = mutableListOf<KernelNodeProbe>()
        val now = System.currentTimeMillis()

        // 1. /sys/class/power_supply/ battery directory discovery (strictly read-only)
        val psDir = locateBatterySupplyDir()
        val psBasePath = psDir?.absolutePath?.removePrefix(rootPrefix)?.let {
            if (it.startsWith("/")) it else "/$it"
        } ?: "/sys/class/power_supply/battery"

        val voltageProbe = readNode("$psBasePath/voltage_now", "Power Supply", "Battery voltage (µV/mV)")
        val currentProbe = readNode("$psBasePath/current_now", "Power Supply", "Battery current (µA/mA)")
        val tempProbe = readNode("$psBasePath/temp", "Power Supply", "Battery temperature (0.1 °C)")
        val chargeCounterProbe = readNode("$psBasePath/charge_counter", "Power Supply", "Instantaneous charge counter (µAh)")
        val chargeFullProbe = readNode("$psBasePath/charge_full", "Power Supply", "Full-charge capacity (µAh)")
        val chargeFullDesignProbe = readNode("$psBasePath/charge_full_design", "Power Supply", "Design capacity (µAh)")
        val cycleCountProbe = readNode("$psBasePath/cycle_count", "Power Supply", "Charge cycle counter")
        val capacityProbe = readNode("$psBasePath/capacity", "Power Supply", "Kernel SoC percentage")
        val statusProbe = readNode("$psBasePath/status", "Power Supply", "Driver charging status")
        val healthProbe = readNode("$psBasePath/health", "Power Supply", "Driver battery health")
        val techProbe = readNode("$psBasePath/technology", "Power Supply", "Cell chemistry")

        probes.addAll(
            listOf(
                voltageProbe,
                currentProbe,
                tempProbe,
                chargeCounterProbe,
                chargeFullProbe,
                chargeFullDesignProbe,
                cycleCountProbe,
                capacityProbe,
                statusProbe,
                healthProbe,
                techProbe,
            ),
        )

        // 2. /sys/class/thermal/ availability probe
        val thermalBase = if (rootPrefix.isEmpty()) File("/sys/class/thermal") else File(rootPrefix, "sys/class/thermal")
        val thermalReadable = runCatching { thermalBase.exists() && thermalBase.canRead() }.getOrDefault(false)
        probes.add(
            if (thermalReadable) {
                val zoneCount = runCatching {
                    thermalBase.listFiles { f -> f.name.startsWith("thermal_zone") }?.size ?: 0
                }.getOrDefault(0)
                KernelNodeProbe(
                    path = "/sys/class/thermal",
                    subsystem = "Thermal",
                    status = if (zoneCount > 0) KernelNodeStatus.READABLE else KernelNodeStatus.EMPTY,
                    rawValue = "$zoneCount zone(s)",
                    detail = if (zoneCount > 0) "Thermal sysfs directory exposed." else "Directory accessible but lists no thermal zones.",
                    timestampMs = now,
                )
            } else {
                KernelNodeProbe(
                    path = "/sys/class/thermal",
                    subsystem = "Thermal",
                    status = if (runCatching { thermalBase.exists() }.getOrDefault(false)) {
                        KernelNodeStatus.PERMISSION_DENIED
                    } else KernelNodeStatus.MISSING,
                    detail = "Often blocked by SELinux on non-rooted Android 10+; PowerManager thermal API is used instead.",
                    timestampMs = now,
                )
            },
        )

        // 3. /proc/meminfo
        val memFile = if (rootPrefix.isEmpty()) File("/proc/meminfo") else File(rootPrefix, "proc/meminfo")
        val memMap = parseMemInfo(memFile)
        probes.add(
            if (memMap.isNotEmpty()) {
                KernelNodeProbe(
                    path = "/proc/meminfo",
                    subsystem = "Memory",
                    status = KernelNodeStatus.READABLE,
                    rawValue = memMap["MemAvailable"]?.let { "MemAvailable: $it kB" } ?: "MemTotal: ${memMap["MemTotal"]} kB",
                    detail = "Parsed ${memMap.size} kernel memory counters.",
                    timestampMs = now,
                )
            } else {
                readNode("/proc/meminfo", "Memory", "Kernel memory statistics")
            },
        )

        // 4. /proc/stat (CPU utilization delta)
        val statFile = if (rootPrefix.isEmpty()) File("/proc/stat") else File(rootPrefix, "proc/stat")
        val cpuPct = readCpuUtilization(statFile)
        probes.add(
            if (cpuPct != null) {
                KernelNodeProbe(
                    path = "/proc/stat",
                    subsystem = "CPU",
                    status = KernelNodeStatus.READABLE,
                    rawValue = "%.1f%% busy".format(cpuPct),
                    detail = "Calculated from sequential /proc/stat tick delta.",
                    timestampMs = now,
                )
            } else {
                val baseProbe = readNode("/proc/stat", "CPU", "Kernel CPU tick counters (restricted on Android 8+)")
                if (baseProbe.status == KernelNodeStatus.READABLE) {
                    baseProbe.copy(detail = "Baseline CPU sample recorded; waiting for next tick delta.")
                } else baseProbe
            },
        )

        // 5. /proc/uptime
        val uptimeProbe = readNode("/proc/uptime", "System", "Kernel monotonic uptime")
        val uptimeSec = uptimeProbe.rawValue
            ?.split(" ")
            ?.firstOrNull()
            ?.toDoubleOrNull()
            ?.toLong()
            ?.takeIf { it >= 0L }
        probes.add(uptimeProbe)

        // 6. /sys/devices/system/cpu/
        val cpuOnlineProbe = readNode("/sys/devices/system/cpu/online", "CPU", "Online CPU core range")
        val cpuMaxProbe = readNode("/sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_max_freq", "CPU", "Max freq cpu0 (kHz)")
        val cpuCurProbe = readNode("/sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq", "CPU", "Current freq cpu0 (kHz)")
        probes.addAll(listOf(cpuOnlineProbe, cpuMaxProbe, cpuCurProbe))

        val onlineCores = parseCpuRangeCount(cpuOnlineProbe.rawValue)

        return KernelSnapshot(
            probes = probes,
            powerSupplyDirName = psDir?.name,
            powerSupplyVoltageUv = parseLongNode(voltageProbe),
            powerSupplyCurrentUa = parseLongNode(currentProbe),
            powerSupplyTempDeciC = parseLongNode(tempProbe)?.toInt(),
            powerSupplyChargeCounterUah = parseLongNode(chargeCounterProbe),
            powerSupplyChargeFullUah = parseLongNode(chargeFullProbe),
            powerSupplyChargeFullDesignUah = parseLongNode(chargeFullDesignProbe),
            powerSupplyCycleCount = parseLongNode(cycleCountProbe)?.toInt()?.takeIf { it >= 0 },
            powerSupplyCapacityPct = parseLongNode(capacityProbe)?.toInt()?.takeIf { it in 0..100 },
            powerSupplyStatus = statusProbe.rawValue,
            powerSupplyHealth = healthProbe.rawValue,
            powerSupplyTechnology = techProbe.rawValue,
            memTotalKb = memMap["MemTotal"],
            memAvailableKb = memMap["MemAvailable"],
            memFreeKb = memMap["MemFree"],
            cpuUsagePercent = cpuPct,
            uptimeSeconds = uptimeSec,
            cpuOnlineCores = onlineCores,
            cpuMaxFreqKhz = parseLongNode(cpuMaxProbe)?.takeIf { it > 0L },
            cpuCurFreqKhz = parseLongNode(cpuCurProbe)?.takeIf { it > 0L },
            readableNodeCount = probes.count { it.status == KernelNodeStatus.READABLE },
            deniedNodeCount = probes.count { it.status == KernelNodeStatus.PERMISSION_DENIED },
            missingNodeCount = probes.count { it.status == KernelNodeStatus.MISSING },
            timestampMs = now,
        )
    }

    private fun locateBatterySupplyDir(): File? {
        val base = if (rootPrefix.isEmpty()) File("/sys/class/power_supply") else File(rootPrefix, "sys/class/power_supply")
        return try {
            if (!base.exists() || !base.canRead()) return null
            val preferredNames = listOf("battery", "BAT0", "BAT1", "bms", "main-battery")
            for (name in preferredNames) {
                val candidate = File(base, name)
                if (candidate.exists() && candidate.isDirectory) return candidate
            }
            val entries = base.listFiles() ?: return null
            entries.firstOrNull { dir ->
                dir.isDirectory && runCatching {
                    val typeFile = File(dir, "type")
                    typeFile.canRead() && typeFile.readText().trim().equals("Battery", ignoreCase = true)
                }.getOrDefault(false)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseLongNode(probe: KernelNodeProbe): Long? {
        if (probe.status != KernelNodeStatus.READABLE) return null
        return probe.rawValue?.trim()?.toLongOrNull()
    }

    private fun parseMemInfo(file: File): Map<String, Long> {
        val map = mutableMapOf<String, Long>()
        return try {
            if (!file.exists() || !file.canRead()) return emptyMap()
            file.useLines { lines ->
                for (line in lines.take(40)) {
                    val parts = line.split(":")
                    if (parts.size < 2) continue
                    val key = parts[0].trim()
                    val num = parts[1].trim().split(Regex("\\s+")).firstOrNull()?.toLongOrNull() ?: continue
                    map[key] = num
                }
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun readCpuUtilization(file: File): Float? {
        return try {
            if (!file.exists() || !file.canRead()) return null
            val cpuLine = file.useLines { lines -> lines.firstOrNull { it.startsWith("cpu ") } } ?: return null
            val values = cpuLine.trim().split(Regex("\\s+")).drop(1).mapNotNull { it.toLongOrNull() }
            if (values.size < 4) return null
            val idle = values[3] + (values.getOrNull(4) ?: 0L) // idle + iowait
            val total = values.sum()
            val prevT = prevCpuTotal
            val prevI = prevCpuIdle
            prevCpuTotal = total
            prevCpuIdle = idle
            if (prevT == null || prevI == null || total <= prevT) return null
            val dTotal = (total - prevT).toFloat()
            val dIdle = (idle - prevI).toFloat().coerceIn(0f, dTotal)
            (((dTotal - dIdle) / dTotal) * 100f).coerceIn(0f, 100f)
        } catch (_: Exception) {
            null
        }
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
