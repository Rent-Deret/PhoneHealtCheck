package com.example.hardware

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import com.example.domain.engine.DiagnosticCoreEngine
import com.example.domain.model.BatteryTelemetry
import com.example.domain.model.DataSourceType
import kotlin.math.abs
import kotlin.math.roundToInt

interface BatteryHardwareProvider {
    fun readSnapshot(): BatteryTelemetry
}

class AndroidBatteryProvider(private val context: Context) : BatteryHardwareProvider {

    private val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager

    private val cachedPowerProfileCapacityMah: Int? by lazy { readPowerProfileDesignCapacity() }

    override fun readSnapshot(): BatteryTelemetry {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val percentage = if (level >= 0 && scale > 0) {
            ((level * 100f) / scale).roundToInt().coerceIn(0, 100)
        } else {
            batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                ?.takeIf { it in 0..100 } ?: 0
        }

        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
            ?: BatteryManager.BATTERY_STATUS_UNKNOWN
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val statusLabel = when (status) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
            BatteryManager.BATTERY_STATUS_FULL -> "Full"
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Not Charging"
            else -> "Unknown"
        }

        val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val plugTypeLabel = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC Adapter"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB Port"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless Charger"
            BatteryManager.BATTERY_PLUGGED_DOCK -> "Dock"
            else -> "On Battery"
        }

        val health = intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
            ?: BatteryManager.BATTERY_HEALTH_UNKNOWN
        val osHealthLabel = when (health) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "Unspecified Failure"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            else -> "Unknown"
        }

        val isPresent = intent?.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true) ?: true
        val technology = intent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)?.takeIf { it.isNotBlank() }

        val rawVoltage = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
        val voltageMv = rawVoltage.takeIf { it > 0 }?.let {
            // Very rarely older kernels return volts instead of millivolts
            if (it in 1..20) it * 1000 else it
        }

        val rawTemp = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val temperatureC = if (rawTemp != Int.MIN_VALUE && rawTemp > -300 && rawTemp < 1500) {
            rawTemp / 10f
        } else null

        val rawCurrentNow = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
            ?.takeIf { it != Int.MIN_VALUE && it != Int.MAX_VALUE }
        val rawCurrentAvg = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE)
            ?.takeIf { it != Int.MIN_VALUE && it != Int.MAX_VALUE }

        val currentNowMa = normalizeCurrentToMa(rawCurrentNow, isCharging)
        val currentAvgMa = normalizeCurrentToMa(rawCurrentAvg, isCharging)

        val rawChargeCounter = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
            ?.takeIf { it > 0 && it != Int.MAX_VALUE }
        val chargeCounterMah = rawChargeCounter?.let { value ->
            // Android spec: charge counter is in microampere-hours (µAh)
            if (value > 20_000) value / 1000 else value
        }

        val cycleCount = if (Build.VERSION.SDK_INT >= 34) {
            intent?.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1)?.takeIf { it >= 0 }
        } else {
            null
        }

        // Design capacity: use Android PowerProfile reflection strictly as ESTIMATED/OEM if available
        val designCapacityMah = cachedPowerProfileCapacityMah
        val capacitySource = if (designCapacityMah != null) {
            DataSourceType.MANUFACTURER_REPORTED
        } else {
            DataSourceType.UNSUPPORTED
        }

        // Degradation estimate only when both chargeCounter (at high %) & designCapacity are valid
        val estimatedDegradationPct = if (
            chargeCounterMah != null &&
            designCapacityMah != null &&
            designCapacityMah in 800..15000 &&
            percentage >= 60
        ) {
            val projectedFullMah = chargeCounterMah / (percentage / 100f)
            if (projectedFullMah in 500f..(designCapacityMah * 1.15f)) {
                val ratio = (projectedFullMah / designCapacityMah) * 100f
                (100f - ratio).coerceIn(0f, 80f)
            } else null
        } else null

        val healthRating = DiagnosticCoreEngine.classifyBatteryHealth(
            osHealthCode = health,
            estimatedDegradationPct = estimatedDegradationPct,
            cycleCount = cycleCount,
            isPresent = isPresent,
        )

        val powerWatts = if (currentNowMa != null && voltageMv != null) {
            val w = (abs(currentNowMa) / 1000f) * (voltageMv / 1000f)
            w.takeIf { it in 0f..250f }
        } else null

        val chargingTechLabel = when {
            !isCharging -> "Not Charging"
            plugged == BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless Charging"
            plugged == BatteryManager.BATTERY_PLUGGED_USB -> "USB Standard"
            powerWatts != null && powerWatts >= 25f -> "Fast / Super Charge"
            powerWatts != null && powerWatts >= 12f -> "Fast Charge (AC)"
            plugged == BatteryManager.BATTERY_PLUGGED_AC -> "Standard AC Charge"
            else -> "Connected"
        }

        val currentDirectionLabel = when {
            currentNowMa == null -> "Unavailable"
            isCharging && currentNowMa > 20 -> "Charging (+)"
            !isCharging && currentNowMa < -20 -> "Discharging (-)"
            abs(currentNowMa) <= 20 -> "Idle / Balanced"
            isCharging -> "Charging"
            else -> "Discharging"
        }

        val effectiveCurrentMa = currentAvgMa?.takeIf { abs(it) >= 50 } ?: currentNowMa?.takeIf { abs(it) >= 50 }
        val estimatedTimeMinutes: Int? = if (effectiveCurrentMa != null) {
            val absMa = abs(effectiveCurrentMa).toFloat()
            val fullCapacityMah = designCapacityMah?.toFloat()
                ?: if (chargeCounterMah != null && percentage >= 20) (chargeCounterMah / (percentage / 100f)) else null
            if (fullCapacityMah != null && fullCapacityMah in 800f..15000f) {
                if (isCharging && percentage < 100 && effectiveCurrentMa > 0) {
                    val remainingMah = fullCapacityMah * ((100 - percentage) / 100f)
                    ((remainingMah / absMa) * 60f).roundToInt().coerceIn(1, 960)
                } else if (!isCharging && percentage > 0) {
                    val availableMah = chargeCounterMah?.toFloat() ?: (fullCapacityMah * (percentage / 100f))
                    ((availableMah / absMa) * 60f).roundToInt().coerceIn(1, 6000)
                } else null
            } else null
        } else null

        val powerSaveMode = powerManager?.isPowerSaveMode ?: false

        return BatteryTelemetry(
            percentage = percentage,
            statusCode = status,
            statusLabel = statusLabel,
            isCharging = isCharging,
            plugTypeLabel = plugTypeLabel,
            chargingTechLabel = chargingTechLabel,
            healthCode = health,
            osHealthLabel = osHealthLabel,
            healthRating = healthRating,
            technology = technology,
            voltageMv = voltageMv,
            temperatureC = temperatureC,
            currentNowMa = currentNowMa,
            currentAvgMa = currentAvgMa,
            rawCurrentNow = rawCurrentNow,
            chargeCounterMah = chargeCounterMah,
            cycleCount = cycleCount,
            estimatedDesignCapacityMah = designCapacityMah,
            estimatedCapacitySource = capacitySource,
            estimatedDegradationPct = estimatedDegradationPct,
            estimatedPowerWatts = powerWatts,
            estimatedTimeMinutes = estimatedTimeMinutes,
            isTimeToFull = isCharging,
            currentDirectionLabel = currentDirectionLabel,
            isPresent = isPresent,
            powerSaveMode = powerSaveMode,
        )
    }

    private fun normalizeCurrentToMa(rawValue: Int?, isCharging: Boolean): Int? {
        if (rawValue == null) return null
        if (rawValue == 0) return 0
        // Android API specifies microamps (µA), though some OEMs return milliamps (mA)
        val absRaw = abs(rawValue)
        val magnitudeMa = if (absRaw > 15_000) absRaw / 1000 else absRaw
        if (magnitudeMa > 30_000) return null // Invalid sentinel garbage value
        // Normalize sign convention clearly: + while charging, - while discharging
        return if (isCharging) magnitudeMa else -magnitudeMa
    }

    private fun readPowerProfileDesignCapacity(): Int? {
        return try {
            val clazz = Class.forName("com.android.internal.os.PowerProfile")
            val ctor = clazz.getConstructor(Context::class.java)
            val instance = ctor.newInstance(context)
            val method = clazz.getMethod("getBatteryCapacity")
            val capacity = (method.invoke(instance) as? Double) ?: return null
            val rounded = capacity.roundToInt()
            if (rounded in 800..15000) rounded else null
        } catch (_: Exception) {
            null
        }
    }
}
