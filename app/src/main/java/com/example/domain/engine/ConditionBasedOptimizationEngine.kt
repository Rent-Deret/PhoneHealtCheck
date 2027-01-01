package com.example.domain.engine

import android.provider.Settings
import com.example.domain.model.BatteryHealthRating
import com.example.domain.model.BatteryTelemetry
import com.example.domain.model.DeviceSpecInfo
import com.example.domain.model.DisplayConditionInfo
import com.example.domain.model.KernelSnapshot
import com.example.domain.model.OemProfile
import com.example.domain.model.OperationAccessLabel
import com.example.domain.model.OptimizationAction
import com.example.domain.model.Severity
import com.example.domain.model.StorageMetrics
import com.example.domain.model.ThermalCondition
import com.example.domain.model.ThermalTelemetry
import com.example.domain.model.VerificationStatus
import kotlin.math.roundToInt

/**
 * Dynamic Condition-Based Optimization Engine for PhoneCareCheck.
 * Every recommendation includes: detected condition, actual evidence, severity,
 * possible cause, recommended solution, required permission, automatic vs manual flag,
 * transparent operation label, and post-action verification status.
 */
object ConditionBasedOptimizationEngine {

    fun evaluate(
        device: DeviceSpecInfo,
        battery: BatteryTelemetry,
        storage: StorageMetrics,
        thermal: ThermalTelemetry,
        oemProfile: OemProfile,
        kernel: KernelSnapshot,
        displayInfo: DisplayConditionInfo,
        batteryAnomalies: List<String> = emptyList(),
    ): List<OptimizationAction> {
        val actions = mutableListOf<OptimizationAction>()

        // 1. Battery Thermal Condition
        val batteryTemp = battery.temperatureC
        if ((batteryTemp != null && batteryTemp >= 39f) || thermal.thermalCondition >= ThermalCondition.MODERATE) {
            val isHigh = (batteryTemp ?: 0f) >= 43f || thermal.thermalCondition >= ThermalCondition.SEVERE
            actions.add(
                OptimizationAction(
                    id = "opt_thermal_load",
                    title = "Reduce Active Thermal Load",
                    category = "Temperature",
                    severity = if (isHigh) Severity.SERIOUS else Severity.WARNING,
                    detectedCondition = buildString {
                        if (batteryTemp != null) append("Battery at ${"%.1f".format(batteryTemp)} °C")
                        if (thermal.thermalCondition >= ThermalCondition.MODERATE) {
                            if (isNotEmpty()) append(" · ")
                            append("Thermal state: ${thermal.thermalCondition.label}")
                        }
                    },
                    diagnosticEvidence = "Measured via ACTION_BATTERY_CHANGED / PowerManager.currentThermalStatus" +
                        (if (battery.isCharging) " while charging (${battery.plugTypeLabel})." else " while discharging."),
                    possibleCause = "Heavy CPU/GPU load, high screen brightness, warm ambient air, or fast charging inside an insulating case.",
                    recommendedSolution = "Pause heavy workloads and fast charging briefly, lower brightness, and allow passive airflow cooling.",
                    steps = listOf(
                        "Close active games, navigation, or video recording for 10–15 minutes.",
                        "Remove thick protective cases while the phone cools down.",
                        "Avoid charging under pillows, direct sunlight, or hot dashboards.",
                    ),
                    requiredPermission = "None (manual action or Display Settings shortcut)",
                    isAutomatic = false,
                    operationLabel = OperationAccessLabel.SETTINGS_ACCESS,
                    settingsAction = Settings.ACTION_DISPLAY_SETTINGS,
                    settingsLabel = "Open Display Settings",
                    verificationStatus = VerificationStatus.AWAITING_USER_ACTION,
                    verificationNote = "Re-check Temperature tab after 10 minutes to verify battery temperature drops below 38 °C.",
                ),
            )
        }

        // 2. Battery Health / Anomaly / Power Saver
        val powerSaverLabel = if (battery.powerSaveMode) "Power Saver is ON" else "Power Saver is OFF"
        val anomalyNote = batteryAnomalies.firstOrNull()
        actions.add(
            OptimizationAction(
                id = "opt_battery_usage",
                title = "Battery Usage & Charging Care (${oemProfile.displayName})",
                category = "Battery",
                severity = when {
                    battery.healthRating == BatteryHealthRating.CRITICAL -> Severity.CRITICAL
                    battery.healthRating == BatteryHealthRating.POOR -> Severity.WARNING
                    anomalyNote != null -> Severity.WARNING
                    else -> Severity.INFORMATION
                },
                detectedCondition = anomalyNote
                    ?: "Battery ${battery.percentage}% (${battery.statusLabel}), OS Health: ${battery.osHealthLabel}, $powerSaverLabel.",
                diagnosticEvidence = buildString {
                    append("SoC=${battery.percentage}%")
                    battery.voltageMv?.let { append(", V=$it mV") }
                    battery.currentNowMa?.let { append(", I=$it mA") }
                    battery.temperatureC?.let { append(", T=${"%.1f".format(it)} °C") }
                },
                possibleCause = if (anomalyNote != null) {
                    "Fuel-gauge reporting quirk, rapid load change, or firmware limitation."
                } else {
                    "Normal background app wake-locks or high-voltage heat accelerate lithium-ion wear over time."
                },
                recommendedSolution = "Inspect high-drain apps inside Android Battery Settings and enable Battery Saver when discharging quickly.",
                steps = listOf(
                    oemProfile.batteryOptimizationNote,
                    "Enable Adaptive Battery / Battery Saver during long days away from a charger.",
                    "Prefer 20–85% everyday charging and certified chargers with thermal regulation.",
                ),
                requiredPermission = "None (opens Android Battery Settings)",
                isAutomatic = false,
                operationLabel = OperationAccessLabel.SETTINGS_ACCESS,
                settingsAction = Settings.ACTION_BATTERY_SAVER_SETTINGS,
                settingsLabel = "Open Battery Saver Settings",
                verificationStatus = if (battery.powerSaveMode) VerificationStatus.VERIFIED_IMPROVED else VerificationStatus.AWAITING_USER_ACTION,
                verificationNote = if (battery.powerSaveMode) "Verified: Android Power Saver is currently enabled." else "Tap refresh after returning from Settings to verify status.",
            ),
        )

        // 3. Display Brightness / Refresh Rate / Timeout Analysis
        val brightnessPct = displayInfo.brightnessRaw?.let { ((it / 255f) * 100f).roundToInt().coerceIn(0, 100) }
        val timeoutSec = displayInfo.screenTimeoutMs?.let { it / 1000 }
        val highBrightness = brightnessPct != null && brightnessPct >= 78 && displayInfo.brightnessModeAuto != true
        val longTimeout = timeoutSec != null && timeoutSec >= 120
        val highRefresh = device.refreshRateHz >= 90f
        actions.add(
            OptimizationAction(
                id = "opt_display",
                title = "Display Brightness & Refresh Efficiency",
                category = "Display",
                severity = if (highBrightness || longTimeout) Severity.WARNING else Severity.NORMAL,
                detectedCondition = buildString {
                    append(brightnessPct?.let { "Brightness $it%" } ?: "Brightness unreadable")
                    displayInfo.brightnessModeAuto?.let { append(if (it) " (Auto)" else " (Manual)") }
                    append(" · ${device.refreshRateHz.roundToInt()} Hz")
                    timeoutSec?.let { append(" · Timeout ${it}s") }
                },
                diagnosticEvidence = "Read via DisplayManager + Settings.System (read-only). Supported modes: ${
                    device.supportedRefreshRates.joinToString("/") { "${it.roundToInt()}Hz" }
                }" + (displayInfo.ambientLightLux?.let { " · Ambient light: ${"%.0f".format(it)} lx" } ?: ""),
                possibleCause = when {
                    highBrightness -> "Manual high brightness significantly increases OLED/LCD power draw and heat."
                    longTimeout -> "Long screen-off timeout wastes battery when the phone sits idle."
                    highRefresh -> "High refresh rate improves smoothness at slightly higher GPU/display draw."
                    else -> "Display parameters look balanced."
                },
                recommendedSolution = "Tune adaptive brightness, screen timeout (30–60s), and refresh rate inside Android Display Settings.",
                steps = listOf(
                    oemProfile.displayCalibrationNote,
                    if (highBrightness) "Enable Adaptive Brightness or lower manual brightness below 60% indoors." else "Keep Adaptive Brightness enabled for balanced indoor/outdoor viewing.",
                    if (longTimeout) "Lower screen timeout from ${timeoutSec}s to 30–60s." else "Current screen timeout is conservative.",
                ),
                requiredPermission = if (displayInfo.canWriteSettings) "WRITE_SETTINGS authorized (manual settings still preferred)" else "WRITE_SETTINGS optional (or use Display Settings intent)",
                isAutomatic = false,
                operationLabel = if (displayInfo.canWriteSettings) OperationAccessLabel.USER_ACTION_REQUIRED else OperationAccessLabel.SETTINGS_ACCESS,
                settingsAction = Settings.ACTION_DISPLAY_SETTINGS,
                settingsLabel = "Open Display Settings",
                verificationStatus = if (!highBrightness && !longTimeout) VerificationStatus.VERIFIED_IMPROVED else VerificationStatus.AWAITING_USER_ACTION,
                verificationNote = "Re-verified automatically from Settings.System when returning to this screen.",
            ),
        )

