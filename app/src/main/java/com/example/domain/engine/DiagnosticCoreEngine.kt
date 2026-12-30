package com.example.domain.engine

import android.os.BatteryManager
import android.provider.Settings
import com.example.domain.model.BatteryCalibrationAnalysis
import com.example.domain.model.BatteryHealthRating
import com.example.domain.model.BatterySamplePoint
import com.example.domain.model.BatteryTelemetry
import com.example.domain.model.DataSourceType
import com.example.domain.model.DeviceSpecInfo
import com.example.domain.model.DiagnosticFinding
import com.example.domain.model.FullDiagnosticReport
import com.example.domain.model.OemProfile
import com.example.domain.model.RepairRecommendation
import com.example.domain.model.Severity
import com.example.domain.model.StorageCondition
import com.example.domain.model.StorageMetrics
import com.example.domain.model.SystemCheckItem
import com.example.domain.model.ThermalCondition
import com.example.domain.model.ThermalTelemetry
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * PhoneCareCheck Diagnostic Core.
 * Evaluates real Android hardware readings transparently without inventing unsupported values
 * or producing false-positive failure reports.
 */
object DiagnosticCoreEngine {

    fun classifyBatteryHealth(
        osHealthCode: Int,
        estimatedDegradationPct: Float?,
        cycleCount: Int?,
        isPresent: Boolean,
    ): BatteryHealthRating {
        if (!isPresent) return BatteryHealthRating.UNKNOWN
        return when (osHealthCode) {
            BatteryManager.BATTERY_HEALTH_OVERHEAT,
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE,
            BatteryManager.BATTERY_HEALTH_DEAD,
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE,
            -> BatteryHealthRating.CRITICAL
            BatteryManager.BATTERY_HEALTH_COLD -> BatteryHealthRating.FAIR
            BatteryManager.BATTERY_HEALTH_GOOD -> {
                when {
                    estimatedDegradationPct != null -> when {
                        estimatedDegradationPct <= 8f -> BatteryHealthRating.EXCELLENT
                        estimatedDegradationPct <= 18f -> BatteryHealthRating.GOOD
                        estimatedDegradationPct <= 30f -> BatteryHealthRating.FAIR
                        estimatedDegradationPct <= 45f -> BatteryHealthRating.POOR
                        else -> BatteryHealthRating.CRITICAL
                    }
                    cycleCount != null -> when {
                        cycleCount < 250 -> BatteryHealthRating.EXCELLENT
                        cycleCount < 550 -> BatteryHealthRating.GOOD
                        cycleCount < 850 -> BatteryHealthRating.FAIR
                        cycleCount < 1100 -> BatteryHealthRating.POOR
                        else -> BatteryHealthRating.CRITICAL
                    }
                    else -> BatteryHealthRating.GOOD
                }
            }
            else -> BatteryHealthRating.UNKNOWN
        }
    }

    fun classifyStorageCondition(usagePercent: Float): StorageCondition = when {
        usagePercent >= 93f -> StorageCondition.CRITICAL
        usagePercent >= 82f -> StorageCondition.WARNING
        usagePercent >= 60f -> StorageCondition.NORMAL
        else -> StorageCondition.HEALTHY
    }

    fun expectedLiIonVoltageRangeMv(percentage: Int, isCharging: Boolean): IntRange {
        val baseLow = when {
            percentage <= 5 -> 3350
            percentage <= 15 -> 3550
            percentage <= 30 -> 3680
            percentage <= 50 -> 3760
            percentage <= 70 -> 3860
            percentage <= 85 -> 3980
            percentage <= 95 -> 4080
            else -> 4180
        }
        val baseHigh = when {
            percentage <= 5 -> 3780
            percentage <= 15 -> 3880
            percentage <= 30 -> 3960
            percentage <= 50 -> 4060
            percentage <= 70 -> 4180
            percentage <= 85 -> 4320
            percentage <= 95 -> 4450
            else -> 4550
        }
        return if (isCharging) (baseLow + 50)..(baseHigh + 150) else baseLow..baseHigh
    }

