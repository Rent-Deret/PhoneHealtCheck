package com.example.domain.model

enum class MonitorMode(val label: String, val intervalMs: Long, val summary: String) {
    LOW_IMPACT("Low Impact", 4000L, "4.0s sampling · minimal overhead"),
    BALANCED("Balanced", 1500L, "1.5s sampling · default"),
    REAL_TIME("Real-Time", 1000L, "1.0s sampling · active monitoring"),
}

enum class DeviceMonitorTab(val label: String) {
    MONITOR("Monitor"),
    STORAGE("Storage"),
    PROCESSES("Processes"),
}

enum class AppSortOrder(val label: String) {
    MEMORY("Memory"),
    CPU("CPU"),
    STORAGE("Storage"),
    BATTERY("Battery"),
}

enum class AppFilter(val label: String) {
    ALL("All"),
    FOREGROUND("Foreground"),
    BACKGROUND("Background"),
}

data class CpuCoreInfo(
    val coreIndex: Int,
    val usagePct: Float? = null,
    val currentFreqKhz: Long? = null,
    val maxFreqKhz: Long? = null,
    val frequencyRatioPct: Float? = null,
    val isOnline: Boolean? = null,
)

data class CpuMonitorSnapshot(
    val modelName: String = "Unavailable",
    val architecture: String = "Unavailable",
    val coreCount: Int = 0,
    val onlineCoreCount: Int? = null,
    val totalUsagePct: Float? = null,
    val perCoreInfo: List<CpuCoreInfo> = emptyList(),
    val perCoreUsageSupported: Boolean = false,
    val currentFreqKhz: Long? = null,
    val maxFreqKhz: Long? = null,
    val totalCurrentFreqKhz: Long? = null,
    val totalMaxFreqKhz: Long? = null,
    val aggregateFrequencyRatioPct: Float? = null,
    val frequencyHistory: List<Float> = emptyList(),
    val temperatureC: Float? = null,
    val loadAverage: String? = null,
    val usageHistory: List<Float> = emptyList(),
    val statusNote: String = "Awaiting first /proc/stat delta sample.",
    val timestampMs: Long = System.currentTimeMillis(),
)

data class GpuMonitorSnapshot(
    val model: String = "Unavailable",
    val vendor: String = "Unavailable",
    val architecture: String = "Unavailable",
    val glVersion: String = "Unavailable",
    val vulkanSupport: String = "Unavailable",
    val utilizationPct: Float? = null,
    val frequencyMhz: Long? = null,
    val maxFrequencyMhz: Long? = null,
    val temperatureC: Float? = null,
    val memoryInfo: String? = null,
    val metricsSupported: Boolean = false,
    val limitationNote: String = "GPU utilization counters are restricted by kernel/SELinux permissions on most non-rooted Android devices.",
    val usageHistory: List<Float> = emptyList(),
    val frequencyHistory: List<Float> = emptyList(),
    val timestampMs: Long = System.currentTimeMillis(),
)

data class MemoryMonitorSnapshot(
    val totalBytes: Long = 0L,
    val usedBytes: Long = 0L,
    val availableBytes: Long = 0L,
    val freeBytes: Long? = null,
    val cachedBytes: Long? = null,
    val buffersBytes: Long? = null,
    val swapTotalBytes: Long? = null,
    val swapFreeBytes: Long? = null,
    val ownAppPssBytes: Long = 0L,
    val usagePct: Float = 0f,
    val isLowMemory: Boolean = false,
    val usageHistory: List<Float> = emptyList(),
    val sourceNote: String = "ActivityManager.MemoryInfo",
    val timestampMs: Long = System.currentTimeMillis(),
)

data class MemoryJunkReport(
    val ownCacheBytes: Long = 0L,
    val ownAppPssBytes: Long = 0L,
    val reclaimableCachedBytes: Long? = null,
    val availableBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val summary: String = "",
    val warnings: List<String> = emptyList(),
    val scanTimestampMs: Long = System.currentTimeMillis(),
)

data class StorageVolumeInfo(
    val label: String,
    val path: String,
    val isExternal: Boolean,
    val totalBytes: Long,
    val usedBytes: Long,
    val availableBytes: Long,
    val usagePct: Float,
)

enum class StorageJunkCategory(val label: String, val isProtected: Boolean) {
    OWN_CACHE("App Cache", false),
    OWN_TEMP("Temporary File", false),
    ACCESSIBLE_CACHE("Accessible Cache", true),
    RESIDUAL("Residual File", true),
    PERSONAL_PROTECTED("Personal User Data (Protected)", true),
    APP_DATA_PROTECTED("Important App Data (Protected)", true),
}

data class StorageJunkItem(
    val id: String,
    val name: String,
    val category: StorageJunkCategory,
    val sizeBytes: Long,
    val path: String,
    val reason: String,
    val isRemovableSafely: Boolean,
)

data class StorageJunkReport(
    val items: List<StorageJunkItem> = emptyList(),
    val totalRemovableBytes: Long = 0L,
    val protectedItemCount: Int = 0,
    val scanTimestampMs: Long = System.currentTimeMillis(),
    val summaryNote: String = "",
)

data class AppProcessEntry(
    val packageName: String,
    val appName: String,
    val ramBytes: Long? = null,
    val cpuPct: Float? = null,
    val storageBytes: Long? = null,
    val cacheBytes: Long? = null,
    val statusLabel: String,
    val isForegroundRecent: Boolean = false,
    val isRunningProcess: Boolean = false,
    val isOwnApp: Boolean = false,
    val lastUsedMs: Long? = null,
    val foregroundTimeMs: Long? = null,
    val batteryNote: String? = null,
)

data class DeviceMonitorUiState(
    val activeTab: DeviceMonitorTab = DeviceMonitorTab.MONITOR,
    val mode: MonitorMode = MonitorMode.BALANCED,
    val isMonitoringActive: Boolean = false,
    val isRefreshing: Boolean = false,
    val lastUpdatedMs: Long = 0L,
    val cpu: CpuMonitorSnapshot = CpuMonitorSnapshot(),
    val gpu: GpuMonitorSnapshot = GpuMonitorSnapshot(),
    val memory: MemoryMonitorSnapshot = MemoryMonitorSnapshot(),
    val volumes: List<StorageVolumeInfo> = emptyList(),
    val memoryJunkReport: MemoryJunkReport? = null,
    val isScanningMemoryJunk: Boolean = false,
    val storageJunkReport: StorageJunkReport? = null,
    val isScanningStorageJunk: Boolean = false,
    val lastCleanupMessage: String? = null,
    val runningApps: List<AppProcessEntry> = emptyList(),
    val isLoadingApps: Boolean = false,
    val hasUsageAccess: Boolean = false,
    val appSearchQuery: String = "",
    val appSortOrder: AppSortOrder = AppSortOrder.MEMORY,
    val appFilter: AppFilter = AppFilter.ALL,
)
