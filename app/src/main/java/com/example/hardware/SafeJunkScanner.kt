package com.example.hardware

import android.content.Context
import android.os.Environment
import com.example.domain.model.MemoryJunkReport
import com.example.domain.model.MemoryMonitorSnapshot
import com.example.domain.model.StorageJunkCategory
import com.example.domain.model.StorageJunkItem
import com.example.domain.model.StorageJunkReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Strict, safety-first Memory & Storage Junk analyzer.
 *
 * File protection rules:
 * - NEVER deletes personal files (photos, videos, music, documents, downloads).
 * - NEVER deletes app databases, SharedPreferences, configs, or unknown files.
 * - NEVER force-stops background apps or promises permanent RAM increases.
 * - Deletion is strictly confined to canonical paths inside PhoneCareCheck's own cacheDir / externalCacheDir
 *   and ONLY after explicit user confirmation of the inspected file list.
 */
object SafeJunkScanner {

    private val protectedDirNames = setOf(
        "dcim", "pictures", "movies", "music", "documents", "download", "downloads",
        "databases", "shared_prefs", "files", "backup", "backups",
    )

    fun analyzeMemory(
        snapshot: MemoryMonitorSnapshot,
        ownCacheBytes: Long,
    ): MemoryJunkReport {
        val warnings = mutableListOf<String>()
        if (snapshot.isLowMemory) {
            warnings.add("Android reports low-memory pressure. Closing heavy foreground apps manually may help temporarily.")
        }
        warnings.add("Linux/Android intentionally uses free RAM for page cache to speed up app launches. Cached memory is NOT junk.")
        warnings.add("Non-root apps cannot force-stop other apps or permanently increase installed RAM capacity.")

        val summary = buildString {
            append("Memory usage is ${"%.1f".format(snapshot.usagePct)}%. ")
            if (snapshot.cachedBytes != null) {
                append("Reclaimable kernel page cache is managed automatically by Android. ")
            }
            if (ownCacheBytes > 0L) {
                append("PhoneCareCheck currently holds ${ownCacheBytes / 1024L} KB of its own cache.")
            } else {
                append("PhoneCareCheck cache is minimal.")
            }
        }

        return MemoryJunkReport(
            ownCacheBytes = ownCacheBytes,
            ownAppPssBytes = snapshot.ownAppPssBytes,
            reclaimableCachedBytes = snapshot.cachedBytes,
            availableBytes = snapshot.availableBytes,
            totalBytes = snapshot.totalBytes,
            summary = summary,
            warnings = warnings,
            scanTimestampMs = System.currentTimeMillis(),
        )
    }

    suspend fun scanStorageJunk(context: Context): StorageJunkReport = withContext(Dispatchers.IO) {
        val items = mutableListOf<StorageJunkItem>()

        // 1. Inspect PhoneCareCheck's own internal cacheDir & externalCacheDir (safely removable after confirmation)
        val cacheRoots = listOfNotNull(context.cacheDir, context.externalCacheDir)
        for (root in cacheRoots) {
            if (!root.exists()) continue
            collectOwnCacheItems(root, items)
        }

        // 2. Inventory protected app data directories (NEVER marked removable!)
        val dataDir = context.filesDir
        val dbDir = context.getDatabasePath("phonecarecheck.db").parentFile
        val ownFilesBytes = folderSize(dataDir)
        if (ownFilesBytes > 0L) {
            items.add(
                StorageJunkItem(
                    id = "protected_app_files",
                    name = "App Internal Files",
                    category = StorageJunkCategory.APP_DATA_PROTECTED,
                    sizeBytes = ownFilesBytes,
                    path = dataDir.absolutePath,
                    reason = "Protected: Important application data is never removed.",
                    isRemovableSafely = false,
                ),
            )
        }
        val dbBytes = folderSize(dbDir)
        if (dbBytes > 0L && dbDir != null) {
            items.add(
                StorageJunkItem(
                    id = "protected_app_databases",
                    name = "Diagnostic Databases (Room)",
                    category = StorageJunkCategory.APP_DATA_PROTECTED,
                    sizeBytes = dbBytes,
                    path = dbDir.absolutePath,
                    reason = "Protected: Contains saved battery history and diagnostic reports.",
                    isRemovableSafely = false,
                ),
            )
        }

        // 3. Flag standard personal media/document folders explicitly as Protected (read-only notice, no broad permissions)
        val protectedLabels = listOf(
            Environment.DIRECTORY_DCIM to "Photos & Camera (DCIM)",
            Environment.DIRECTORY_PICTURES to "Pictures",
            Environment.DIRECTORY_MOVIES to "Videos & Movies",
            Environment.DIRECTORY_MUSIC to "Audio & Music",
            Environment.DIRECTORY_DOCUMENTS to "Documents",
            Environment.DIRECTORY_DOWNLOADS to "Downloads",
        )
        protectedLabels.forEach { (envType, label) ->
            items.add(
                StorageJunkItem(
                    id = "protected_user_$envType",
                    name = label,
                    category = StorageJunkCategory.PERSONAL_PROTECTED,
                    sizeBytes = 0L,
                    path = "Android Managed ($envType)",
                    reason = "Protected: Personal user files are never scanned for deletion or removed.",
                    isRemovableSafely = false,
                ),
            )
        }

        val removableBytes = items.filter { it.isRemovableSafely }.sumOf { it.sizeBytes }
        val protectedCount = items.count { !it.isRemovableSafely }
        val summary = if (removableBytes > 0L) {
            "Found ${items.count { it.isRemovableSafely }} safe cache/temp item(s) belonging solely to PhoneCareCheck. Review each item before confirming removal."
        } else {
            "No removable cache or temporary files found in PhoneCareCheck's own directories."
        }

        StorageJunkReport(
            items = items.sortedWith(compareByDescending<StorageJunkItem> { it.isRemovableSafely }.thenByDescending { it.sizeBytes }),
            totalRemovableBytes = removableBytes,
            protectedItemCount = protectedCount,
            scanTimestampMs = System.currentTimeMillis(),
            summaryNote = summary,
        )
    }