    fun analyzeBatteryCalibration(
        battery: BatteryTelemetry,
        history: List<BatterySamplePoint>,
    ): BatteryCalibrationAnalysis {
        var score = 100
        val voltageMv = battery.voltageMv
        // Handle dual-cell series voltage reported by some fast-charge OEMs (> 5500 mV)
        val normalizedVoltage = if (voltageMv != null && voltageMv > 5500) voltageMv / 2 else voltageMv
        val expectedRange = expectedLiIonVoltageRangeMv(battery.percentage, battery.isCharging)

        val voltageStatus = when {
            normalizedVoltage == null -> {
                "Voltage sensor data is not exposed by this device kernel."
            }
            normalizedVoltage in expectedRange -> {
                "Measured cell voltage (${normalizedVoltage} mV${if (voltageMv != normalizedVoltage) " per cell est." else ""}) aligns with ${battery.percentage}% Li-ion curve (${expectedRange.first}–${expectedRange.last} mV)."
            }
            normalizedVoltage < expectedRange.first - 120 -> {
                score -= 22
                "Measured voltage (${normalizedVoltage} mV) is noticeably below the expected range (${expectedRange.first}–${expectedRange.last} mV) for ${battery.percentage}%. Under heavy load voltage sag occurs naturally, or the fuel gauge may be slightly optimistic."
            }
            normalizedVoltage > expectedRange.last + 120 -> {
                score -= 12
                "Measured voltage (${normalizedVoltage} mV) sits above the typical range (${expectedRange.first}–${expectedRange.last} mV). This is common during fast charging or immediately after unplugging."
            }
            else -> {
                score -= 6
                "Measured voltage (${normalizedVoltage} mV) is near the boundary of the typical curve (${expectedRange.first}–${expectedRange.last} mV)."
            }
        }

        // Check for sudden jumps in percentage inside recent session history
        var jumpDetected = false
        val sortedHistory = history.sortedBy { it.timestampMs }
        for (i in 1 until sortedHistory.size) {
            val prev = sortedHistory[i - 1]
            val curr = sortedHistory[i]
            val deltaTimeSec = (curr.timestampMs - prev.timestampMs) / 1000.0
            val deltaPct = abs(curr.percentage - prev.percentage)
            if (deltaTimeSec in 0.5..90.0 && deltaPct >= 5) {
                jumpDetected = true
                break
            }
        }
        if (jumpDetected) score -= 20

        val tempNote = when {
            battery.temperatureC == null -> "Temperature readout unavailable."
            battery.temperatureC >= 43f -> {
                score -= 12
                "Elevated temperature (${"%.1f".format(battery.temperatureC)} °C) can temporarily shift chemical voltage readings."
            }
            battery.temperatureC <= 10f -> {
                score -= 10
                "Cold temperature (${"%.1f".format(battery.temperatureC)} °C) increases internal resistance and lowers voltage under load."
            }
            else -> "Battery temperature (${"%.1f".format(battery.temperatureC)} °C) is ideal for accurate fuel-gauge estimation."
        }

        val currentValues = sortedHistory.mapNotNull { it.currentMa }.map { abs(it) }
        val chargingNote = when {
            currentValues.size < 4 -> "Keep monitoring for at least 30 seconds to build a stable current profile."
            battery.isCharging -> {
                val avg = currentValues.average()
                val maxDelta = (currentValues.maxOrNull() ?: 0f) - (currentValues.minOrNull() ?: 0f)
                if (maxDelta > avg * 0.8 && avg > 150) {
                    score -= 8
                    "Charging current fluctuated significantly (swing ~${maxDelta.roundToInt()} mA), which may indicate active screen load, cable resistance, or thermal throttling."
                } else {
                    "Charging flow is reasonably steady (average ~${avg.roundToInt()} mA)."
                }
            }
            else -> {
                val avg = currentValues.average()
                if (avg > 900) {
                    score -= 6
                    "Discharge current is elevated (~${avg.roundToInt()} mA). Close heavy background apps before evaluating battery accuracy."
                } else {
                    "Idle/light discharge current looks normal (~${avg.roundToInt()} mA)."
                }
            }
        }

        score = score.coerceIn(25, 100)
        val consistencyLabel = when {
            normalizedVoltage == null && sortedHistory.size < 4 -> "Limited Telemetry"
            score >= 85 -> "Consistent"
            score >= 65 -> "Minor Drift Possible"
            else -> "Review Recommended"
        }

        return BatteryCalibrationAnalysis(
            accuracyScore = score,
            consistencyLabel = consistencyLabel,
            voltageExpectedRangeMv = "${expectedRange.first}–${expectedRange.last} mV",
            voltageStatus = voltageStatus,
            percentageJumpDetected = jumpDetected,
            sensorConsistencyNote = tempNote,
            chargingBehaviorNote = chargingNote,
            safeResetSteps = listOf(
                "Charge normally to 100% using your certified manufacturer charger at room temperature (20–30 °C).",
                "Leave connected briefly (15–20 minutes) so the charge controller naturally finishes constant-voltage tapering.",
                "Restart the device once to refresh Android's foreground power-profile cache.",
                "Use the phone normally down to around 15–20% (never force deep 0% discharge), then charge uninterrupted back to 80–100%.",
            ),
            recommendations = listOf(
                "Avoid frequent deep discharges to 0% or leaving the device hot at 100% for extended periods.",
                "For daily longevity, charging between 20% and 80–85% reduces lithium-ion electrode stress.",
                "If percentage suddenly drops by more than 10% under moderate load, it usually indicates physical cell aging rather than software drift.",
            ),
        )
    }

