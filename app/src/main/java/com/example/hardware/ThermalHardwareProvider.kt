package com.example.hardware

import android.content.Context
import android.os.Build
import android.os.PowerManager
import com.example.domain.model.DataSourceType
import com.example.domain.model.ThermalCondition
import com.example.domain.model.ThermalTelemetry
import com.example.domain.model.ThermalZoneReading
import java.io.File

interface ThermalHardwareProvider {
    fun readSnapshot(batteryTempC: Float?, isCharging: Boolean): ThermalTelemetry
}

class AndroidThermalProvider(private val context: Context) : ThermalHardwareProvider {

    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager

    override fun readSnapshot(batteryTempC: Float?, isCharging: Boolean): ThermalTelemetry {
        val statusCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                powerManager?.currentThermalStatus ?: -1
            } catch (_: Exception) {
                -1
            }
        } else {
            -1
        }

        val thermalCondition = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            when (statusCode) {
                PowerManager.THERMAL_STATUS_NONE -> ThermalCondition.NORMAL
                PowerManager.THERMAL_STATUS_LIGHT -> ThermalCondition.LIGHT
                PowerManager.THERMAL_STATUS_MODERATE -> ThermalCondition.MODERATE
                PowerManager.THERMAL_STATUS_SEVERE -> ThermalCondition.SEVERE
                PowerManager.THERMAL_STATUS_CRITICAL -> ThermalCondition.CRITICAL
                PowerManager.THERMAL_STATUS_EMERGENCY -> ThermalCondition.EMERGENCY
                PowerManager.THERMAL_STATUS_SHUTDOWN -> ThermalCondition.SHUTDOWN
                else -> ThermalCondition.UNKNOWN
            }
        } else {
            ThermalCondition.UNKNOWN
        }

        val headroom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val value = powerManager?.getThermalHeadroom(10)
                if (value != null && !value.isNaN() && value > 0f && value < 10f) value else null
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }

        // Safely probe publicly readable thermal zones without root. Never invent values.
        val zones = probeReadableThermalZones()
        val cpuZone = zones.firstOrNull {
            it.name.contains("cpu", ignoreCase = true) ||
                it.name.contains("tsens", ignoreCase = true) ||
                it.name.contains("soc", ignoreCase = true) ||
                it.name.contains("ap", ignoreCase = true)
        }
        val gpuZone = zones.firstOrNull {
            it.name.contains("gpu", ignoreCase = true) ||
                it.name.contains("adreno", ignoreCase = true) ||
                it.name.contains("mali", ignoreCase = true)
        }

        return ThermalTelemetry(
            batteryTempC = batteryTempC,
            cpuTempC = cpuZone?.temperatureC,
            cpuTempSource = if (cpuZone != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
            gpuTempC = gpuZone?.temperatureC,
            gpuTempSource = if (gpuZone != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
            thermalStatusCode = statusCode,
            thermalCondition = thermalCondition,
            thermalHeadroom = headroom,
            isCharging = isCharging,
            zones = zones,
        )
    }

    private fun probeReadableThermalZones(): List<ThermalZoneReading> {
        val result = mutableListOf<ThermalZoneReading>()
        try {
            val baseDir = File("/sys/class/thermal")
            if (!baseDir.exists() || !baseDir.canRead()) return emptyList()
            val dirs = baseDir.listFiles { file -> file.name.startsWith("thermal_zone") } ?: return emptyList()
            for (zoneDir in dirs.take(20)) {
                val typeFile = File(zoneDir, "type")
                val tempFile = File(zoneDir, "temp")
                if (!typeFile.canRead() || !tempFile.canRead()) continue
                val typeName = runCatching { typeFile.readText().trim() }.getOrNull() ?: continue
                val rawTemp = runCatching { tempFile.readText().trim().toFloatOrNull() }.getOrNull() ?: continue
                val tempC = when {
                    rawTemp > 1000f -> rawTemp / 1000f
                    rawTemp > 150f -> rawTemp / 10f
                    else -> rawTemp
                }
                if (tempC in -10f..120f) {
                    result.add(
                        ThermalZoneReading(
                            name = typeName,
                            temperatureC = tempC,
                            source = DataSourceType.MEASURED,
                        ),
                    )
                }
            }
        } catch (_: Exception) {
            // SELinux routinely restricts /sys/class/thermal on production builds; return empty safely
        }
        return result
    }
}
