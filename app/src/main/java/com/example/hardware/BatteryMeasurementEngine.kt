package com.example.hardware

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import com.example.domain.engine.BatteryHealthCalculator
import com.example.domain.engine.DiagnosticCoreEngine
import com.example.domain.model.BatteryMeasurementReport
import com.example.domain.model.BatteryTelemetry
import com.example.domain.model.DataSourceType
import com.example.domain.model.KernelSnapshot
import com.example.domain.model.MeasuredValue
import com.example.domain.model.SectorObservation
import com.example.domain.model.SourceConfidence
import com.example.domain.model.ValueValidity
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Multi-layer BatteryMeasurementEngine combining:
 *  Layer 1: Android BatteryManager & ACTION_BATTERY_CHANGED sticky broadcast
 *  Layer 2: Read-only Linux /sys/class/power_supply/ nodes (via AdaptiveHardwareAccess)
 *  Layer 3: Validated historical charging-session capacity estimates
 *
 * Every displayed metric carries source, confidence, raw value, converted value,
 * timestamp, reliability note, and actionable unavailable reason + alternative.
 */
class BatteryMeasurementEngine(
    private val context: Context,
    private val kernelAccess: AdaptiveHardwareAccess,
) {

    private val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private val cachedPowerProfileCapacityMah: Int? by lazy { readPowerProfileDesignCapacity() }

    private var lastSignature: String? = null
    private var lastSignatureChangedMs: Long = System.currentTimeMillis()

    fun measure(
        kernelSnapshot: KernelSnapshot = kernelAccess.probeKernelSnapshot(),
        historicalObservations: List<SectorObservation> = emptyList(),
    ): BatteryMeasurementReport {
        val now = System.currentTimeMillis()
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val anomalies = mutableListOf<String>()

        // --- 1. Percentage (SoC) ---
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val frameworkPct = if (level >= 0 && scale > 0) {
            ((level * 100f) / scale).roundToInt().coerceIn(0, 100)
        } else null
        val propCapacity = safeBatteryIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }
        val kernelCapacity = kernelSnapshot.powerSupplyCapacityPct?.takeIf { it in 0..100 }

        val percentage = frameworkPct ?: propCapacity ?: kernelCapacity ?: 0
        val pctSource = when {
            frameworkPct != null -> DataSourceType.MEASURED to SourceConfidence.MEDIUM
            propCapacity != null -> DataSourceType.MEASURED to SourceConfidence.MEDIUM
            kernelCapacity != null -> DataSourceType.MEASURED to SourceConfidence.HIGH
            else -> DataSourceType.UNSUPPORTED to SourceConfidence.UNAVAILABLE
        }
        val pctDetail = when {
            frameworkPct != null -> "ACTION_BATTERY_CHANGED (level/scale)"
            propCapacity != null -> "BatteryManager.BATTERY_PROPERTY_CAPACITY"
            kernelCapacity != null -> "/sys/class/power_supply/${kernelSnapshot.powerSupplyDirName ?: "battery"}/capacity"
            else -> "No SoC source responded"
        }

        // --- 2. Charging Status & Plug Type ---
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
            ?: BatteryManager.BATTERY_STATUS_UNKNOWN
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL ||
            (status == BatteryManager.BATTERY_STATUS_UNKNOWN &&
                (kernelSnapshot.powerSupplyStatus.equals("Charging", true) || kernelSnapshot.powerSupplyStatus.equals("Full", true)))

        val statusLabel = when (status) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
            BatteryManager.BATTERY_STATUS_FULL -> "Full"
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Not Charging"
            else -> kernelSnapshot.powerSupplyStatus?.takeIf { it.isNotBlank() } ?: "Unknown"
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
            else -> kernelSnapshot.powerSupplyHealth?.takeIf { it.isNotBlank() } ?: "Unknown"
        }

        val isPresent = intent?.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true) ?: true
        val technology = intent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)?.takeIf { it.isNotBlank() }
            ?: kernelSnapshot.powerSupplyTechnology?.takeIf { it.isNotBlank() }

        // --- 3. Voltage (mV) ---
        val rawVoltageIntent = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)?.takeIf { it > 0 }
        val kernelVoltageRaw = kernelSnapshot.powerSupplyVoltageUv?.takeIf { it > 0L }
        val voltageMv = when {
            rawVoltageIntent != null -> if (rawVoltageIntent in 1..20) rawVoltageIntent * 1000 else rawVoltageIntent
            kernelVoltageRaw != null -> when {
                kernelVoltageRaw > 100_000L -> (kernelVoltageRaw / 1000L).toInt()
                kernelVoltageRaw in 1..20L -> (kernelVoltageRaw * 1000L).toInt()
                else -> kernelVoltageRaw.toInt()
            }
            else -> null
        }?.takeIf { it in 2000..12_000 }
        val voltageSource = when {
            kernelVoltageRaw != null && voltageMv != null -> SourceConfidence.HIGH
            rawVoltageIntent != null && voltageMv != null -> SourceConfidence.MEDIUM
            else -> SourceConfidence.UNAVAILABLE
        }
        val voltageDetail = when {
            kernelVoltageRaw != null && voltageMv != null -> "/sys/class/power_supply/${kernelSnapshot.powerSupplyDirName ?: "battery"}/voltage_now"
            rawVoltageIntent != null && voltageMv != null -> "ACTION_BATTERY_CHANGED.EXTRA_VOLTAGE"
            else -> "Voltage register unavailable"
        }

        // --- 4. Temperature (°C) ---
        val rawTempIntent = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val intentTempC = if (rawTempIntent != Int.MIN_VALUE && rawTempIntent > -300 && rawTempIntent < 1500) {
            rawTempIntent / 10f
        } else null
        val kernelTempRaw = kernelSnapshot.powerSupplyTempDeciC
        val kernelTempC = kernelTempRaw?.let { raw ->
            when {
                abs(raw) > 1500 -> raw / 1000f
                abs(raw) in 100..1500 || abs(raw) in 1..99 -> raw / 10f
                else -> null
            }
        }?.takeIf { it in -25f..95f }
        val temperatureC = intentTempC ?: kernelTempC
        val tempConfidence = when {
            kernelTempC != null -> SourceConfidence.HIGH
            intentTempC != null -> SourceConfidence.MEDIUM
            else -> SourceConfidence.UNAVAILABLE
        }

        // --- 5. Current (mA) ---
        val rawCurrentNowProp = safeBatteryIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val rawCurrentAvgProp = safeBatteryIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE)
        val kernelCurrentRaw = kernelSnapshot.powerSupplyCurrentUa
        val rawCurrentNow = rawCurrentNowProp ?: kernelCurrentRaw?.toInt()
        val (currentNowMa, currentUnitNote) = normalizeCurrentToMaWithUnit(rawCurrentNowProp?.toLong() ?: kernelCurrentRaw, isCharging)
        val (currentAvgMa, _) = normalizeCurrentToMaWithUnit(rawCurrentAvgProp?.toLong(), isCharging)

        // --- 6. Energy Counter (nWh) ---
        val energyCounterNwh = safeBatteryLongProperty(BatteryManager.BATTERY_PROPERTY_ENERGY_COUNTER)
            ?.takeIf { it > 0L && it != Long.MAX_VALUE }

        // --- 7. Design Capacity (Kernel -> PowerProfile OEM) ---
        val kernelDesignMah = BatteryHealthCalculator.normalizeCapacityToMah(kernelSnapshot.powerSupplyChargeFullDesignUah)
        val powerProfileDesignMah = cachedPowerProfileCapacityMah
        val designCapacityMah = kernelDesignMah ?: powerProfileDesignMah
        val designSource = when {
            kernelDesignMah != null -> DataSourceType.MEASURED
            powerProfileDesignMah != null -> DataSourceType.MANUFACTURER_REPORTED
            else -> DataSourceType.UNSUPPORTED
        }
        val designConfidence = when {
            kernelDesignMah != null -> SourceConfidence.HIGH
            powerProfileDesignMah != null -> SourceConfidence.MEDIUM
            else -> SourceConfidence.UNAVAILABLE
        }

        // --- 8. Charge Counter validation (CRITICAL: reject 1 mAh vs 5000 mAh etc.) ---
        val rawChargeCounterProp = safeBatteryIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)?.toLong()
        val rawChargeCounterKernel = kernelSnapshot.powerSupplyChargeCounterUah
        val rawChargeCounter = rawChargeCounterProp ?: rawChargeCounterKernel
        val ccValidation = BatteryHealthCalculator.validateChargeCounter(
            rawValue = rawChargeCounter,
            percentage = percentage,
            designCapacityMah = designCapacityMah,
        )
        val validChargeCounterMah = if (ccValidation.validity == ValueValidity.VALID) {
            ccValidation.convertedMah
        } else null
        if (ccValidation.validity == ValueValidity.SUSPICIOUS_OR_UNRELIABLE) {
            anomalies.add("Unreliable charge counter rejected: ${ccValidation.explanation}")
        }

        // --- 9. Full-Charge Capacity & Battery Health Calculation ---
        val measuredFccMah = BatteryHealthCalculator.normalizeCapacityToMah(kernelSnapshot.powerSupplyChargeFullUah)
        val estimatedFccMah = if (measuredFccMah == null) {
            BatteryHealthCalculator.estimateFullCapacityFromHistory(historicalObservations, designCapacityMah)
        } else null

        val healthCalc = BatteryHealthCalculator.calculateHealth(
            measuredFullChargeMah = measuredFccMah,
            estimatedFullChargeMah = estimatedFccMah,
            designCapacityMah = designCapacityMah,
            isPresent = isPresent,
        )

        // --- 10. Cycle Count ---
        val intentCycleCount = if (Build.VERSION.SDK_INT >= 34) {
            intent?.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1)?.takeIf { it >= 0 }
        } else null
        val cycleCount = intentCycleCount ?: kernelSnapshot.powerSupplyCycleCount

        // --- 11. Staleness detection ---
        val sig = "$percentage|$voltageMv|$temperatureC|$rawCurrentNow|$status"
        if (sig != lastSignature) {
            lastSignature = sig
            lastSignatureChangedMs = now
        }
        val isStale = (now - lastSignatureChangedMs) >= 180_000L // unchanged for >= 3 minutes
        if (isStale) {
            anomalies.add("Battery telemetry values have not changed for over 3 minutes (may be cached by firmware).")
        }

        // --- 12. Health rating & derived metrics ---
        val healthRating = DiagnosticCoreEngine.classifyBatteryHealth(
            osHealthCode = health,
            estimatedDegradationPct = healthCalc.degradationPercent,
            cycleCount = cycleCount,
            isPresent = isPresent,
        )

        val powerWatts = if (currentNowMa != null && voltageMv != null) {
            ((abs(currentNowMa) / 1000f) * (voltageMv / 1000f)).takeIf { it in 0f..250f }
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
            val fullCapMah = (measuredFccMah ?: estimatedFccMah ?: designCapacityMah)?.toFloat()
            if (fullCapMah != null && fullCapMah in 800f..15_000f) {
                if (isCharging && percentage < 100 && effectiveCurrentMa > 0) {
                    val remainingMah = fullCapMah * ((100 - percentage) / 100f)
                    ((remainingMah / absMa) * 60f).roundToInt().coerceIn(1, 960)
                } else if (!isCharging && percentage > 0) {
                    val availableMah = validChargeCounterMah?.toFloat() ?: (fullCapMah * (percentage / 100f))
                    ((availableMah / absMa) * 60f).roundToInt().coerceIn(1, 6000)
                } else null
            } else null
        } else null

        if (health != BatteryManager.BATTERY_HEALTH_GOOD && health != BatteryManager.BATTERY_HEALTH_UNKNOWN) {
            anomalies.add("Android OS reported battery health flag: $osHealthLabel.")
        }
        if (temperatureC != null && temperatureC >= 43f) {
            anomalies.add("Elevated battery temperature (${"%.1f".format(temperatureC)} °C).")
        }

        val telemetry = BatteryTelemetry(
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
            chargeCounterMah = validChargeCounterMah,
            cycleCount = cycleCount,
            estimatedDesignCapacityMah = designCapacityMah,
            estimatedCapacitySource = designSource,
            estimatedDegradationPct = healthCalc.degradationPercent,
            estimatedPowerWatts = powerWatts,
            estimatedTimeMinutes = estimatedTimeMinutes,
            isTimeToFull = isCharging,
            currentDirectionLabel = currentDirectionLabel,
            isPresent = isPresent,
            powerSaveMode = powerManager?.isPowerSaveMode ?: false,
            timestampMs = now,
        )

        val metrics = buildDetailedMetrics(
            now = now,
            telemetry = telemetry,
            pctSource = pctSource,
            pctDetail = pctDetail,
            rawVoltageIntent = rawVoltageIntent,
            kernelVoltageRaw = kernelVoltageRaw,
            voltageSource = voltageSource,
            voltageDetail = voltageDetail,
            rawTempIntent = rawTempIntent,
            kernelTempRaw = kernelTempRaw,
            tempConfidence = tempConfidence,
            rawCurrentNow = rawCurrentNowProp?.toLong() ?: kernelCurrentRaw,
            currentUnitNote = currentUnitNote,
            ccValidation = ccValidation,
            energyCounterNwh = energyCounterNwh,
            designSource = designSource,
            designConfidence = designConfidence,
            kernelDesignMah = kernelDesignMah,
            healthCalc = healthCalc,
            cycleCount = cycleCount,
            cycleSourceDetail = when {
                intentCycleCount != null -> "ACTION_BATTERY_CHANGED.EXTRA_CYCLE_COUNT (Android 14+)"
                kernelSnapshot.powerSupplyCycleCount != null -> "/sys/class/power_supply/${kernelSnapshot.powerSupplyDirName ?: "battery"}/cycle_count"
                else -> "Not exposed by Android API or readable sysfs"
            },
            isStale = isStale,
        )

        return BatteryMeasurementReport(
            telemetry = telemetry,
            metrics = metrics,
            chargeCounterValidation = ccValidation,
            healthCalculation = healthCalc,
            energyCounterNwh = energyCounterNwh,
            anomalies = anomalies,
            isStale = isStale,
            timestampMs = now,
        )
    }

    private fun buildDetailedMetrics(
        now: Long,
        telemetry: BatteryTelemetry,
        pctSource: Pair<DataSourceType, SourceConfidence>,
        pctDetail: String,
        rawVoltageIntent: Int?,
        kernelVoltageRaw: Long?,
        voltageSource: SourceConfidence,
        voltageDetail: String,
        rawTempIntent: Int,
        kernelTempRaw: Int?,
        tempConfidence: SourceConfidence,
        rawCurrentNow: Long?,
        currentUnitNote: String,
        ccValidation: com.example.domain.model.ChargeCounterValidation,
        energyCounterNwh: Long?,
        designSource: DataSourceType,
        designConfidence: SourceConfidence,
        kernelDesignMah: Int?,
        healthCalc: com.example.domain.model.BatteryHealthCalculation,
        cycleCount: Int?,
        cycleSourceDetail: String,
        isStale: Boolean,
    ): List<MeasuredValue<*>> {
        val list = mutableListOf<MeasuredValue<*>>()

        list.add(
            MeasuredValue(
                key = "battery_soc",
                label = "State of Charge (SoC)",
                value = telemetry.percentage,
                displayValue = "${telemetry.percentage}%",
                rawValue = "${telemetry.percentage} / 100",
                convertedValue = "${telemetry.percentage}%",
                source = pctSource.first,
                sourceDetail = pctDetail,
                confidence = pctSource.second,
                reliabilityNote = if (isStale) "Value unchanged for >3 min; firmware may cache updates." else "Active OS fuel-gauge reading.",
                timestampMs = now,
            ),
        )

        list.add(
            MeasuredValue(
                key = "battery_health_calc",
                label = "Computed Battery Health",
                value = healthCalc.healthPercent,
                displayValue = if (healthCalc.hasReliableHealth) healthCalc.displayStatus else "Insufficient Reliable Data",
                rawValue = "FCC=${healthCalc.measuredFullChargeMah ?: healthCalc.estimatedFullChargeMah ?: "N/A"}, Design=${healthCalc.designCapacityMah ?: "N/A"}",
                convertedValue = healthCalc.healthPercent?.let { "%.1f%% (wear %.1f%%)".format(it, healthCalc.degradationPercent ?: 0f) } ?: "N/A",
                source = healthCalc.source,
                sourceDetail = when {
                    healthCalc.isMeasuredHealth -> "charge_full ÷ charge_full_design"
                    healthCalc.hasReliableHealth -> "Historical charging-session estimate"
                    else -> "Unavailable"
                },
                confidence = healthCalc.confidence,
                reliabilityNote = healthCalc.explanation,
                unavailableReason = if (!healthCalc.hasReliableHealth) healthCalc.explanation else null,
                alternativeSuggestion = if (!healthCalc.hasReliableHealth) {
                    "Run charging sessions while monitoring with PhoneCareCheck to collect historical ΔmAh/ΔSoC observations; OS health flag (${telemetry.osHealthLabel}) remains available."
                } else null,
                timestampMs = now,
            ),
        )

        list.add(
            MeasuredValue(
                key = "battery_voltage",
                label = "Battery Voltage",
                value = telemetry.voltageMv,
                displayValue = telemetry.voltageMv?.let { "$it mV (${"%.2f".format(it / 1000f)} V)" } ?: "Unavailable",
                rawValue = kernelVoltageRaw?.toString() ?: rawVoltageIntent?.toString() ?: "None",
                convertedValue = telemetry.voltageMv?.let { "$it mV" } ?: "N/A",
                source = if (telemetry.voltageMv != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
                sourceDetail = voltageDetail,
                confidence = voltageSource,
                reliabilityNote = if (telemetry.voltageMv != null && telemetry.voltageMv > 5500) {
                    "Dual-cell series pack voltage detected (>5.5 V). Single-cell equivalent ≈ ${telemetry.voltageMv / 2} mV."
                } else "Direct fuel-gauge voltage reading.",
                unavailableReason = if (telemetry.voltageMv == null) "Neither EXTRA_VOLTAGE nor sysfs voltage_now exposed a valid millivolt reading." else null,
                alternativeSuggestion = if (telemetry.voltageMv == null) "Percentage and OS health status remain available." else null,
                timestampMs = now,
            ),
        )

        list.add(
            MeasuredValue(
                key = "battery_current",
                label = "Instantaneous Current",
                value = telemetry.currentNowMa,
                displayValue = telemetry.currentNowMa?.let { "${if (it > 0) "+" else ""}$it mA" } ?: "Unavailable",
                rawValue = rawCurrentNow?.toString() ?: "None",
                convertedValue = telemetry.currentNowMa?.let { "$it mA ($currentUnitNote)" } ?: "N/A",
                source = if (telemetry.currentNowMa != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
                sourceDetail = if (rawCurrentNow != null) "BATTERY_PROPERTY_CURRENT_NOW / power_supply" else "Not exposed",
                confidence = if (telemetry.currentNowMa != null) SourceConfidence.MEDIUM else SourceConfidence.UNAVAILABLE,
                reliabilityNote = "Normalized sign convention (+ charging, − discharging). $currentUnitNote",
                unavailableReason = if (telemetry.currentNowMa == null) "This device kernel does not expose BATTERY_PROPERTY_CURRENT_NOW to standard Android apps." else null,
                alternativeSuggestion = if (telemetry.currentNowMa == null) "Monitor voltage and percentage trends during charging instead." else null,
                timestampMs = now,
            ),
        )

        list.add(
            MeasuredValue(
                key = "battery_temp",
                label = "Battery Temperature",
                value = telemetry.temperatureC,
                displayValue = telemetry.temperatureC?.let { "%.1f °C".format(it) } ?: "Unavailable",
                rawValue = when {
                    rawTempIntent != Int.MIN_VALUE -> rawTempIntent.toString()
                    kernelTempRaw != null -> kernelTempRaw.toString()
                    else -> "None"
                },
                convertedValue = telemetry.temperatureC?.let { "%.1f °C".format(it) } ?: "N/A",
                source = if (telemetry.temperatureC != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
                sourceDetail = if (kernelTempRaw != null) "sysfs temp / EXTRA_TEMPERATURE" else "ACTION_BATTERY_CHANGED.EXTRA_TEMPERATURE",
                confidence = tempConfidence,
                reliabilityNote = "Thermistor reading from battery management IC.",
                unavailableReason = if (telemetry.temperatureC == null) "Battery thermistor did not report a valid temperature." else null,
                alternativeSuggestion = if (telemetry.temperatureC == null) "PowerManager thermal status remains available on Android 10+." else null,
                timestampMs = now,
            ),
        )

        val ccSuspicious = ccValidation.validity == ValueValidity.SUSPICIOUS_OR_UNRELIABLE
        list.add(
            MeasuredValue(
                key = "battery_charge_counter",
                label = "Charge Counter",
                value = if (ccValidation.validity == ValueValidity.VALID) ccValidation.convertedMah else null,
                displayValue = when (ccValidation.validity) {
                    ValueValidity.VALID -> "${ccValidation.convertedMah} mAh"
                    ValueValidity.SUSPICIOUS_OR_UNRELIABLE -> "Unreliable (${ccValidation.convertedMah} mAh rejected)"
                    else -> "Unavailable"
                },
                rawValue = ccValidation.rawValue?.toString() ?: "None",
                convertedValue = ccValidation.convertedMah?.let { "$it mAh (${ccValidation.unitDetected})" } ?: "N/A",
                source = when (ccValidation.validity) {
                    ValueValidity.VALID -> DataSourceType.MEASURED
                    else -> DataSourceType.UNSUPPORTED
                },
                sourceDetail = "BATTERY_PROPERTY_CHARGE_COUNTER",
                confidence = when (ccValidation.validity) {
                    ValueValidity.VALID -> SourceConfidence.MEDIUM
                    else -> SourceConfidence.UNAVAILABLE
                },
                reliabilityNote = ccValidation.explanation,
                unavailableReason = if (ccValidation.validity != ValueValidity.VALID) ccValidation.explanation else null,
                alternativeSuggestion = if (ccValidation.validity != ValueValidity.VALID) {
                    "Battery percentage and voltage monitoring remain available and are unaffected."
                } else null,
                timestampMs = now,
                isSuspicious = ccSuspicious,
            ),
        )

        list.add(
            MeasuredValue(
                key = "battery_design_cap",
                label = "Design Capacity",
                value = telemetry.estimatedDesignCapacityMah,
                displayValue = telemetry.estimatedDesignCapacityMah?.let { "$it mAh" } ?: "Unavailable",
                rawValue = telemetry.estimatedDesignCapacityMah?.let { "$it mAh" } ?: "None",
                convertedValue = telemetry.estimatedDesignCapacityMah?.let { "$it mAh" } ?: "N/A",
                source = designSource,
                sourceDetail = if (kernelDesignMah != null) "sysfs charge_full_design" else "Android internal PowerProfile",
                confidence = designConfidence,
                reliabilityNote = if (kernelDesignMah != null) {
                    "Read directly from kernel power_supply descriptor."
                } else if (telemetry.estimatedDesignCapacityMah != null) {
                    "OEM-reported value from device PowerProfile; actual factory capacity may vary slightly."
                } else "Design capacity not exposed by firmware.",
                unavailableReason = if (telemetry.estimatedDesignCapacityMah == null) "Neither kernel charge_full_design nor PowerProfile exposed a valid capacity." else null,
                timestampMs = now,
            ),
        )

        list.add(
            MeasuredValue(
                key = "battery_energy_counter",
                label = "Energy Counter",
                value = energyCounterNwh,
                displayValue = energyCounterNwh?.let { "%.2f Wh".format(it / 1_000_000_000.0) } ?: "Unavailable",
                rawValue = energyCounterNwh?.toString() ?: "None",
                convertedValue = energyCounterNwh?.let { "%.0f mWh".format(it / 1_000_000.0) } ?: "N/A",
                source = if (energyCounterNwh != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
                sourceDetail = "BATTERY_PROPERTY_ENERGY_COUNTER",
                confidence = if (energyCounterNwh != null) SourceConfidence.MEDIUM else SourceConfidence.UNAVAILABLE,
                reliabilityNote = "Optional Android fuel-gauge property reporting remaining energy in nWh.",
                unavailableReason = if (energyCounterNwh == null) "Device kernel does not report BATTERY_PROPERTY_ENERGY_COUNTER." else null,
                alternativeSuggestion = if (energyCounterNwh == null) "Instantaneous voltage × current power estimation remains available." else null,
                timestampMs = now,
            ),
        )

        list.add(
            MeasuredValue(
                key = "battery_cycle_count",
                label = "Cycle Count",
                value = cycleCount,
                displayValue = cycleCount?.toString() ?: "Unavailable",
                rawValue = cycleCount?.toString() ?: "None",
                convertedValue = cycleCount?.let { "$it cycles" } ?: "N/A",
                source = if (cycleCount != null) DataSourceType.MANUFACTURER_REPORTED else DataSourceType.UNSUPPORTED,
                sourceDetail = cycleSourceDetail,
                confidence = if (cycleCount != null) SourceConfidence.HIGH else SourceConfidence.UNAVAILABLE,
                reliabilityNote = if (cycleCount != null) "Reported by OS/OEM battery controller." else "Requires Android 14+ API support or readable OEM sysfs node.",
                unavailableReason = if (cycleCount == null) "This device/OS version does not expose hardware cycle count without root." else null,
                alternativeSuggestion = if (cycleCount == null) "Track long-term temperature and charging habits inside History." else null,
                timestampMs = now,
            ),
        )

        return list
    }

    private fun safeBatteryIntProperty(propertyId: Int): Int? {
        return try {
            val value = batteryManager?.getIntProperty(propertyId) ?: return null
            if (value == Int.MIN_VALUE || value == Int.MAX_VALUE) null else value
        } catch (_: Exception) {
            null
        }
    }

    private fun safeBatteryLongProperty(propertyId: Int): Long? {
        return try {
            val value = batteryManager?.getLongProperty(propertyId) ?: return null
            if (value == Long.MIN_VALUE || value == Long.MAX_VALUE) null else value
        } catch (_: Exception) {
            null
        }
    }

    private fun normalizeCurrentToMaWithUnit(rawValue: Long?, isCharging: Boolean): Pair<Int?, String> {
        if (rawValue == null) return null to "Unavailable"
        if (rawValue == 0L) return 0 to "0 raw"
        val absRaw = abs(rawValue)
        val (magnitudeMa, note) = if (absRaw > 15_000L) {
            (absRaw / 1000L).toInt() to "µA → mA"
        } else {
            absRaw.toInt() to "mA direct"
        }
        if (magnitudeMa > 30_000) return null to "Rejected implausible value ($rawValue)"
        val signed = if (isCharging) magnitudeMa else -magnitudeMa
        return signed to note
    }

    private fun readPowerProfileDesignCapacity(): Int? {
        return try {
            val clazz = Class.forName("com.android.internal.os.PowerProfile")
            val ctor = clazz.getConstructor(Context::class.java)
            val instance = ctor.newInstance(context)
            val method = clazz.getMethod("getBatteryCapacity")
            val capacity = (method.invoke(instance) as? Double) ?: return null
            capacity.roundToInt().takeIf { it in BatteryHealthCalculator.MIN_VALID_CAPACITY_MAH..BatteryHealthCalculator.MAX_VALID_CAPACITY_MAH }
        } catch (_: Exception) {
            null
        }
    }
}
