package com.example.domain.engine

import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.example.domain.model.OemProfile

object DeviceCompatibilityLayer {

    fun resolveProfile(manufacturerRaw: String, brandRaw: String): OemProfile {
        val m = "$manufacturerRaw $brandRaw".lowercase()
        return when {
            m.contains("samsung") -> OemProfile(
                key = "samsung",
                displayName = "Samsung (One UI)",
                batteryOptimizationNote = "Check Device care > Battery > Background usage limits. Samsung devices may expose richer battery diagnostics via Samsung Members.",
                displayCalibrationNote = "Adjust Vivid/Natural screen mode and RGB white balance in Settings > Display > Screen mode.",
                currentReportingNote = "Most Galaxy devices report current in mA (negative while discharging, positive while charging).",
            )
            m.contains("poco") -> OemProfile(
                key = "poco",
                displayName = "POCO (HyperOS / MIUI)",
                batteryOptimizationNote = "Review Battery > App battery saver and disable autostart for rarely used apps.",
                displayCalibrationNote = "Adjust Color scheme (Vivid, Saturated, Standard) under Settings > Display > Color scheme.",
                currentReportingNote = "Some POCO kernels invert sign polarity or update current_now less frequently during screen-off.",
            )
            m.contains("redmi") -> OemProfile(
                key = "redmi",
                displayName = "Redmi (HyperOS / MIUI)",
                batteryOptimizationNote = "Check Battery > Check-up and restrict heavy background apps in App battery saver.",
                displayCalibrationNote = "Configure Color scheme and Adaptive colors in Settings > Display.",
                currentReportingNote = "Current reporting may vary between microamps and milliamps across MediaTek and Snapdragon models.",
            )
            m.contains("xiaomi") -> OemProfile(
                key = "xiaomi",
                displayName = "Xiaomi (HyperOS / MIUI)",
                batteryOptimizationNote = "Inspect Security / Battery > App battery saver and disable unnecessary wake locks.",
                displayCalibrationNote = "Customize color temperature and gamut in Settings > Display > Color scheme.",
                currentReportingNote = "Xiaomi models frequently report current_now with inverted sign compared to AOSP conventions.",
            )
            m.contains("oneplus") -> OemProfile(
                key = "oneplus",
                displayName = "OnePlus (OxygenOS)",
                batteryOptimizationNote = "Use Settings > Battery > Battery health & More settings for Smart Rapid Charging controls.",
                displayCalibrationNote = "Switch between Natural, Pro, and Vivid profiles in Settings > Display & brightness > Screen color mode.",
                currentReportingNote = "Dual-cell SuperVOOC devices may report halved cell current or pack-equivalent current depending on kernel.",
            )
            m.contains("realme") -> OemProfile(
                key = "realme",
                displayName = "Realme (realme UI)",
                batteryOptimizationNote = "Review Battery > App battery management and turn on Optimized night charging.",
                displayCalibrationNote = "Change Screen color mode in Settings > Display & brightness.",
                currentReportingNote = "Dual-cell fast-charging models can display pack voltage above 8 V or single-cell voltage ~4 V.",
            )
            m.contains("oppo") -> OemProfile(
                key = "oppo",
                displayName = "OPPO (ColorOS)",
                batteryOptimizationNote = "Open Battery > Battery health & charging settings to reduce continuous high-voltage wear.",
                displayCalibrationNote = "Tune screen color mode under Settings > Display & brightness > Screen color mode.",
                currentReportingNote = "SuperVOOC devices may throttle charging current smoothly when screen is active or warm.",
            )
            m.contains("vivo") -> OemProfile(
                key = "vivo",
                displayName = "Vivo (Funtouch / OriginOS)",
                batteryOptimizationNote = "Inspect Battery > Background power consumption management to limit idle drain.",
                displayCalibrationNote = "Set color profile and eye protection in Settings > Display & brightness > Screen colors.",
                currentReportingNote = "Current sampling intervals on some Vivo firmware update every 2–5 seconds.",
            )
            m.contains("google") || m.contains("pixel") -> OemProfile(
                key = "google",
                displayName = "Google Pixel",
                batteryOptimizationNote = "Enable Adaptive Battery and Adaptive Charging in Settings > Battery.",
                displayCalibrationNote = "Switch between Natural and Adaptive colors in Settings > Display > Colors.",
                currentReportingNote = "Pixel devices (Android 14+) expose standard BatteryManager properties including cycle count where supported.",
            )
            m.contains("infinix") -> OemProfile(
                key = "infinix",
                displayName = "Infinix (XOS)",
                batteryOptimizationNote = "Check Power Marathon > Battery settings to manage background apps and standby drain.",
                displayCalibrationNote = "Adjust color temperature in Settings > Display & brightness.",
                currentReportingNote = "Some XOS MediaTek kernels omit current_average or charge_counter from user-space APIs.",
            )
            m.contains("tecno") -> OemProfile(
                key = "tecno",
                displayName = "Tecno (HiOS)",
                batteryOptimizationNote = "Use Phone Master / Battery Lab to review high-drain apps and charging protection.",
                displayCalibrationNote = "Configure display brightness and color tone under Settings > Display & brightness.",
                currentReportingNote = "Some Tecno models expose only instantaneous current_now or omit fuel-gauge counters.",
            )
            m.contains("itel") -> OemProfile(
                key = "itel",
                displayName = "itel (itel OS)",
                batteryOptimizationNote = "Keep background apps minimal in Settings > Battery and avoid extreme heat while charging.",
                displayCalibrationNote = "Use Settings > Display to tune brightness and night light balance.",
                currentReportingNote = "Entry-level kernels frequently omit battery current and charge counter hardware registers.",
            )
            m.contains("motorola") || m.contains("moto") -> OemProfile(
                key = "motorola",
                displayName = "Motorola (My UX / Hello UI)",
                batteryOptimizationNote = "Enable Adaptive Battery and Optimized charging under Settings > Battery.",
                displayCalibrationNote = "Pick Natural or Saturated color modes in Settings > Display > Colors.",
                currentReportingNote = "Motorola devices generally follow standard AOSP BatteryManager conventions.",
            )
            else -> OemProfile(
                key = "generic",
                displayName = "${manufacturerRaw.replaceFirstChar { it.uppercase() }} (Android)",
                batteryOptimizationNote = "Review Android Settings > Battery > Battery usage and Adaptive Battery.",
                displayCalibrationNote = "Check Settings > Display for color mode, night light, and adaptive brightness options.",
                currentReportingNote = "Hardware fuel-gauge exposure depends on your device manufacturer's kernel implementation.",
            )
        }
    }

    /**
     * Opens a standard Android Settings screen safely, falling back to main Settings
     * if the target action is unavailable on a given manufacturer ROM.
     */
    fun openSettingsSafely(context: Context, action: String?): Boolean {
        val candidates = listOfNotNull(action, Settings.ACTION_SETTINGS)
        for (intentAction in candidates) {
            try {
                val intent = Intent(intentAction).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (intent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(intent)
                    return true
                }
            } catch (_: Exception) {
                // Safely try next fallback
            }
        }
        return false
    }
}
