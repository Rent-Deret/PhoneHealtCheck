package com.example.hardware

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.domain.engine.DeviceCompatibilityLayer
import com.example.domain.model.DisplayConditionInfo
import com.example.domain.model.PermissionCapabilityItem
import com.example.domain.model.PermissionCategory

/**
 * Adaptive Read/Write Permission & Settings Manager (non-root compliant).
 * Clearly separates:
 *  A. READ ACCESS (zero dangerous permissions needed for core telemetry)
 *  B. USER-AUTHORIZED SETTINGS (explicit Settings intents / WRITE_SETTINGS checked via canWrite())
 *  C. PROTECTED SYSTEM / KERNEL ACCESS (explicitly marked impossible without root/system privileges)
 */
class PermissionManager(private val context: Context) {

    fun canWriteSystemSettings(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching { Settings.System.canWrite(context) }.getOrDefault(false)
        } else {
            true
        }
    }

    fun readDisplayConditionInfo(ambientLightLux: Float? = null): DisplayConditionInfo {
        val resolver = context.contentResolver
        val brightness = runCatching {
            Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS)
        }.getOrNull()
        val mode = runCatching {
            Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE)
        }.getOrNull()
        val timeoutMs = runCatching {
            Settings.System.getInt(resolver, Settings.System.SCREEN_OFF_TIMEOUT)
        }.getOrNull()
        return DisplayConditionInfo(
            brightnessRaw = brightness,
            brightnessModeAuto = mode?.let { it == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC },
            screenTimeoutMs = timeoutMs,
            ambientLightLux = ambientLightLux,
            canWriteSettings = canWriteSystemSettings(),
        )
    }

    fun hasRuntimePermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    fun openWriteSettingsAuthorization(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val intent = Intent(
                    Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    Uri.parse("package:${context.packageName}"),
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(intent)
                true
            } catch (_: Exception) {
                DeviceCompatibilityLayer.openSettingsSafely(context, Settings.ACTION_SETTINGS)
            }
        } else {
            DeviceCompatibilityLayer.openSettingsSafely(context, Settings.ACTION_DISPLAY_SETTINGS)
        }
    }

    fun openAppDetails(): Boolean {
        return try {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null),
            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            DeviceCompatibilityLayer.openSettingsSafely(context, Settings.ACTION_SETTINGS)
        }
    }

    fun buildCapabilityMatrix(
        kernelReadableCount: Int,
        kernelDeniedCount: Int,
    ): List<PermissionCapabilityItem> {
        val camGranted = hasRuntimePermission(Manifest.permission.CAMERA)
        val micGranted = hasRuntimePermission(Manifest.permission.RECORD_AUDIO)
        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            hasRuntimePermission(Manifest.permission.POST_NOTIFICATIONS)
        } else true
        val writeSettings = canWriteSystemSettings()

        return listOf(
            // A. READ ACCESS
            PermissionCapabilityItem(
                id = "perm_read_battery",
                title = "Battery, Thermal, CPU/RAM & Storage Telemetry",
                category = PermissionCategory.READ_ACCESS,
                isGrantedOrAvailable = true,
                statusLabel = "Active (No Permission Needed)",
                explanation = "Uses standard Android public APIs (BatteryManager, PowerManager, ActivityManager, StorageManager, SensorManager).",
            ),
            PermissionCapabilityItem(
                id = "perm_read_kernel",
                title = "Read-Only Linux Kernel Nodes",
                category = PermissionCategory.READ_ACCESS,
                isGrantedOrAvailable = kernelReadableCount > 0,
                statusLabel = "$kernelReadableCount Readable · $kernelDeniedCount Restricted",
                explanation = "Safely probes /sys/class/power_supply, /sys/class/thermal, /proc/meminfo, /proc/stat, /proc/uptime, and /sys/devices/system/cpu without root.",
                safeAlternative = "Android framework APIs automatically substitute when SELinux blocks a node.",
            ),
            PermissionCapabilityItem(
                id = "perm_read_camera",
                title = "Camera Hardware Test",
                category = PermissionCategory.READ_ACCESS,
                isGrantedOrAvailable = camGranted,
                statusLabel = if (camGranted) "Granted" else "On-Demand",
                explanation = "Requested only if you open the interactive Camera preview test.",
            ),
            PermissionCapabilityItem(
                id = "perm_read_mic",
                title = "Microphone dB Test",
                category = PermissionCategory.READ_ACCESS,
                isGrantedOrAvailable = micGranted,
                statusLabel = if (micGranted) "Granted" else "On-Demand",
                explanation = "Requested only if you run the live acoustic level test; audio is never saved.",
            ),
            // B. USER-AUTHORIZED SETTINGS
            PermissionCapabilityItem(
                id = "perm_write_settings",
                title = "Modify System Settings (WRITE_SETTINGS)",
                category = PermissionCategory.USER_AUTHORIZED_SETTINGS,
                isGrantedOrAvailable = writeSettings,
                statusLabel = if (writeSettings) "Authorized" else "Not Authorized",
                explanation = "Optional Android special permission for screen brightness/timeout shortcuts. Does NOT grant kernel, CPU, or battery-driver write access.",
                safeAlternative = "Use Android Display Settings manually without granting extra access.",
                settingsAction = Settings.ACTION_MANAGE_WRITE_SETTINGS,
                requiresWriteSettings = true,
            ),
            PermissionCapabilityItem(
                id = "perm_notifications",
                title = "Diagnostic Notifications",
                category = PermissionCategory.USER_AUTHORIZED_SETTINGS,
                isGrantedOrAvailable = notifGranted,
                statusLabel = if (notifGranted) "Allowed" else "Disabled",
                explanation = "Allows optional thermal or monitoring alerts when enabled in Settings.",
                settingsAction = Settings.ACTION_APP_NOTIFICATION_SETTINGS,
            ),
            PermissionCapabilityItem(
                id = "perm_system_shortcuts",
                title = "Battery, Display & Storage Settings Shortcuts",
                category = PermissionCategory.USER_AUTHORIZED_SETTINGS,
                isGrantedOrAvailable = true,
                statusLabel = "Supported via Intents",
                explanation = "Opens official Android Settings screens so you retain full control over changes.",
            ),
            // C. PROTECTED SYSTEM / KERNEL ACCESS
            PermissionCapabilityItem(
                id = "perm_kernel_write",
                title = "Battery Driver / Charging Current Registers",
                category = PermissionCategory.PROTECTED_SYSTEM_KERNEL,
                isGrantedOrAvailable = false,
                statusLabel = "Blocked (Root/OEM Required)",
                explanation = "Direct writes to /sys/class/power_supply/*, charge current limits, or fuel-gauge calibration files are blocked by Android SELinux and kernel protections.",
                safeAlternative = "Use OEM charging limits inside Android Battery Settings and follow safe 20–85% charging practices.",
            ),
            PermissionCapabilityItem(
                id = "perm_cpu_governor",
                title = "CPU Governor & Frequency Tuning",
                category = PermissionCategory.PROTECTED_SYSTEM_KERNEL,
                isGrantedOrAvailable = false,
                statusLabel = "Blocked (Root/Kernel Required)",
                explanation = "Changing CPU/GPU clocks, voltage tables, or thermal throttling thresholds requires privileged kernel permissions.",
                safeAlternative = "Close heavy background apps or enable Android Battery Saver.",
            ),
            PermissionCapabilityItem(
                id = "perm_nand_smart",
                title = "Raw Flash (NAND/UFS) SMART Wear Counters",
                category = PermissionCategory.PROTECTED_SYSTEM_KERNEL,
                isGrantedOrAvailable = false,
                statusLabel = "Not Exposed to User Apps",
                explanation = "Low-level UFS/eMMC TBW and bad-block tables require vendor firmware interfaces.",
                safeAlternative = "Monitor free storage space (keep ≥15–20% free) and run the local read/write speed benchmark.",
            ),
        )
    }
}
