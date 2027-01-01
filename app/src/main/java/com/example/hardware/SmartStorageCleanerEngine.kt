package com.example.hardware

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.example.domain.model.CleanupSafetyTier
import com.example.domain.model.SmartCleanupResult
import com.example.domain.model.SmartScanCategory
import com.example.domain.model.SmartScanCategorySummary
import com.example.domain.model.SmartScanEntry
import com.example.domain.model.SmartScanResult
import com.example.domain.model.SmartScanStage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale

data class SmartScanProgress(
    val stage: SmartScanStage,
    val progressFraction: Float,
    val inspectedFileCount: Int,
    val potentialJunkBytes: Long,
    val statusMessage: String,
)

/**
 * Policy-compliant, non-root Smart Storage Cleaner engine.
 *
 * Access & safety guarantees:
 * - Zero broad storage permissions (no MANAGE_EXTERNAL_STORAGE, no READ_MEDIA_*, no READ_EXTERNAL_STORAGE).
 * - Scans PhoneCareCheck's own accessible directories plus an optional user-granted SAF folder tree.
 * - Never classifies personal media, documents, downloads, messaging media, databases, or backups as junk.
 * - Verifies duplicate candidates by matching size FIRST, then SHA-256 content hash (never filename alone).
 * - Deletion is restricted to explicitly selected entries residing inside app-owned cache dirs or a
 *   user-granted SAF document tree, rechecked immediately before deletion.
 */
class SmartStorageCleanerEngine {

    internal data class RawFileItem(
        val id: String,
        val name: String,
        val pathOrUri: String,
        val locationLabel: String,
        val sizeBytes: Long,
        val lastModifiedMs: Long,
        val isDirectory: Boolean,
        val isEmptyDirectory: Boolean,
        val isAppOwnedCache: Boolean,
        val isAppOwnedProtectedData: Boolean,
        val isSafDocument: Boolean,
        val isChildOfCacheRoot: Boolean,
        val fileRef: File? = null,
        val uriRef: Uri? = null,
    )

    suspend fun scan(
        context: Context,
        safTreeUri: String? = null,
        safFolderLabel: String? = null,
        largeFileThresholdBytes: Long = DEFAULT_LARGE_FILE_THRESHOLD_BYTES,
        onProgress: (SmartScanProgress) -> Unit = {},
    ): SmartScanResult = withContext(Dispatchers.IO) {
        val allItems = mutableListOf<RawFileItem>()
        var skippedInaccessible = 0

        onProgress(
            SmartScanProgress(
                stage = SmartScanStage.INITIALIZING,
                progressFraction = 0.05f,
                inspectedFileCount = 0,
                potentialJunkBytes = 0L,
                statusMessage = "Initializing non-root storage scanner…",
            ),
        )
        currentCoroutineContext().ensureActive()

        onProgress(
            SmartScanProgress(
                stage = SmartScanStage.ANALYZING_STORAGE,
                progressFraction = 0.14f,
                inspectedFileCount = 0,
                potentialJunkBytes = 0L,
                statusMessage = "Analyzing app-specific directories and granted folders…",
            ),
        )

        val cacheRoots = listOfNotNull(context.cacheDir, context.externalCacheDir)
        val allowedCanonicalCacheRoots = cacheRoots.mapNotNull { runCatching { it.canonicalPath }.getOrNull() }

        for (root in cacheRoots) {
            currentCoroutineContext().ensureActive()
            val label = if (root == context.cacheDir) "App Cache (Internal)" else "App Cache (External)"
            val collected = collectDirectoryTree(
                root = root,
                locationLabel = label,
                isAppOwnedCache = true,
                isAppOwnedProtectedData = false,
                onInaccessible = { skippedInaccessible += 1 },
            )
            allItems.addAll(collected)
        }

        // Read-only inventory of app-owned external files (never marked safe-to-delete automatically)
        context.getExternalFilesDir(null)?.let { extFiles ->
            currentCoroutineContext().ensureActive()
            allItems.addAll(
                collectDirectoryTree(
                    root = extFiles,
                    locationLabel = "App External Files",
                    isAppOwnedCache = false,
                    isAppOwnedProtectedData = true,
                    onInaccessible = { skippedInaccessible += 1 },
                ),
            )
        }

        // Optional user-granted SAF tree
        val parsedSafUri = safTreeUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
        var safActive = false
        if (parsedSafUri != null) {
            val safItems = collectSafTree(
                context = context,
                treeUri = parsedSafUri,
                locationLabel = safFolderLabel ?: "Selected Folder (SAF)",
                onInaccessible = { skippedInaccessible += 1 },
            )
            if (safItems.isNotEmpty() || isSafTreeReadable(context, parsedSafUri)) {
                safActive = true
                allItems.addAll(safItems)
            }
        }

        val limitations = buildLimitationNotes(hasSafFolder = safActive)
        analyzeRawItems(
            rawItems = allItems,
            skippedInaccessible = skippedInaccessible,
            allowedCanonicalCacheRoots = allowedCanonicalCacheRoots,
            largeFileThresholdBytes = largeFileThresholdBytes,
            hasSafFolder = safActive,
            safFolderLabel = safFolderLabel,
            limitationNotes = limitations,
            openInputStream = { item ->
                when {
                    item.fileRef != null -> runCatching { FileInputStream(item.fileRef) }.getOrNull()
                    item.uriRef != null -> runCatching { context.contentResolver.openInputStream(item.uriRef) }.getOrNull()
                    else -> null
                }
            },
            onProgress = onProgress,
        )
    }