        // 4. Storage Capacity & Safe Cache Guidance
        actions.add(
            OptimizationAction(
                id = "opt_storage",
                title = if (storage.usagePercentage >= 80f) "Free Up Internal Storage Safely" else "Storage Health Monitoring",
                category = "Storage",
                severity = when {
                    storage.usagePercentage >= 92f -> Severity.CRITICAL
                    storage.usagePercentage >= 80f -> Severity.WARNING
                    else -> Severity.NORMAL
                },
                detectedCondition = "${storage.usagePercentage.roundToInt()}% of internal storage used (${storage.condition.label}).",
                diagnosticEvidence = "Measured via Android StatFs on /data partition. Own app cache: ${storage.appCacheBytes / 1024L} KB.",
                possibleCause = if (storage.usagePercentage >= 80f) {
                    "Accumulated downloads, offline videos, large apps, or stale caches."
                } else {
                    "Adequate free space is available for OS updates and flash wear-leveling."
                },
                recommendedSolution = "Review large files and unused apps inside Android Storage Settings. Never delete user files automatically.",
                steps = listOf(
                    "Open Android Storage Settings to inspect oversized apps and downloads.",
                    "Clear temporary app caches manually only for apps with unusually large caches.",
                    "Maintain at least 15–20% free capacity to prevent flash slowdowns.",
                ),
                requiredPermission = "None (user confirmation before opening Storage Settings)",
                isAutomatic = false,
                operationLabel = OperationAccessLabel.USER_ACTION_REQUIRED,
                settingsAction = Settings.ACTION_INTERNAL_STORAGE_SETTINGS,
                settingsLabel = "Open Storage Settings",
                requiresUserConfirmation = true,
                verificationStatus = if (storage.usagePercentage < 80f) VerificationStatus.VERIFIED_IMPROVED else VerificationStatus.AWAITING_USER_ACTION,
                verificationNote = "Refreshes free space live via StatFs when you return.",
            ),
        )