    fun buildSystemChecks(
        device: DeviceSpecInfo,
        battery: BatteryTelemetry,
        storage: StorageMetrics,
        thermal: ThermalTelemetry,
        oemProfile: OemProfile,
    ): List<SystemCheckItem> {
        val ramUsedPct = if (device.totalRamBytes > 0L) {
            ((device.totalRamBytes - device.availableRamBytes).toFloat() / device.totalRamBytes) * 100f
        } else 0f

        val ramSeverity = when {
            device.lowMemory || ramUsedPct >= 92f -> Severity.WARNING
            ramUsedPct >= 82f -> Severity.INFORMATION
            else -> Severity.NORMAL
        }

        val storageSeverity = when (storage.condition) {
            StorageCondition.CRITICAL -> Severity.CRITICAL
            StorageCondition.WARNING -> Severity.WARNING
            StorageCondition.NORMAL -> Severity.INFORMATION
            StorageCondition.HEALTHY -> Severity.NORMAL
        }

        val thermalSeverity = when (thermal.thermalCondition) {
            ThermalCondition.SHUTDOWN, ThermalCondition.EMERGENCY, ThermalCondition.CRITICAL -> Severity.CRITICAL
            ThermalCondition.SEVERE -> Severity.SERIOUS
            ThermalCondition.MODERATE -> Severity.WARNING
            ThermalCondition.LIGHT -> Severity.INFORMATION
            ThermalCondition.NORMAL -> Severity.NORMAL
            ThermalCondition.UNKNOWN -> Severity.INFORMATION
        }

        val batterySeverity = when (battery.healthRating) {
            BatteryHealthRating.CRITICAL -> Severity.CRITICAL
            BatteryHealthRating.POOR -> Severity.SERIOUS
            BatteryHealthRating.FAIR -> Severity.WARNING
            BatteryHealthRating.UNKNOWN -> Severity.INFORMATION
            BatteryHealthRating.GOOD, BatteryHealthRating.EXCELLENT -> Severity.NORMAL
        }

        return listOf(
            SystemCheckItem(
                id = "sys_os",
                title = "Android OS & Security Patch",
                category = "Platform",
                status = if (device.sdkVersion < 29) Severity.INFORMATION else Severity.NORMAL,
                valueText = "Android ${device.androidVersion} (API ${device.sdkVersion})",
                explanation = "Security patch level: ${device.securityPatch.ifBlank { "Unavailable" }}. Keeping Android updated improves battery scheduling, thermal limits, and security.",
                recommendation = "Check Settings > System > Software update for the latest manufacturer release.",
                sourceType = DataSourceType.MANUFACTURER_REPORTED,
                settingsAction = Settings.ACTION_DEVICE_INFO_SETTINGS,
            ),
            SystemCheckItem(
                id = "sys_kernel",
                title = "Kernel & Firmware Readout",
                category = "Platform",
                status = Severity.NORMAL,
                valueText = device.kernelVersion.ifBlank { "Unavailable" },
                explanation = "Kernel drivers are read-only for standard apps. PhoneCareCheck never modifies kernel files, firmware, or bootloader.",
                recommendation = "If experiencing driver bugs (Wi-Fi, Bluetooth, camera), restart the phone or apply official OEM updates.",
                sourceType = DataSourceType.MEASURED,
                settingsAction = Settings.ACTION_DEVICE_INFO_SETTINGS,
            ),
            SystemCheckItem(
                id = "sys_thermal",
                title = "Thermal Management Status",
                category = "Thermals",
                status = thermalSeverity,
                valueText = thermal.thermalCondition.label,
                explanation = when {
                    thermal.thermalCondition == ThermalCondition.UNKNOWN -> "Android thermal status API requires Android 10 (API 29) or manufacturer exposure."
                    thermal.thermalCondition == ThermalCondition.NORMAL -> "Thermal framework reports normal operating headroom with no active throttling."
                    else -> "Android reports elevated thermal state (${thermal.thermalCondition.label}), which may reduce CPU/GPU clocks and charging speed."
                },
                recommendation = "Remove thick cases during heavy gaming or fast charging and keep the phone out of direct sunlight.",
                sourceType = if (thermal.thermalCondition == ThermalCondition.UNKNOWN) DataSourceType.UNSUPPORTED else DataSourceType.MEASURED,
                settingsAction = Settings.ACTION_BATTERY_SAVER_SETTINGS,
            ),
            SystemCheckItem(
                id = "sys_battery",
                title = "Battery Management Status",
                category = "Power",
                status = batterySeverity,
                valueText = "${battery.osHealthLabel} · ${if (battery.powerSaveMode) "Power Saver ON" else "Balanced"}",
                explanation = oemProfile.batteryOptimizationNote,
                recommendation = "Review high-drain background apps in Battery settings and keep charging temperatures moderate.",
                sourceType = DataSourceType.MANUFACTURER_REPORTED,
                settingsAction = Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS,
            ),
            SystemCheckItem(
                id = "sys_ram",
                title = "Memory Pressure",
                category = "Memory",
                status = ramSeverity,
                valueText = "${ramUsedPct.roundToInt()}% used${if (device.lowMemory) " (Low Memory)" else ""}",
                explanation = "Android intentionally caches apps in RAM for faster switching. High RAM occupancy is only concerning when the OS flags low-memory pressure or frequent reloads.",
                recommendation = if (device.lowMemory) "Restart the phone or close heavy games/media apps." else "No action needed; Android memory management is operating normally.",
                sourceType = DataSourceType.MEASURED,
                settingsAction = Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS,
            ),
            SystemCheckItem(
                id = "sys_storage",
                title = "Storage Availability",
                category = "Storage",
                status = storageSeverity,
                valueText = "${storage.usagePercentage.roundToInt()}% used (${storage.condition.label})",
                explanation = "Keeping at least 15–20% internal storage free helps Android avoid slowdowns, failed app updates, and flash write amplification.",
                recommendation = if (storage.usagePercentage >= 82f) "Review large files and unused apps to reclaim space safely." else "Healthy free space available for smooth OS updates and caching.",
                sourceType = DataSourceType.MEASURED,
                settingsAction = Settings.ACTION_INTERNAL_STORAGE_SETTINGS,
            ),
            SystemCheckItem(
                id = "sys_sensors",
                title = "Sensor Framework",
                category = "Hardware",
                status = if (device.sensorCount > 0) Severity.NORMAL else Severity.WARNING,
                valueText = "${device.sensorCount} sensors detected",
                explanation = "Detected standard and OEM-specific sensors exposed via SensorManager.",
                recommendation = "Run interactive tests in Sensor Test if auto-rotate, auto-brightness, or proximity feel unresponsive.",
                sourceType = DataSourceType.MEASURED,
            ),
            SystemCheckItem(
                id = "sys_network",
                title = "Network Connectivity",
                category = "Connectivity",
                status = if (device.networkStatus.contains("Offline", true)) Severity.INFORMATION else Severity.NORMAL,
                valueText = device.networkStatus,
                explanation = "Active transport reported by Android ConnectivityManager without accessing private traffic.",
                recommendation = "If connectivity drops repeatedly, toggle Airplane mode for 10 seconds or inspect Network settings.",
                sourceType = DataSourceType.MEASURED,
                settingsAction = Settings.ACTION_WIRELESS_SETTINGS,
            ),
            SystemCheckItem(
                id = "sys_display",
                title = "Display Refresh & Density",
                category = "Display",
                status = Severity.NORMAL,
                valueText = "${device.displayResolution} @ ${device.refreshRateHz.roundToInt()} Hz",
                explanation = "Current mode reported by WindowManager/Display API (${device.screenDensityDpi} dpi).",
                recommendation = oemProfile.displayCalibrationNote,
                sourceType = DataSourceType.MEASURED,
                settingsAction = Settings.ACTION_DISPLAY_SETTINGS,
            ),
        )
    }