    /**
     * Direct directory scanning entry point used by both Android tests and JVM unit tests.
     */
    suspend fun scanDirectories(
        cacheRoots: List<File>,
        userRoots: List<File> = emptyList(),
        largeFileThresholdBytes: Long = DEFAULT_LARGE_FILE_THRESHOLD_BYTES,
        onProgress: (SmartScanProgress) -> Unit = {},
    ): SmartScanResult = withContext(Dispatchers.IO) {
        val rawItems = mutableListOf<RawFileItem>()
        var skipped = 0
        val allowedCanonicalCacheRoots = cacheRoots.mapNotNull { runCatching { it.canonicalPath }.getOrNull() }

        onProgress(
            SmartScanProgress(
                stage = SmartScanStage.INITIALIZING,
                progressFraction = 0.05f,
                inspectedFileCount = 0,
                potentialJunkBytes = 0L,
                statusMessage = "Initializing scanner…",
            ),
        )
        onProgress(
            SmartScanProgress(
                stage = SmartScanStage.ANALYZING_STORAGE,
                progressFraction = 0.14f,
                inspectedFileCount = 0,
                potentialJunkBytes = 0L,
                statusMessage = "Scanning accessible directories…",
            ),
        )

        for (root in cacheRoots) {
            currentCoroutineContext().ensureActive()
            rawItems.addAll(
                collectDirectoryTree(
                    root = root,
                    locationLabel = "App Cache",
                    isAppOwnedCache = true,
                    isAppOwnedProtectedData = false,
                    onInaccessible = { skipped += 1 },
                ),
            )
        }
        for (root in userRoots) {
            currentCoroutineContext().ensureActive()
            rawItems.addAll(
                collectDirectoryTree(
                    root = root,
                    locationLabel = root.name.ifBlank { "Selected Folder" },
                    isAppOwnedCache = false,
                    isAppOwnedProtectedData = false,
                    onInaccessible = { skipped += 1 },
                ),
            )
        }

        analyzeRawItems(
            rawItems = rawItems,
            skippedInaccessible = skipped,
            allowedCanonicalCacheRoots = allowedCanonicalCacheRoots,
            largeFileThresholdBytes = largeFileThresholdBytes,
            hasSafFolder = userRoots.isNotEmpty(),
            safFolderLabel = userRoots.firstOrNull()?.name,
            limitationNotes = buildLimitationNotes(hasSafFolder = userRoots.isNotEmpty()),
            openInputStream = { item -> item.fileRef?.let { runCatching { FileInputStream(it) }.getOrNull() } },
            onProgress = onProgress,
        )
    }