    private fun collectOwnCacheItems(root: File, out: MutableList<StorageJunkItem>) {
        val children = root.listFiles() ?: return
        for (child in children.take(80)) {
            if (isProtectedName(child.name)) continue
            val size = if (child.isDirectory) folderSize(child) else child.length()
            if (size <= 0L && child.isFile) continue
            val isTemp = child.name.endsWith(".tmp", true) ||
                child.name.endsWith(".temp", true) ||
                child.name.startsWith("pcc_bench_", true)
            val category = if (isTemp) StorageJunkCategory.OWN_TEMP else StorageJunkCategory.OWN_CACHE
            val reason = if (isTemp) {
                "Leftover temporary file created by PhoneCareCheck."
            } else {
                "Regenerable cache data belonging only to PhoneCareCheck."
            }
            out.add(
                StorageJunkItem(
                    id = child.absolutePath,
                    name = child.name,
                    category = category,
                    sizeBytes = size,
                    path = child.absolutePath,
                    reason = reason,
                    isRemovableSafely = true,
                ),
            )
        }
    }

    /**
     * Deletes ONLY user-confirmed files whose canonical paths strictly reside inside
     * [context.cacheDir] or [context.externalCacheDir].
     */
    suspend fun deleteConfirmedOwnFiles(
        context: Context,
        items: List<StorageJunkItem>,
    ): Pair<Int, Long> = withContext(Dispatchers.IO) {
        val allowedRoots = listOfNotNull(context.cacheDir, context.externalCacheDir)
            .mapNotNull { runCatching { it.canonicalPath }.getOrNull() }
        var deletedCount = 0
        var freedBytes = 0L

        for (item in items) {
            if (!item.isRemovableSafely) continue
            if (!isPathAllowedForDeletion(item.path, allowedRoots)) continue
            val file = File(item.path)
            if (!file.exists()) continue
            val size = if (file.isDirectory) folderSize(file) else file.length()
            val deleted = runCatching { file.deleteRecursively() }.getOrDefault(false)
            if (deleted) {
                deletedCount += 1
                freedBytes += size
            }
        }
        deletedCount to freedBytes
    }

    internal fun isProtectedName(name: String): Boolean {
        val lower = name.lowercase()
        return lower in protectedDirNames ||
            lower.endsWith(".db") ||
            lower.endsWith(".db-wal") ||
            lower.endsWith(".db-shm") ||
            lower.endsWith(".preferences_pb")
    }

    internal fun isPathAllowedForDeletion(candidatePath: String, allowedCanonicalRoots: List<String>): Boolean {
        val candidateFile = File(candidatePath)
        if (isProtectedName(candidateFile.name)) return false
        val canonical = runCatching { candidateFile.canonicalPath }.getOrNull() ?: return false
        return allowedCanonicalRoots.any { root ->
            canonical.startsWith(root + File.separator)
        }
    }

    private fun folderSize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        var total = 0L
        dir.listFiles()?.forEach { child ->
            total += if (child.isDirectory) folderSize(child) else child.length()
        }
        return total
    }
}