    fun generateRepairRecommendations(
        device: DeviceSpecInfo,
        battery: BatteryTelemetry,
        storage: StorageMetrics,
        thermal: ThermalTelemetry,
        oemProfile: OemProfile,
    ): List<RepairRecommendation> {
        val list = mutableListOf<RepairRecommendation>()

        if (battery.temperatureC != null && battery.temperatureC >= 39f ||
            thermal.thermalCondition >= ThermalCondition.MODERATE
        ) {
            list.add(
                RepairRecommendation(
                    id = "rep_cooling",
                    title = "Reduce Thermal Load",
                    category = "Temperature",
                    severity = if ((battery.temperatureC ?: 0f) >= 43f) Severity.SERIOUS else Severity.WARNING,
                    summary = "Battery/device temperature is elevated. Sustained heat accelerates battery degradation and triggers performance throttling.",
                    steps = listOf(
                        "Pause heavy gaming, video recording, or fast charging for 10–15 minutes.",
                        "Remove insulating cases temporarily while cooling down.",
                        "Lower screen brightness and move the device away from direct sunlight or car dashboards.",
                    ),
                    settingsAction = Settings.ACTION_DISPLAY_SETTINGS,
                    settingsLabel = "Open Display Settings",
                ),
            )
        }

        if (storage.usagePercentage >= 80f) {
            list.add(
                RepairRecommendation(
                    id = "rep_storage",
                    title = "Safe Storage Cleanup Guidance",
                    category = "Storage",
                    severity = if (storage.usagePercentage >= 92f) Severity.CRITICAL else Severity.WARNING,
                    summary = "Internal storage is ${storage.usagePercentage.roundToInt()}% full. Low free space slows updates and app caching.",
                    steps = listOf(
                        "Open Android Storage settings to review unused apps, downloads, and offline media.",
                        "Clear temporary cache only inside apps with oversized caches—avoid deleting user documents blindly.",
                        "Aim to keep at least 15–20% of total capacity free.",
                    ),
                    settingsAction = Settings.ACTION_INTERNAL_STORAGE_SETTINGS,
                    settingsLabel = "Open Storage Settings",
                    requiresUserConfirmation = true,
                ),
            )
        }

        list.add(
            RepairRecommendation(
                id = "rep_battery",
                title = "Battery Usage Optimization (${oemProfile.displayName})",
                category = "Battery",
                severity = if (battery.healthRating == BatteryHealthRating.POOR || battery.healthRating == BatteryHealthRating.CRITICAL) Severity.WARNING else Severity.INFORMATION,
                summary = oemProfile.batteryOptimizationNote,
                steps = listOf(
                    "Inspect apps with excessive background usage in Android Battery Settings.",
                    "Enable Adaptive Battery / Battery Saver when traveling or discharging quickly.",
                    "Prefer 20–85% everyday charging and certified chargers with proper thermal protection.",
                ),
                settingsAction = Settings.ACTION_BATTERY_SAVER_SETTINGS,
                settingsLabel = "Open Battery Settings",
            ),
        )

        list.add(
            RepairRecommendation(
                id = "rep_display",
                title = "Display Color & Brightness Guidance",
                category = "Display",
                severity = Severity.INFORMATION,
                summary = oemProfile.displayCalibrationNote,
                steps = listOf(
                    "Run RGB, grayscale, and dead-pixel checks inside Display Diagnostics.",
                    "Adjust screen color mode (Natural/Vivid) and Night Light directly inside Android Display Settings.",
                    "If adaptive brightness behaves erratically, test the Ambient Light sensor in Sensor Test first.",
                ),
                settingsAction = Settings.ACTION_DISPLAY_SETTINGS,
                settingsLabel = "Open Display Settings",
            ),
        )

        list.add(
            RepairRecommendation(
                id = "rep_network",
                title = "Network & Radio Troubleshooting",
                category = "Connectivity",
                severity = Severity.INFORMATION,
                summary = "Resolve unstable Wi-Fi, Bluetooth, or mobile handoffs safely without erasing personal data.",
                steps = listOf(
                    "Toggle Airplane mode on for 10 seconds, then turn it off to reset cellular/Wi-Fi radios.",
                    "Forget and re-join unstable Wi-Fi networks.",
                    "If driver glitches persist after an OS update, check for manufacturer patches before considering network reset.",
                ),
                settingsAction = Settings.ACTION_WIRELESS_SETTINGS,
                settingsLabel = "Open Network Settings",
            ),
        )

        list.add(
            RepairRecommendation(
                id = "rep_restart",
                title = "Scheduled Restart & System Update Check",
                category = "System",
                severity = if (device.lowMemory) Severity.WARNING else Severity.NORMAL,
                summary = "A weekly restart clears stale foreground services, temporary kernel buffers, and memory fragmentation.",
                steps = listOf(
                    "Save any open work before restarting your phone.",
                    "Check System Updates for manufacturer kernel, modem, and camera stability fixes.",
                    "Note: Actual firmware/driver replacement requires manufacturer-authorized privileges—never flash untrusted files.",
                ),
                settingsAction = Settings.ACTION_DEVICE_INFO_SETTINGS,
                settingsLabel = "Open About Phone",
            ),
        )

        return list
    }