    internal suspend fun analyzeRawItems(
        rawItems: List<RawFileItem>,
        skippedInaccessible: Int,
        allowedCanonicalCacheRoots: List<String>,
        largeFileThresholdBytes: Long,
        hasSafFolder: Boolean,
        safFolderLabel: String?,
        limitationNotes: List<String>,
        openInputStream: (RawFileItem) -> InputStream?,
        onProgress: (SmartScanProgress) -> Unit,
    ): SmartScanResult {
        val entries = mutableListOf<SmartScanEntry>()
        val filesOnly = rawItems.filter { !it.isDirectory }
        val totalFiles = filesOnly.size
        var junkRunningBytes = 0L

        // Stage 3: Detect junk files (temp, residual, disposable logs)
        currentCoroutineContext().ensureActive()
        onProgress(
            SmartScanProgress(
                stage = SmartScanStage.DETECTING_JUNK,
                progressFraction = 0.28f,
                inspectedFileCount = totalFiles,
                potentialJunkBytes = 0L,
                statusMessage = "Detecting temporary, residual, and disposable log files…",
            ),
        )
        val junkIds = mutableSetOf<String>()
        for (item in filesOnly) {
            currentCoroutineContext().ensureActive()
            val protected = isProtectedItem(item)
            if (!protected && isJunkFileName(item.name) && item.sizeBytes > 0L) {
                val safeOwnCache = item.isAppOwnedCache && isAllowedCacheFile(item, allowedCanonicalCacheRoots)
                val canDelete = safeOwnCache || (item.isSafDocument && !item.isAppOwnedProtectedData)
                val safetyTier = if (safeOwnCache) CleanupSafetyTier.SAFE_CLEANUP else CleanupSafetyTier.MANUAL_CONFIRMATION
                entries.add(
                    SmartScanEntry(
                        id = "junk:${item.id}",
                        name = item.name,
                        category = SmartScanCategory.JUNK_FILES,
                        safetyTier = safetyTier,
                        sizeBytes = item.sizeBytes,
                        locationLabel = item.locationLabel,
                        pathOrUri = item.pathOrUri,
                        reason = junkReasonFor(item.name, safeOwnCache),
                        lastModifiedMs = item.lastModifiedMs,
                        fileTypeLabel = fileExtensionLabel(item.name),
                        isSafDocument = item.isSafDocument,
                        isAppOwnedCache = safeOwnCache,
                        isProtected = false,
                        isDirectory = false,
                        canDelete = canDelete,
                    ),
                )
                junkIds.add(item.id)
                if (safetyTier == CleanupSafetyTier.SAFE_CLEANUP) {
                    junkRunningBytes += item.sizeBytes
                }
            }
        }

        // Stage 4: Accessible cache (own cache items not already listed as junk)
        currentCoroutineContext().ensureActive()
        onProgress(
            SmartScanProgress(
                stage = SmartScanStage.CHECKING_CACHE,
                progressFraction = 0.42f,
                inspectedFileCount = totalFiles,
                potentialJunkBytes = junkRunningBytes,
                statusMessage = "Calculating accessible app-owned cache…",
            ),
        )
        for (item in filesOnly) {
            currentCoroutineContext().ensureActive()
            if (item.id in junkIds) continue
            if (!item.isAppOwnedCache || item.sizeBytes <= 0L) continue
            if (isProtectedItem(item)) continue
            val safeOwnCache = isAllowedCacheFile(item, allowedCanonicalCacheRoots)
            if (!safeOwnCache) continue
            entries.add(
                SmartScanEntry(
                    id = "cache:${item.id}",
                    name = item.name,
                    category = SmartScanCategory.ACCESSIBLE_CACHE,
                    safetyTier = CleanupSafetyTier.SAFE_CLEANUP,
                    sizeBytes = item.sizeBytes,
                    locationLabel = item.locationLabel,
                    pathOrUri = item.pathOrUri,
                    reason = "Regenerable cache file owned by PhoneCareCheck.",
                    lastModifiedMs = item.lastModifiedMs,
                    fileTypeLabel = fileExtensionLabel(item.name),
                    isSafDocument = false,
                    isAppOwnedCache = true,
                    isProtected = false,
                    isDirectory = false,
                    canDelete = true,
                ),
            )
            junkRunningBytes += item.sizeBytes
        }

        // Stage 5: Duplicate candidates (size grouping first, then SHA-256 verification)
        currentCoroutineContext().ensureActive()
        onProgress(
            SmartScanProgress(
                stage = SmartScanStage.IDENTIFYING_DUPLICATES,
                progressFraction = 0.60f,
                inspectedFileCount = totalFiles,
                potentialJunkBytes = junkRunningBytes,
                statusMessage = "Verifying duplicate candidates with SHA-256 hashes…",
            ),
        )
        val duplicateCandidatesBySize = filesOnly
            .filter {
                it.sizeBytes in 1L..MAX_HASH_FILE_SIZE_BYTES &&
                    !it.isAppOwnedProtectedData &&
                    !isProtectedDbOrConfig(it.name)
            }
            .groupBy { it.sizeBytes }
            .filterValues { it.size >= 2 }

        var groupCounter = 0
        for ((_, sameSizeGroup) in duplicateCandidatesBySize) {
            currentCoroutineContext().ensureActive()
            val byHash = mutableMapOf<String, MutableList<RawFileItem>>()
            for (item in sameSizeGroup.take(MAX_FILES_PER_SIZE_GROUP)) {
                currentCoroutineContext().ensureActive()
                val hash = openInputStream(item)?.use { stream ->
                    runCatching { computeSha256(stream) }.getOrNull()
                } ?: continue
                byHash.getOrPut(hash) { mutableListOf() }.add(item)
            }
            for ((hash, matches) in byHash) {
                if (matches.size < 2) continue
                groupCounter += 1
                val groupId = "DUP-$groupCounter"
                val shortHash = hash.take(10)
                matches.forEach { item ->
                    val protected = isProtectedItem(item)
                    val canDelete = !protected && (item.isSafDocument || (item.isAppOwnedCache && isAllowedCacheFile(item, allowedCanonicalCacheRoots)))
                    entries.add(
                        SmartScanEntry(
                            id = "dup:${item.id}",
                            name = item.name,
                            category = SmartScanCategory.DUPLICATE_CANDIDATES,
                            safetyTier = if (canDelete) CleanupSafetyTier.MANUAL_CONFIRMATION else CleanupSafetyTier.INFORMATIONAL,
                            sizeBytes = item.sizeBytes,
                            locationLabel = item.locationLabel,
                            pathOrUri = item.pathOrUri,
                            reason = "$groupId · Verified SHA-256 ($shortHash…) match (${matches.size} copies). Never auto-deleted.",
                            lastModifiedMs = item.lastModifiedMs,
                            fileTypeLabel = fileExtensionLabel(item.name),
                            isSafDocument = item.isSafDocument,
                            isAppOwnedCache = item.isAppOwnedCache,
                            isProtected = protected,
                            isDirectory = false,
                            sha256Hash = hash,
                            duplicateGroupId = groupId,
                            canDelete = canDelete,
                        ),
                    )
                }
            }
        }

        // Stage 6: Large files (never classified as junk automatically)
        currentCoroutineContext().ensureActive()
        onProgress(
            SmartScanProgress(
                stage = SmartScanStage.ANALYZING_LARGE_FILES,
                progressFraction = 0.76f,
                inspectedFileCount = totalFiles,
                potentialJunkBytes = junkRunningBytes,
                statusMessage = "Identifying large storage-consuming files…",
            ),
        )
        for (item in filesOnly.filter { it.sizeBytes >= largeFileThresholdBytes }.sortedByDescending { it.sizeBytes }) {
            currentCoroutineContext().ensureActive()
            val protected = isProtectedItem(item)
            val canDelete = !protected && (item.isSafDocument || (item.isAppOwnedCache && isAllowedCacheFile(item, allowedCanonicalCacheRoots)))
            entries.add(
                SmartScanEntry(
                    id = "large:${item.id}",
                    name = item.name,
                    category = SmartScanCategory.LARGE_FILES,
                    safetyTier = if (canDelete) CleanupSafetyTier.MANUAL_CONFIRMATION else CleanupSafetyTier.INFORMATIONAL,
                    sizeBytes = item.sizeBytes,
                    locationLabel = item.locationLabel,
                    pathOrUri = item.pathOrUri,
                    reason = "Large ${fileExtensionLabel(item.name)} file. Inspect before deciding to remove.",
                    lastModifiedMs = item.lastModifiedMs,
                    fileTypeLabel = fileExtensionLabel(item.name),
                    isSafDocument = item.isSafDocument,
                    isAppOwnedCache = item.isAppOwnedCache,
                    isProtected = protected,
                    isDirectory = false,
                    canDelete = canDelete,
                ),
            )
        }

        // Stage 7: APK packages & empty directories
        currentCoroutineContext().ensureActive()
        onProgress(
            SmartScanProgress(
                stage = SmartScanStage.CHECKING_APKS,
                progressFraction = 0.88f,
                inspectedFileCount = totalFiles,
                potentialJunkBytes = junkRunningBytes,
                statusMessage = "Checking accessible APK packages and empty directories…",
            ),
        )
        for (item in filesOnly.filter { it.name.lowercase(Locale.ROOT).endsWith(".apk") }) {
            currentCoroutineContext().ensureActive()
            val protected = isProtectedItem(item)
            val canDelete = !protected && (item.isSafDocument || (item.isAppOwnedCache && isAllowedCacheFile(item, allowedCanonicalCacheRoots)))
            entries.add(
                SmartScanEntry(
                    id = "apk:${item.id}",
                    name = item.name,
                    category = SmartScanCategory.APK_FILES,
                    safetyTier = if (canDelete) CleanupSafetyTier.MANUAL_CONFIRMATION else CleanupSafetyTier.INFORMATIONAL,
                    sizeBytes = item.sizeBytes,
                    locationLabel = item.locationLabel,
                    pathOrUri = item.pathOrUri,
                    reason = "Android installation package (.apk). Confirm manually before deleting.",
                    lastModifiedMs = item.lastModifiedMs,
                    fileTypeLabel = "APK",
                    isSafDocument = item.isSafDocument,
                    isAppOwnedCache = item.isAppOwnedCache,
                    isProtected = protected,
                    isDirectory = false,
                    canDelete = canDelete,
                ),
            )
        }

        for (dir in rawItems.filter { it.isDirectory && it.isEmptyDirectory }) {
            currentCoroutineContext().ensureActive()
            if (isProtectedItem(dir)) continue
            val canDelete = dir.isSafDocument || (dir.isAppOwnedCache && isAllowedCacheFile(dir, allowedCanonicalCacheRoots))
            if (!canDelete) continue
            entries.add(
                SmartScanEntry(
                    id = "empty:${dir.id}",
                    name = dir.name,
                    category = SmartScanCategory.EMPTY_DIRECTORIES,
                    safetyTier = CleanupSafetyTier.MANUAL_CONFIRMATION,
                    sizeBytes = 0L,
                    locationLabel = dir.locationLabel,
                    pathOrUri = dir.pathOrUri,
                    reason = "Accessible directory contains no files or subdirectories.",
                    lastModifiedMs = dir.lastModifiedMs,
                    fileTypeLabel = "Folder",
                    isSafDocument = dir.isSafDocument,
                    isAppOwnedCache = dir.isAppOwnedCache,
                    isProtected = false,
                    isDirectory = true,
                    canDelete = true,
                ),
            )
        }

        // Stage 8: Totals & summaries
        currentCoroutineContext().ensureActive()
        val summaries = SmartScanCategory.entries.map { category ->
            val catItems = entries.filter { it.category == category }
            SmartScanCategorySummary(
                category = category,
                itemCount = catItems.size,
                totalSizeBytes = catItems.sumOf { it.sizeBytes },
                removableCount = catItems.count { it.canDelete },
                safeCleanupBytes = catItems
                    .filter { it.canDelete && it.safetyTier == CleanupSafetyTier.SAFE_CLEANUP }
                    .sumOf { it.sizeBytes },
            )
        }
        val safeCleanupBytes = entries
            .filter { it.canDelete && it.safetyTier == CleanupSafetyTier.SAFE_CLEANUP }
            .distinctBy { it.pathOrUri }
            .sumOf { it.sizeBytes }
        val totalFoundBytes = entries
            .distinctBy { it.pathOrUri }
            .sumOf { it.sizeBytes }

        onProgress(
            SmartScanProgress(
                stage = SmartScanStage.CALCULATING_TOTALS,
                progressFraction = 1f,
                inspectedFileCount = totalFiles,
                potentialJunkBytes = safeCleanupBytes,
                statusMessage = "Analysis complete — $totalFiles file(s) inspected.",
            ),
        )

        return SmartScanResult(
            entries = entries,
            categorySummaries = summaries,
            inspectedFileCount = totalFiles,
            skippedInaccessibleCount = skippedInaccessible,
            potentialSafeBytes = safeCleanupBytes,
            totalFoundBytes = totalFoundBytes,
            safFolderLabel = safFolderLabel,
            hasSafFolder = hasSafFolder,
            limitationNotes = limitationNotes,
            scanTimestampMs = System.currentTimeMillis(),
            wasCancelled = false,
        )
    }

