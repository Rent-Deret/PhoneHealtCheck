package com.example.hardware

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Debug
import android.os.Process
import android.os.storage.StorageManager
import com.example.domain.model.AppProcessEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Non-root Running Applications & Usage observer.
 *
 * Compliance guarantees:
 * - Never requests Accessibility Service or QUERY_ALL_PACKAGES.
 * - Uses Intent(ACTION_MAIN, CATEGORY_LAUNCHER) declared via <queries>.
 * - Gracefully handles missing optional PACKAGE_USAGE_STATS permission.
 * - Reports exact own-process PSS memory; never fabricates RAM/CPU/battery for third-party apps.
 */
class RunningAppsProvider(private val context: Context) {

    fun hasUsageStatsAccess(): Boolean {
        return try {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName,
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName,
                )
            }
            mode == AppOpsManager.MODE_ALLOWED
        } catch (_: Exception) {
            false
        }
    }

    suspend fun loadApps(): Pair<Boolean, List<AppProcessEntry>> = withContext(Dispatchers.IO) {
        val usageGranted = hasUsageStatsAccess()
        val pm = context.packageManager
        val entries = mutableMapOf<String, AppProcessEntry>()

        // 1. Discover visible launcher apps via <queries> (no QUERY_ALL_PACKAGES needed)
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(launcherIntent, 0)
            }
        }.getOrDefault(emptyList())

        // 2. Own running process telemetry (real exact values via ActivityManager/Debug)
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val runningProcesses = runCatching { am?.runningAppProcesses.orEmpty() }.getOrDefault(emptyList())
        val runningPkgSet = runningProcesses.map { it.processName.substringBefore(":") }.toSet()

        val ownPssBytes = runCatching {
            val info = Debug.MemoryInfo()
            Debug.getMemoryInfo(info)
            info.totalPss.toLong() * 1024L
        }.getOrDefault(0L)

        // 3. UsageStatsManager (only populated when user granted optional Usage Access)
        val now = System.currentTimeMillis()
        val usageMap = if (usageGranted) {
            runCatching {
                val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                usm?.queryUsageStats(
                    UsageStatsManager.INTERVAL_DAILY,
                    now - TimeUnit.HOURS.toMillis(24),
                    now,
                ).orEmpty().associateBy { it.packageName }
            }.getOrDefault(emptyMap())
        } else {
            emptyMap()
        }

        val storageStatsManager = if (usageGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager
        } else null

        val userHandle = Process.myUserHandle()

        for (ri in resolved.take(120)) {
            val pkg = ri.activityInfo?.packageName ?: continue
            if (entries.containsKey(pkg)) continue
            val label = runCatching { ri.loadLabel(pm)?.toString() }.getOrNull().orEmpty().ifBlank { pkg }
            val isOwn = pkg == context.packageName
            val isRunning = pkg in runningPkgSet || isOwn
            val usage = usageMap[pkg]
            val fgTime = usage?.totalTimeInForeground?.takeIf { it > 0L }
            val lastUsed = usage?.lastTimeUsed?.takeIf { it > 0L }
            val isRecent = lastUsed != null && (now - lastUsed) <= TimeUnit.MINUTES.toMillis(30)

            var totalStorage: Long? = null
            var cacheStorage: Long? = null
            if (storageStatsManager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching {
                    val st = storageStatsManager.queryStatsForPackage(StorageManager.UUID_DEFAULT, pkg, userHandle)
                    totalStorage = st.appBytes + st.dataBytes
                    cacheStorage = st.cacheBytes
                }
            }

            val statusLabel = when {
                isOwn -> "Active"
                isRecent -> "Recent Usage"
                isRunning -> "Running Process"
                usageGranted -> "Idle"
                else -> "Installed"
            }

            entries[pkg] = AppProcessEntry(
                packageName = pkg,
                appName = label,
                ramBytes = if (isOwn && ownPssBytes > 0L) ownPssBytes else null,
                cpuPct = null, // Non-root Android restricts per-UID live CPU ticks for other apps
                storageBytes = totalStorage,
                cacheBytes = cacheStorage,
                statusLabel = statusLabel,
                isForegroundRecent = isOwn || isRecent,
                isRunningProcess = isRunning,
                isOwnApp = isOwn,
                lastUsedMs = lastUsed,
                foregroundTimeMs = fgTime,
                batteryNote = if (isOwn) "Active diagnostic session" else "Unavailable (Android restricts per-app battery API)",
            )
        }

        // Guarantee own app always appears even in test environments with minimal PackageManager
        if (!entries.containsKey(context.packageName)) {
            entries[context.packageName] = AppProcessEntry(
                packageName = context.packageName,
                appName = "PhoneCareCheck",
                ramBytes = ownPssBytes.takeIf { it > 0L },
                cpuPct = null,
                storageBytes = null,
                cacheBytes = null,
                statusLabel = "Active",
                isForegroundRecent = true,
                isRunningProcess = true,
                isOwnApp = true,
                batteryNote = "Active diagnostic session",
            )
        }

        val sorted = entries.values.sortedWith(
            compareByDescending<AppProcessEntry> { it.isOwnApp }
                .thenByDescending { it.isForegroundRecent }
                .thenByDescending { it.lastUsedMs ?: 0L }
                .thenBy { it.appName.lowercase() },
        )
        usageGranted to sorted
    }
}
