package com.example.hardware

import android.content.Context
import android.content.pm.PackageManager
import android.opengl.GLES20
import android.os.Build
import com.example.domain.model.GpuMonitorSnapshot
import java.io.File
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLContext
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.egl.EGLSurface

/**
 * Non-root GPU identifier and optional read-only sysfs telemetry probe.
 *
 * Guarantees:
 * - Queries real OpenGL ES renderer/vendor/version once via a short-lived 1x1 offscreen EGL10 pbuffer.
 * - Never substitutes FPS or frame times for GPU utilization.
 * - Clearly reports metricsSupported = false when kernel/SELinux restricts live utilization/temp nodes.
 */
class GpuInfoProvider(
    private val context: Context?,
    private val rootPrefix: String = "",
) {
    private data class CachedGpuIdentity(
        val model: String,
        val vendor: String,
        val glVersion: String,
        val architecture: String,
        val vulkanSupport: String,
    )

    @Volatile
    private var cachedIdentity: CachedGpuIdentity? = null

    @Volatile
    private var cachedMaxFreqMhz: Long? = null

    @Volatile
    private var blockedProbePaths: MutableSet<String> = mutableSetOf()

    @Volatile
    private var maxFreqChecked: Boolean = false

    fun readSnapshot(
        previousHistory: List<Float> = emptyList(),
        previousFrequencyHistory: List<Float> = emptyList(),
        forceReprobe: Boolean = false,
    ): GpuMonitorSnapshot {
        val now = System.currentTimeMillis()
        if (forceReprobe) {
            blockedProbePaths = mutableSetOf()
            maxFreqChecked = false
            cachedMaxFreqMhz = null
        }
        val identity = cachedIdentity ?: loadIdentity().also { cachedIdentity = it }

        val utilization = probeGpuUtilizationPct()
        val freqMhz = probeGpuFrequencyMhz()
        val maxFreqMhz = if (!maxFreqChecked) {
            maxFreqChecked = true
            probeGpuMaxFrequencyMhz().also { cachedMaxFreqMhz = it }
        } else {
            cachedMaxFreqMhz
        }
        val tempC = probeGpuTemperatureC()
        val memInfo = probeGpuMemoryText()
        val supported = utilization != null || freqMhz != null || maxFreqMhz != null || tempC != null

        val nextHistory = if (utilization != null) {
            (previousHistory + utilization).takeLast(60)
        } else {
            previousHistory
        }
        val nextFreqHistory = if (freqMhz != null) {
            (previousFrequencyHistory + freqMhz.toFloat()).takeLast(60)
        } else {
            previousFrequencyHistory
        }

        val limitation = when {
            utilization != null -> "Live GPU utilization read from kernel sysfs (read-only)."
            supported -> "Some GPU counters are exposed, but live utilization % is blocked by non-root SELinux permissions."
            else -> "GPU utilization, clock, and thermal sysfs nodes are restricted on this firmware. FPS is never used as utilization."
        }

        return GpuMonitorSnapshot(
            model = identity.model,
            vendor = identity.vendor,
            architecture = identity.architecture,
            glVersion = identity.glVersion,
            vulkanSupport = identity.vulkanSupport,
            utilizationPct = utilization,
            frequencyMhz = freqMhz,
            maxFrequencyMhz = maxFreqMhz,
            temperatureC = tempC,
            memoryInfo = memInfo,
            metricsSupported = supported,
            limitationNote = limitation,
            usageHistory = nextHistory,
            frequencyHistory = nextFreqHistory,
            timestampMs = now,
        )
    }

    private fun loadIdentity(): CachedGpuIdentity {
        val glInfo = queryOpenGlStringsSafely()
        val renderer = glInfo.first.ifBlank { "Unavailable" }
        val vendor = glInfo.second.ifBlank { "Unavailable" }
        val version = glInfo.third.ifBlank { "Unavailable" }
        val arch = classifyArchitecture(renderer, vendor)
        val vulkan = readVulkanSupport()
        return CachedGpuIdentity(
            model = renderer,
            vendor = vendor,
            glVersion = version,
            architecture = arch,
            vulkanSupport = vulkan,
        )
    }

    private fun queryOpenGlStringsSafely(): Triple<String, String, String> {
        var egl: EGL10? = null
        var display: EGLDisplay? = null
        var context: EGLContext? = null
        var surface: EGLSurface? = null
        return try {
            egl = EGLContext.getEGL() as? EGL10 ?: return Triple("", "", "")
            display = egl.eglGetDisplay(EGL10.EGL_DEFAULT_DISPLAY)
            if (display == null || display == EGL10.EGL_NO_DISPLAY) return Triple("", "", "")
            val version = IntArray(2)
            if (!egl.eglInitialize(display, version)) return Triple("", "", "")

            val configAttribs = intArrayOf(
                EGL10.EGL_RED_SIZE, 8,
                EGL10.EGL_GREEN_SIZE, 8,
                EGL10.EGL_BLUE_SIZE, 8,
                EGL10.EGL_RENDERABLE_TYPE, 4, // EGL_OPENGL_ES2_BIT
                EGL10.EGL_SURFACE_TYPE, EGL10.EGL_PBUFFER_BIT,
                EGL10.EGL_NONE,
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfig = IntArray(1)
            if (!egl.eglChooseConfig(display, configAttribs, configs, 1, numConfig) || numConfig[0] == 0) {
                return Triple("", "", "")
            }
            val config = configs[0] ?: return Triple("", "", "")

            val ctxAttribs = intArrayOf(0x3098, 2, EGL10.EGL_NONE) // EGL_CONTEXT_CLIENT_VERSION = 2
            context = egl.eglCreateContext(display, config, EGL10.EGL_NO_CONTEXT, ctxAttribs)
            if (context == null || context == EGL10.EGL_NO_CONTEXT) return Triple("", "", "")

            val surfAttribs = intArrayOf(EGL10.EGL_WIDTH, 1, EGL10.EGL_HEIGHT, 1, EGL10.EGL_NONE)
            surface = egl.eglCreatePbufferSurface(display, config, surfAttribs)
            if (surface == null || surface == EGL10.EGL_NO_SURFACE) return Triple("", "", "")

            if (!egl.eglMakeCurrent(display, surface, surface, context)) return Triple("", "", "")

            val renderer = GLES20.glGetString(GLES20.GL_RENDERER).orEmpty().trim()
            val vendor = GLES20.glGetString(GLES20.GL_VENDOR).orEmpty().trim()
            val glVersion = GLES20.glGetString(GLES20.GL_VERSION).orEmpty().trim()
            Triple(renderer, vendor, glVersion)
        } catch (_: Throwable) {
            Triple("", "", "")
        } finally {
            runCatching {
                if (egl != null && display != null && display != EGL10.EGL_NO_DISPLAY) {
                    egl.eglMakeCurrent(display, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_CONTEXT)
                    if (surface != null && surface != EGL10.EGL_NO_SURFACE) {
                        egl.eglDestroySurface(display, surface)
                    }
                    if (context != null && context != EGL10.EGL_NO_CONTEXT) {
                        egl.eglDestroyContext(display, context)
                    }
                    egl.eglTerminate(display)
                }
            }
        }
    }

    private fun readVulkanSupport(): String {
        val ctx = context ?: return "Unavailable"
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return "Not Supported (< API 24)"
        val pm = ctx.packageManager ?: return "Unavailable"
        val hasLevel = pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL)
        if (!hasLevel) return "Not Reported"
        val versionFeature = pm.systemAvailableFeatures
            .firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_VERSION }
        return if (versionFeature != null) {
            val v = versionFeature.version
            val major = (v shr 22) and 0x3FF
            val minor = (v shr 12) and 0x3FF
            "Supported ($major.$minor)"
        } else {
            "Supported"
        }
    }

    private fun probeGpuUtilizationPct(): Float? {
        val candidates = listOf(
            "/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage",
            "/sys/class/kgsl/kgsl-3d0/gpubusy",
            "/sys/class/misc/mali0/device/utilization",
            "/sys/kernel/gpu/gpu_busy",
        )
        for (path in candidates) {
            val raw = readFileSafe(path) ?: continue
            // kgsl gpubusy format is "busy total"
            val parts = raw.split(Regex("\\s+")).filter { it.isNotBlank() }
            if (parts.size == 2 && path.endsWith("gpubusy")) {
                val busy = parts[0].toFloatOrNull()
                val total = parts[1].toFloatOrNull()
                if (busy != null && total != null && total > 0f) {
                    return ((busy / total) * 100f).coerceIn(0f, 100f)
                }
            } else {
                val num = parts.firstOrNull()?.replace("%", "")?.toFloatOrNull()
                if (num != null && num in 0f..100f) return num
            }
        }
        return null
    }

    private fun probeGpuFrequencyMhz(): Long? {
        val candidates = listOf(
            "/sys/class/kgsl/kgsl-3d0/gpuclk",
            "/sys/class/kgsl/kgsl-3d0/devfreq/cur_freq",
            "/sys/kernel/gpu/gpu_clock",
            "/sys/class/misc/mali0/device/devfreq/cur_freq",
        )
        for (path in candidates) {
            val raw = readFileSafe(path) ?: continue
            parseGpuFreqMhz(raw)?.let { return it }
        }
        return null
    }

    private fun probeGpuMaxFrequencyMhz(): Long? {
        val candidates = listOf(
            "/sys/class/kgsl/kgsl-3d0/max_gpuclk",
            "/sys/class/kgsl/kgsl-3d0/devfreq/max_freq",
            "/sys/kernel/gpu/gpu_max_clock",
            "/sys/class/misc/mali0/device/devfreq/max_freq",
        )
        for (path in candidates) {
            val raw = readFileSafe(path) ?: continue
            parseGpuFreqMhz(raw)?.let { return it }
        }
        return null
    }

    private fun probeGpuTemperatureC(): Float? {
        val candidates = listOf(
            "/sys/class/kgsl/kgsl-3d0/temp",
            "/sys/kernel/gpu/gpu_temp",
        )
        for (path in candidates) {
            val raw = readFileSafe(path)?.toFloatOrNull() ?: continue
            if (raw <= 0f) continue
            val normalized = when {
                raw >= 1000f -> raw / 1000f
                raw >= 150f -> raw / 10f
                else -> raw
            }
            if (normalized in 5f..120f) return normalized
        }
        return null
    }

    private fun probeGpuMemoryText(): String? {
        val raw = readFileSafe("/sys/class/kgsl/kgsl-3d0/mem_pool_size") ?: return null
        val bytes = raw.toLongOrNull()?.takeIf { it > 0L } ?: return null
        return "%.1f MB pool".format(bytes / (1024.0 * 1024.0))
    }

    private fun readFileSafe(path: String): String? {
        if (path in blockedProbePaths) return null
        val file = if (rootPrefix.isEmpty()) File(path) else File(rootPrefix, path.removePrefix("/"))
        val value = runCatching {
            if (!file.exists() || !file.canRead()) return@runCatching null
            file.readText().trim().takeIf { it.isNotEmpty() }
        }.getOrNull()
        if (value == null) {
            blockedProbePaths.add(path)
        }
        return value
    }

    companion object {
        fun parseGpuFreqMhz(raw: String): Long? {
            val token = raw.trim().split(Regex("\\s+")).firstOrNull() ?: return null
            val value = token.toLongOrNull() ?: return null
            if (value <= 0L) return null
            return when {
                value >= 100_000_000L -> value / 1_000_000L // Hz -> MHz
                value >= 100_000L -> value / 1_000L         // kHz -> MHz
                else -> value                               // already MHz
            }
        }

        fun classifyArchitecture(renderer: String, vendor: String): String {
            val combined = "$vendor $renderer".lowercase()
            return when {
                "adreno" in combined -> "Qualcomm Adreno"
                "immortalis" in combined -> "ARM Immortalis"
                "mali" in combined -> "ARM Mali"
                "powervr" in combined -> "Imagination PowerVR"
                "xclipse" in combined -> "Samsung Xclipse (RDNA)"
                "nvidia" in combined || "tegra" in combined -> "NVIDIA Tegra"
                "intel" in combined -> "Intel Integrated"
                "swiftshader" in combined || "llvmpipe" in combined || "emulator" in combined -> "Software Renderer"
                renderer.isBlank() || renderer == "Unavailable" -> "Unavailable"
                else -> vendor.ifBlank { "Unknown" }
            }
        }
    }
}