    /**
     * Deletes ONLY explicitly selected entries after rechecking existence, safety eligibility,
     * and canonical path containment (for app-owned cache files).
     */
    suspend fun deleteSelectedEntries(
        context: Context,
        selectedEntries: List<SmartScanEntry>,
    ): SmartCleanupResult = withContext(Dispatchers.IO) {
        val allowedRoots = listOfNotNull(context.cacheDir, context.externalCacheDir)
            .mapNotNull { runCatching { it.canonicalPath }.getOrNull() }
        deleteSelectedEntriesInternal(
            selectedEntries = selectedEntries,
            allowedCanonicalCacheRoots = allowedRoots,
            deleteSafUri = { uriString ->
                val uri = Uri.parse(uriString)
                DocumentsContract.deleteDocument(context.contentResolver, uri)
            },
        )
    }

    internal fun deleteSelectedEntriesInternal(
        selectedEntries: List<SmartScanEntry>,
        allowedCanonicalCacheRoots: List<String>,
        deleteSafUri: (String) -> Boolean = { false },
    ): SmartCleanupResult {
        val uniqueEntries = selectedEntries.distinctBy { it.pathOrUri }
        var deletedCount = 0
        var failedCount = 0
        var freedBytes = 0L
        val failures = mutableListOf<String>()

        for (entry in uniqueEntries) {
            if (!entry.canDelete || entry.isProtected) {
                failedCount += 1
                failures.add("${entry.name}: Protected or non-removable item.")
                continue
            }
            if (isProtectedDbOrConfig(entry.name)) {
                failedCount += 1
                failures.add("${entry.name}: Protected database or config file.")
                continue
            }
            if (entry.isSafDocument) {
                val ok = runCatching { deleteSafUri(entry.pathOrUri) }.getOrElse { false }
                if (ok) {
                    deletedCount += 1
                    freedBytes += entry.sizeBytes
                } else {
                    failedCount += 1
                    failures.add("${entry.name}: Folder permission revoked or file unavailable.")
                }
            } else {
                if (!SafeJunkScanner.isPathAllowedForDeletion(entry.pathOrUri, allowedCanonicalCacheRoots)) {
                    failedCount += 1
                    failures.add("${entry.name}: Outside permitted app-owned cache directory.")
                    continue
                }
                val file = File(entry.pathOrUri)
                if (!file.exists()) {
                    failedCount += 1
                    failures.add("${entry.name}: File no longer exists.")
                    continue
                }
                if (entry.isDirectory && file.listFiles()?.isNotEmpty() == true) {
                    failedCount += 1
                    failures.add("${entry.name}: Directory is no longer empty.")
                    continue
                }
                val actualSize = if (file.isFile) file.length() else 0L
                val deleted = runCatching {
                    if (entry.isDirectory) file.delete() else file.delete()
                }.getOrDefault(false)
                if (deleted) {
                    deletedCount += 1
                    freedBytes += actualSize
                } else {
                    failedCount += 1
                    failures.add("${entry.name}: Could not delete (in use or denied).")
                }
            }
        }

        return SmartCleanupResult(
            deletedCount = deletedCount,
            failedCount = failedCount,
            freedBytes = freedBytes,
            failureReasons = failures.take(6),
            timestampMs = System.currentTimeMillis(),
        )
    }