        // 5. CPU & Memory (RAM) Analysis
        val ramUsedPct = if (device.totalRamBytes > 0L) {
            ((device.totalRamBytes - device.availableRamBytes).toFloat() / device.totalRamBytes) * 100f
        } else 0f
        val cpuBusyNote = kernel.cpuUsagePercent?.let { "CPU busy ~${"%.1f".format(it)}%" }
            ?: "CPU ticks restricted by SELinux"
        actions.add(
            OptimizationAction(
                id = "opt_cpu_ram",
                title = "Memory & Background Workload Check",
                category = "CPU / RAM",
                severity = if (device.lowMemory || ramUsedPct >= 92f || (kernel.cpuUsagePercent ?: 0f) >= 85f) Severity.WARNING else Severity.NORMAL,
                detectedCondition = "RAM ${ramUsedPct.roundToInt()}% used${if (device.lowMemory) " (Low Memory flag)" else ""} · $cpuBusyNote",
                diagnosticEvidence = "ActivityManager.MemoryInfo" +
                    (kernel.memAvailableKb?.let { " + /proc/meminfo (avail ${it / 1024L} MB)" } ?: "") +
                    (kernel.uptimeSeconds?.let { " · Uptime ${it / 3600L}h ${(it % 3600L) / 60L}m" } ?: ""),
                possibleCause = if (device.lowMemory) {
                    "Heavy foreground/background apps competing for memory allocation."
                } else {
                    "Android intentionally caches recent apps in RAM for fast switching."
                },
                recommendedSolution = if (device.lowMemory) {
                    "Close heavy background apps or perform a routine restart."
                } else {
                    "No aggressive task killing needed; Android LMK manages memory automatically."
                },
                steps = listOf(
                    "Open Manage Apps only to inspect persistently crashing or excessive background apps.",
                    "Avoid third-party 'RAM booster' killers—restarting apps consumes more battery.",
                    "Perform a weekly restart if uptime exceeds 7–14 days.",
                ),
                requiredPermission = "None (read-only metrics + optional Apps Settings)",
                isAutomatic = false,
                operationLabel = OperationAccessLabel.READ_ONLY,
                settingsAction = Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS,
                settingsLabel = "Inspect Apps",
                verificationStatus = if (!device.lowMemory) VerificationStatus.VERIFIED_IMPROVED else VerificationStatus.AWAITING_USER_ACTION,
            ),
        )