    fun runFullDiagnostic(
        device: DeviceSpecInfo,
        battery: BatteryTelemetry,
        storage: StorageMetrics,
        thermal: ThermalTelemetry,
        oemProfile: OemProfile,
    ): FullDiagnosticReport {
        val findings = mutableListOf<DiagnosticFinding>()

        // 1. Battery Health Finding
        val batteryScore = when (battery.healthRating) {
            BatteryHealthRating.EXCELLENT -> 98
            BatteryHealthRating.GOOD -> 88
            BatteryHealthRating.FAIR -> 70
            BatteryHealthRating.POOR -> 48
            BatteryHealthRating.CRITICAL -> 25
            BatteryHealthRating.UNKNOWN -> 78
        }
        findings.add(
            DiagnosticFinding(
                id = "f_battery_health",
                component = "Battery Health",
                currentReading = "${battery.healthRating.label} (${battery.percentage}%)",
                expectedCondition = "Good / Excellent OS-reported status",
                detectedIssue = when (battery.healthRating) {
                    BatteryHealthRating.EXCELLENT, BatteryHealthRating.GOOD -> "No abnormal hardware condition reported"
                    BatteryHealthRating.FAIR -> "Moderate wear or cold operating state"
                    BatteryHealthRating.POOR -> "Significant degradation indicators"
                    BatteryHealthRating.CRITICAL -> "Abnormal battery hardware flag (${battery.osHealthLabel})"
                    BatteryHealthRating.UNKNOWN -> "Detailed battery health metric not exposed by OEM"
                },
                severity = when (battery.healthRating) {
                    BatteryHealthRating.EXCELLENT, BatteryHealthRating.GOOD -> Severity.NORMAL
                    BatteryHealthRating.FAIR -> Severity.WARNING
                    BatteryHealthRating.POOR -> Severity.SERIOUS
                    BatteryHealthRating.CRITICAL -> Severity.CRITICAL
                    BatteryHealthRating.UNKNOWN -> Severity.INFORMATION
                },
                explanation = "Android BatteryManager reports '${battery.osHealthLabel}'. " +
                    (if (battery.cycleCount != null) "Cycle count: ${battery.cycleCount}. " else "Cycle count is not exposed by this firmware. ") +
                    oemProfile.currentReportingNote,
                recommendedAction = if (battery.healthRating == BatteryHealthRating.CRITICAL || battery.healthRating == BatteryHealthRating.POOR) {
                    "Back up important data and have an authorized service center inspect the battery cell."
                } else {
                    "Continue monitoring charging temperature and avoid prolonged high-voltage heat."
                },
                sourceType = if (battery.healthRating == BatteryHealthRating.UNKNOWN) DataSourceType.UNSUPPORTED else DataSourceType.MANUFACTURER_REPORTED,
            ),
        )

        // 2. Battery Current Property Transparency
        findings.add(
            DiagnosticFinding(
                id = "f_battery_current",
                component = "Battery Current Telemetry",
                currentReading = battery.currentNowMa?.let { "$it mA" } ?: "Unavailable",
                expectedCondition = "Exposed by device fuel-gauge IC",
                detectedIssue = if (battery.currentNowMa != null) "Real-time current sensor active" else "Current sensor property not exposed",
                severity = if (battery.currentNowMa != null) Severity.NORMAL else Severity.INFORMATION,
                explanation = if (battery.currentNowMa != null) {
                    "BATTERY_PROPERTY_CURRENT_NOW is responding (${battery.currentDirectionLabel})."
                } else {
                    "This device firmware does not expose live current readings to standard Android apps. This is a software/OEM limitation, not a hardware fault."
                },
                recommendedAction = if (battery.currentNowMa != null) {
                    "Compare current readings both while charging and on battery power."
                } else {
                    "Use voltage and percentage trends instead to evaluate charging behavior."
                },
                sourceType = if (battery.currentNowMa != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
            ),
        )

        // 3. Battery & Device Thermal Finding
        val thermalTemp = thermal.batteryTempC
        val thermalScore = when {
            thermal.thermalCondition >= ThermalCondition.CRITICAL -> 25
            thermal.thermalCondition == ThermalCondition.SEVERE -> 48
            thermal.thermalCondition == ThermalCondition.MODERATE -> 68
            thermalTemp != null && thermalTemp >= 43f -> 52
            thermalTemp != null && thermalTemp >= 39f -> 74
            thermalTemp != null && thermalTemp <= 5f -> 72
            else -> 95
        }
        findings.add(
            DiagnosticFinding(
                id = "f_thermal",
                component = "Thermal & Temperature",
                currentReading = buildString {
                    append(thermalTemp?.let { "${"%.1f".format(it)} °C battery" } ?: "Battery temp unavailable")
                    append(" · ${thermal.thermalCondition.label}")
                },
                expectedCondition = "20–38 °C battery, Normal thermal state",
                detectedIssue = when {
                    thermalScore >= 85 -> "Temperatures within safe operating envelope"
                    thermalScore >= 65 -> "Mildly elevated temperature detected"
                    else -> "High temperature or active thermal throttling"
                },
                severity = when {
                    thermalScore >= 85 -> Severity.NORMAL
                    thermalScore >= 65 -> Severity.WARNING
                    thermalScore >= 45 -> Severity.SERIOUS
                    else -> Severity.CRITICAL
                },
                explanation = "CPU/GPU die temperatures are often restricted by Android SELinux policies. Battery temperature and OS thermal status remain reliable real indicators.",
                recommendedAction = if (thermalScore < 80) "Allow the phone to cool down and pause fast charging or heavy gaming." else "No cooling action required.",
                sourceType = if (thermalTemp != null) DataSourceType.MEASURED else DataSourceType.UNSUPPORTED,
            ),
        )

        // 4. Storage Health Finding
        val storageScore = when (storage.condition) {
            StorageCondition.HEALTHY -> 96
            StorageCondition.NORMAL -> 86
            StorageCondition.WARNING -> 62
            StorageCondition.CRITICAL -> 32
        }
        findings.add(
            DiagnosticFinding(
                id = "f_storage",
                component = "Internal Storage Capacity",
                currentReading = "${storage.usagePercentage.roundToInt()}% used",
                expectedCondition = "Below 80% used for smooth updates",
                detectedIssue = when (storage.condition) {
                    StorageCondition.HEALTHY, StorageCondition.NORMAL -> "Adequate free storage available"
                    StorageCondition.WARNING -> "Storage approaching high occupancy"
                    StorageCondition.CRITICAL -> "Critically low free storage"
                },
                severity = when (storage.condition) {
                    StorageCondition.HEALTHY, StorageCondition.NORMAL -> Severity.NORMAL
                    StorageCondition.WARNING -> Severity.WARNING
                    StorageCondition.CRITICAL -> Severity.CRITICAL
                },
                explanation = "Based on StatFs internal storage stats. Physical NAND flash wear levels cannot be read by non-privileged Android apps.",
                recommendedAction = if (storage.usagePercentage >= 82f) "Open Storage Health or Android Settings to safely review large files and caches." else "Run an optional read/write speed benchmark in Storage Health.",
                sourceType = DataSourceType.MEASURED,
            ),
        )

        // 5. Memory Finding
        val ramUsedPct = if (device.totalRamBytes > 0L) {
            ((device.totalRamBytes - device.availableRamBytes).toFloat() / device.totalRamBytes) * 100f
        } else 0f
        val memoryScore = when {
            device.lowMemory -> 55
            ramUsedPct >= 90f -> 72
            ramUsedPct >= 80f -> 85
            else -> 95
        }
        findings.add(
            DiagnosticFinding(
                id = "f_memory",
                component = "System Memory (RAM)",
                currentReading = "${ramUsedPct.roundToInt()}% occupied",
                expectedCondition = "No active low-memory flag",
                detectedIssue = if (device.lowMemory) "System reports low memory pressure" else "Memory management healthy",
                severity = if (device.lowMemory) Severity.WARNING else Severity.NORMAL,
                explanation = "Modern Android utilizes free RAM as an app cache. Active lowMemory pressure only occurs when foreground apps compete for allocation.",
                recommendedAction = if (device.lowMemory) "Close intensive background apps or perform a routine device restart." else "No cleanup required.",
                sourceType = DataSourceType.MEASURED,
            ),
        )

        // 6. Sensor Availability Finding
        val sensorScore = when {
            device.sensorCount >= 10 -> 96
            device.sensorCount >= 4 -> 84
            device.sensorCount >= 1 -> 68
            else -> 40
        }
        findings.add(
            DiagnosticFinding(
                id = "f_sensors",
                component = "Hardware Sensors",
                currentReading = "${device.sensorCount} detected",
                expectedCondition = "Core motion & environment sensors present",
                detectedIssue = if (device.sensorCount >= 4) "Sensor suite available for testing" else "Limited sensor array exposed",
                severity = if (device.sensorCount >= 1) Severity.NORMAL else Severity.WARNING,
                explanation = "Sensor presence verified via Android SensorManager. Individual sensor calibration can be checked live in Sensor Test.",
                recommendedAction = "Use Sensor Test to verify accelerometer, gyroscope, proximity, and ambient light responsiveness.",
                sourceType = DataSourceType.MEASURED,
            ),
        )

        // Weighted overall score
        val overallScore = (
            batteryScore * 0.30f +
                storageScore * 0.22f +
                thermalScore * 0.22f +
                memoryScore * 0.13f +
                sensorScore * 0.13f
            ).roundToInt().coerceIn(0, 100)

        val normalCount = findings.count { it.severity == Severity.NORMAL }
        val warningCount = findings.count { it.severity == Severity.WARNING || it.severity == Severity.SERIOUS }
        val criticalCount = findings.count { it.severity == Severity.CRITICAL }
        val unavailableCount = findings.count { it.sourceType == DataSourceType.UNSUPPORTED }

        val summary = when {
            criticalCount > 0 -> "$criticalCount critical item(s) need attention. Review findings below."
            warningCount > 0 -> "$warningCount item(s) warrant review; core hardware appears operational."
            else -> "All monitored hardware checks look healthy with no anomalies detected."
        }

        return FullDiagnosticReport(
            timestampMs = System.currentTimeMillis(),
            overallScore = overallScore,
            deviceLabel = "${device.manufacturer} ${device.model}".trim(),
            summary = summary,
            batteryScore = batteryScore,
            storageScore = storageScore,
            thermalScore = thermalScore,
            memoryScore = memoryScore,
            sensorScore = sensorScore,
            findings = findings,
            normalCount = normalCount,
            warningCount = warningCount,
            criticalCount = criticalCount,
            unavailableCount = unavailableCount,
        )
    }
}