    private suspend fun collectDirectoryTree(
        root: File,
        locationLabel: String,
        isAppOwnedCache: Boolean,
        isAppOwnedProtectedData: Boolean,
        onInaccessible: () -> Unit,
    ): List<RawFileItem> {
        val result = mutableListOf<RawFileItem>()
        if (!root.exists() || !root.canRead()) {
            onInaccessible()
            return result
        }
        val stack = ArrayDeque<Pair<File, Int>>()
        stack.add(root to 0)
        var inspectedCount = 0

        while (stack.isNotEmpty() && inspectedCount < MAX_SCANNED_ITEMS) {
            currentCoroutineContext().ensureActive()
            val (dir, depth) = stack.removeLast()
            val children = try {
                dir.listFiles()
            } catch (_: SecurityException) {
                onInaccessible()
                continue
            }
            if (children == null) {
                onInaccessible()
                continue
            }
            if (dir != root && children.isEmpty()) {
                result.add(
                    RawFileItem(
                        id = dir.absolutePath,
                        name = dir.name,
                        pathOrUri = dir.absolutePath,
                        locationLabel = locationLabel,
                        sizeBytes = 0L,
                        lastModifiedMs = dir.lastModified(),
                        isDirectory = true,
                        isEmptyDirectory = true,
                        isAppOwnedCache = isAppOwnedCache,
                        isAppOwnedProtectedData = isAppOwnedProtectedData,
                        isSafDocument = false,
                        isChildOfCacheRoot = isAppOwnedCache,
                        fileRef = dir,
                    ),
                )
                continue
            }
            for (child in children) {
                currentCoroutineContext().ensureActive()
                if (inspectedCount >= MAX_SCANNED_ITEMS) break
                inspectedCount += 1
                if (child.isDirectory) {
                    if (depth < MAX_SCAN_DEPTH) {
                        stack.add(child to (depth + 1))
                    }
                } else if (child.isFile) {
                    result.add(
                        RawFileItem(
                            id = child.absolutePath,
                            name = child.name,
                            pathOrUri = child.absolutePath,
                            locationLabel = locationLabel,
                            sizeBytes = child.length().coerceAtLeast(0L),
                            lastModifiedMs = child.lastModified(),
                            isDirectory = false,
                            isEmptyDirectory = false,
                            isAppOwnedCache = isAppOwnedCache,
                            isAppOwnedProtectedData = isAppOwnedProtectedData,
                            isSafDocument = false,
                            isChildOfCacheRoot = isAppOwnedCache,
                            fileRef = child,
                        ),
                    )
                }
            }
        }
        return result
    }