        // 6. Transparent Privileged / Root-Required Operations (NEVER fake success!)
        actions.add(
            OptimizationAction(
                id = "opt_root_battery_regs",
                title = "Battery Driver / Charging Current Register Control",
                category = "Kernel (Blocked)",
                severity = Severity.INFORMATION,
                detectedCondition = "Inaccessible on non-rooted Android devices.",
                diagnosticEvidence = "Android SELinux blocks write access to /sys/class/power_supply/* and fuel-gauge calibration registers.",
                possibleCause = "By design, Android isolates kernel power drivers from user-space apps to prevent battery fire/damage.",
                recommendedSolution = "Use manufacturer-supported charging limits in Android Battery Settings instead.",
                steps = listOf(
                    "Do NOT attempt to override charging current limits with unsafe scripts.",
                    "WRITE_SETTINGS does NOT grant kernel or driver register access.",
                    "Use certified chargers and keep battery cool during fast charging.",
                ),
                requiredPermission = "Root / OEM system signature (NOT requested by PhoneCareCheck)",
                isAutomatic = false,
                operationLabel = OperationAccessLabel.ROOT_REQUIRED,
                verificationStatus = VerificationStatus.BLOCKED_PRIVILEGE,
                verificationNote = "PhoneCareCheck operates strictly read-only on kernel interfaces for safety and Play compliance.",
            ),
        )

        actions.add(
            OptimizationAction(
                id = "opt_root_cpu_gov",
                title = "CPU Governor, Clocks & Thermal Limit Tuning",
                category = "Kernel (Blocked)",
                severity = Severity.INFORMATION,
                detectedCondition = "Kernel frequency scaling controls are read-only.",
                diagnosticEvidence = "Non-root apps cannot modify /sys/devices/system/cpu/*/cpufreq/scaling_governor or thermal trip points.",
                possibleCause = "Kernel power/thermal policies are protected to preserve hardware reliability and stability.",
                recommendedSolution = "Use Android's official Battery Saver mode or lower screen refresh rate to safely reduce heat.",
                steps = listOf(
                    "Enable Battery Saver when you want conservative CPU scheduling.",
                    "Pause high-load apps during charging or warm weather.",
                ),
                requiredPermission = "Root / custom kernel (NOT supported here)",
                isAutomatic = false,
                operationLabel = OperationAccessLabel.NOT_SUPPORTED,
                verificationStatus = VerificationStatus.BLOCKED_PRIVILEGE,
                verificationNote = "Unsafe kernel modifications are intentionally excluded.",
            ),
        )

        return actions
    }
}
