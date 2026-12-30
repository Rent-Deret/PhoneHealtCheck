package com.example.hardware

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.view.Display
import com.example.domain.model.DeviceSpecInfo
import java.io.File

interface DeviceInfoProvider {
    fun readDeviceSpec(batteryTechnology: String?): DeviceSpecInfo
}

class AndroidDeviceInfoProvider(private val context: Context) : DeviceInfoProvider {

    override fun readDeviceSpec(batteryTechnology: String?): DeviceSpecInfo {
        val pm = context.packageManager
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memoryInfo)

        val displayManager = context.getSystemService(DisplayManager::class.java)
        val display = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
        val metrics = context.resources.displayMetrics
        val resolution = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && display != null) {
            val mode = display.mode
            "${mode.physicalWidth} × ${mode.physicalHeight}"
        } else {
            "${metrics.widthPixels} × ${metrics.heightPixels}"
        }
        val refreshRate = display?.refreshRate ?: 60f
        val supportedRates = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && display != null) {
            display.supportedModes.map { it.refreshRate }.distinct().sorted()
        } else {
            listOf(refreshRate)
        }

        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensors = sensorManager?.getSensorList(Sensor.TYPE_ALL).orEmpty()

        val kernelVersion = runCatching { System.getProperty("os.version") ?: "Unavailable" }.getOrDefault("Unavailable")
        val socInfo = readSocInfo()
        val securityPatch = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Build.VERSION.SECURITY_PATCH else "Unavailable"

        val networkStatus = readNetworkStatus()
        val isEmulator = Build.FINGERPRINT.startsWith("generic") ||
            Build.FINGERPRINT.contains("emu") ||
            Build.MODEL.contains("sdk_gphone", ignoreCase = true) ||
            Build.MODEL.contains("Emulator", ignoreCase = true) ||
            Build.MANUFACTURER.contains("Genymotion", ignoreCase = true) ||
            Build.HARDWARE.contains("goldfish") ||
            Build.HARDWARE.contains("ranchu")

        return DeviceSpecInfo(
            manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() },
            brand = Build.BRAND.replaceFirstChar { it.uppercase() },
            model = Build.MODEL,
            product = Build.PRODUCT,
            deviceCodename = Build.DEVICE,
            androidVersion = Build.VERSION.RELEASE ?: "Unknown",
            sdkVersion = Build.VERSION.SDK_INT,
            securityPatch = securityPatch,
            kernelVersion = kernelVersion,
            buildNumber = Build.DISPLAY,
            bootloader = Build.BOOTLOADER,
            hardware = Build.HARDWARE,
            socInfo = socInfo,
            cpuAbi = Build.SUPPORTED_ABIS.joinToString(", "),
            cpuCoreCount = Runtime.getRuntime().availableProcessors(),
            totalRamBytes = memoryInfo.totalMem,
            availableRamBytes = memoryInfo.availMem,
            lowMemory = memoryInfo.lowMemory,
            displayResolution = resolution,
            refreshRateHz = refreshRate,
            supportedRefreshRates = supportedRates,
            screenDensityDpi = metrics.densityDpi,
            batteryTechnology = batteryTechnology,
            sensorCount = sensors.size,
            networkStatus = networkStatus,
            wifiSsidOrStatus = if (networkStatus.contains("Wi-Fi", true)) "Wi-Fi Connected" else networkStatus,
            hasFingerprint = pm.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT),
            hasCameraFront = pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_FRONT),
            hasCameraRear = pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY),
            hasFlash = pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH),
            hasMicrophone = pm.hasSystemFeature(PackageManager.FEATURE_MICROPHONE),
            hasNfc = pm.hasSystemFeature(PackageManager.FEATURE_NFC),
            hasBluetooth = pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH),
            hasGyroscope = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null,
            hasBarometer = sensorManager?.getDefaultSensor(Sensor.TYPE_PRESSURE) != null,
            hasProximity = sensorManager?.getDefaultSensor(Sensor.TYPE_PROXIMITY) != null,
            hasLightSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT) != null,
            hasStepCounter = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null,
            isEmulatorLikely = isEmulator,
        )
    }

    private fun readSocInfo(): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val socModel = Build.SOC_MODEL
            val socMfg = Build.SOC_MANUFACTURER
            if (!socModel.isNullOrBlank() && !socModel.equals("unknown", true)) {
                return if (!socMfg.isNullOrBlank() && !socMfg.equals("unknown", true)) {
                    "$socMfg $socModel"
                } else {
                    socModel
                }
            }
        }
        return runCatching {
            val cpuFile = File("/proc/cpuinfo")
            if (cpuFile.canRead()) {
                val lines = cpuFile.readLines()
                val hwLine = lines.firstOrNull { it.startsWith("Hardware", true) }
                    ?.substringAfter(":")?.trim()
                if (!hwLine.isNullOrBlank()) return@runCatching hwLine
            }
            Build.HARDWARE.ifBlank { "Unavailable" }
        }.getOrDefault(Build.HARDWARE.ifBlank { "Unavailable" })
    }

    private fun readNetworkStatus(): String {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return "Unavailable"
            val network = cm.activeNetwork ?: return "Offline"
            val caps = cm.getNetworkCapabilities(network) ?: return "Offline"
            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Connected (Wi-Fi)"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Connected (Cellular)"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Connected (Ethernet)"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "Connected (VPN)"
                else -> "Connected"
            }
        } catch (_: Exception) {
            "Unavailable"
        }
    }
}