    private suspend fun collectSafTree(
        context: Context,
        treeUri: Uri,
        locationLabel: String,
        onInaccessible: () -> Unit,
    ): List<RawFileItem> {
        val result = mutableListOf<RawFileItem>()
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: run {
            onInaccessible()
            return result
        }
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        val stack = ArrayDeque<Pair<String, Int>>()
        stack.add(rootDocId to 0)
        var inspectedCount = 0

        while (stack.isNotEmpty() && inspectedCount < MAX_SCANNED_ITEMS) {
            currentCoroutineContext().ensureActive()
            val (docId, depth) = stack.removeLast()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            var childCount = 0
            try {
                context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val sizeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
                    val modIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                    while (cursor.moveToNext() && inspectedCount < MAX_SCANNED_ITEMS) {
                        currentCoroutineContext().ensureActive()
                        childCount += 1
                        inspectedCount += 1
                        val childId = cursor.getString(idIdx) ?: continue
                        val name = cursor.getString(nameIdx).orEmpty().ifBlank { "Unnamed" }
                        val mime = cursor.getString(mimeIdx).orEmpty()
                        val size = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                        val modified = cursor.getLong(modIdx).coerceAtLeast(0L)
                        val childDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)

                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            if (depth < MAX_SCAN_DEPTH) {
                                // Check whether this folder has children before adding as empty
                                val isEmpty = isSafDirectoryEmpty(context, treeUri, childId)
                                if (isEmpty) {
                                    result.add(
                                        RawFileItem(
                                            id = childDocUri.toString(),
                                            name = name,
                                            pathOrUri = childDocUri.toString(),
                                            locationLabel = locationLabel,
                                            sizeBytes = 0L,
                                            lastModifiedMs = modified,
                                            isDirectory = true,
                                            isEmptyDirectory = true,
                                            isAppOwnedCache = false,
                                            isAppOwnedProtectedData = false,
                                            isSafDocument = true,
                                            isChildOfCacheRoot = false,
                                            uriRef = childDocUri,
                                        ),
                                    )
                                } else {
                                    stack.add(childId to (depth + 1))
                                }
                            }
                        } else {
                            result.add(
                                RawFileItem(
                                    id = childDocUri.toString(),
                                    name = name,
                                    pathOrUri = childDocUri.toString(),
                                    locationLabel = locationLabel,
                                    sizeBytes = size,
                                    lastModifiedMs = modified,
                                    isDirectory = false,
                                    isEmptyDirectory = false,
                                    isAppOwnedCache = false,
                                    isAppOwnedProtectedData = false,
                                    isSafDocument = true,
                                    isChildOfCacheRoot = false,
                                    uriRef = childDocUri,
                                ),
                            )
                        }
                    }
                } ?: onInaccessible()
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                onInaccessible()
            }
        }
        return result
    }

    private fun isSafDirectoryEmpty(context: Context, treeUri: Uri, docId: String): Boolean {
        return runCatching {
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            context.contentResolver.query(
                childrenUri,
                arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID),
                null,
                null,
                null,
            )?.use { cursor -> !cursor.moveToFirst() } ?: false
        }.getOrDefault(false)
    }

    private fun isSafTreeReadable(context: Context, treeUri: Uri): Boolean {
        return runCatching {
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootDocId)
            context.contentResolver.query(
                childrenUri,
                arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID),
                null,
                null,
                null,
            )?.use { true } ?: false
        }.getOrDefault(false)
    }

    private fun isAllowedCacheFile(item: RawFileItem, allowedCanonicalCacheRoots: List<String>): Boolean {
        if (!item.isChildOfCacheRoot || allowedCanonicalCacheRoots.isEmpty()) return false
        return SafeJunkScanner.isPathAllowedForDeletion(item.pathOrUri, allowedCanonicalCacheRoots)
    }

    private fun isProtectedItem(item: RawFileItem): Boolean {
        if (item.isAppOwnedProtectedData) return true
        val lowerName = item.name.lowercase(Locale.ROOT)
        val decodedLowerPath = runCatching { Uri.decode(item.pathOrUri) }.getOrDefault(item.pathOrUri).lowercase(Locale.ROOT)
        if (isProtectedDbOrConfig(lowerName)) return true
        if (item.isDirectory && lowerName in PROTECTED_DIRECTORY_NAMES) return true
        if (PROTECTED_PATH_SEGMENTS.any { seg -> seg in decodedLowerPath }) return true
        return false
    }

    private fun buildLimitationNotes(hasSafFolder: Boolean): List<String> {
        val notes = mutableListOf(
            "Non-root Scoped Storage blocks access to other apps' private cache (/Android/data and /Android/obb).",
            "Deleted items via Android File/SAF APIs are permanently removed and cannot be undone.",
        )
        if (!hasSafFolder) {
            notes.add("No shared folder granted yet — scanning PhoneCareCheck's own accessible directories. Use \"Add Folder\" (SAF) to scan a folder you choose.")
        }
        return notes
    }

    companion object {
        const val DEFAULT_LARGE_FILE_THRESHOLD_BYTES = 25L * 1024L * 1024L // 25 MB
        const val MAX_HASH_FILE_SIZE_BYTES = 100L * 1024L * 1024L          // 100 MB cap for battery safety
        const val MAX_SCANNED_ITEMS = 2_000
        const val MAX_SCAN_DEPTH = 6
        const val MAX_FILES_PER_SIZE_GROUP = 25

        private val PROTECTED_DIRECTORY_NAMES = setOf(
            "dcim", "pictures", "movies", "music", "documents", "download", "downloads",
            "whatsapp", "telegram", "signal", "viber", "databases", "shared_prefs",
            "backup", "backups", "android", "obb", "data", "files",
        )

        private val PROTECTED_PATH_SEGMENTS = listOf(
            "/whatsapp/", "/telegram/", "/signal/", "/databases/", "/shared_prefs/",
            "/backups/", "/backup/",
        )

        private val JUNK_EXTENSIONS = setOf(
            ".tmp", ".temp", ".old", ".part", ".crdownload", ".log", ".cache",
        )

        private val PROTECTED_DATA_EXTENSIONS = setOf(
            ".db", ".db-wal", ".db-shm", ".sqlite", ".sqlite3", ".preferences_pb",
            ".crypt12", ".crypt14", ".crypt15", ".ab", ".keystore", ".bak",
        )

        fun isJunkFileName(name: String): Boolean {
            val lower = name.lowercase(Locale.ROOT)
            if (isProtectedDbOrConfig(lower)) return false
            return lower.startsWith("pcc_bench_") ||
                lower.endsWith("~") ||
                JUNK_EXTENSIONS.any { lower.endsWith(it) }
        }

        fun isProtectedDbOrConfig(name: String): Boolean {
            val lower = name.lowercase(Locale.ROOT)
            return PROTECTED_DATA_EXTENSIONS.any { lower.endsWith(it) } ||
                SafeJunkScanner.isProtectedName(lower)
        }

        fun computeSha256(input: InputStream): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        private fun junkReasonFor(name: String, isOwnCache: Boolean): String {
            val lower = name.lowercase(Locale.ROOT)
            return when {
                lower.startsWith("pcc_bench_") -> "Leftover temporary benchmark file created by PhoneCareCheck."
                lower.endsWith(".log") -> "Disposable temporary log file."
                lower.endsWith(".part") || lower.endsWith(".crdownload") -> "Incomplete temporary download artifact."
                lower.endsWith(".tmp") || lower.endsWith(".temp") || lower.endsWith("~") ->
                    if (isOwnCache) "Temporary file in PhoneCareCheck cache." else "Temporary file in user-granted folder (confirm before deleting)."
                else -> "Residual temporary artifact."
            }
        }

        private fun fileExtensionLabel(name: String): String {
            val ext = name.substringAfterLast('.', "").uppercase(Locale.ROOT)
            return if (ext.isNotBlank() && ext.length <= 6) ext else "FILE"
        }
    }
}
