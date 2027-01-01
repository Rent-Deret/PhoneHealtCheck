package com.example.domain.model

enum class SmartScanStage(val stepNumber: Int, val label: String) {
    INITIALIZING(1, "Initializing scanner"),
    ANALYZING_STORAGE(2, "Analyzing accessible storage"),
    DETECTING_JUNK(3, "Detecting junk files"),
    CHECKING_CACHE(4, "Checking cache"),
    IDENTIFYING_DUPLICATES(5, "Identifying duplicate candidates"),
    ANALYZING_LARGE_FILES(6, "Analyzing large files"),
    CHECKING_APKS(7, "Checking APK packages"),
    CALCULATING_TOTALS(8, "Calculating potential recoverable storage"),
}

enum class CleanupSafetyTier(val label: String) {
    SAFE_CLEANUP("Safe Cleanup"),
    MANUAL_CONFIRMATION("Manual Review"),
    INFORMATIONAL("Info Only"),
}

enum class SmartScanCategory(
    val title: String,
    val description: String,
    val defaultSafetyTier: CleanupSafetyTier,
) {
    JUNK_FILES(
        title = "Junk Files",
        description = "Temporary files, residual artifacts, and disposable logs in accessible storage.",
        defaultSafetyTier = CleanupSafetyTier.SAFE_CLEANUP,
    ),
    ACCESSIBLE_CACHE(
        title = "Accessible Cache",
        description = "App-owned cache files. Third-party private caches cannot be accessed without root.",
        defaultSafetyTier = CleanupSafetyTier.SAFE_CLEANUP,
    ),
    DUPLICATE_CANDIDATES(
        title = "Duplicate Candidates",
        description = "Identical files grouped by size and verified with SHA-256 content hashes.",
        defaultSafetyTier = CleanupSafetyTier.MANUAL_CONFIRMATION,
    ),
    LARGE_FILES(
        title = "Large Files",
        description = "Large files occupying significant space. Never classified as junk automatically.",
        defaultSafetyTier = CleanupSafetyTier.MANUAL_CONFIRMATION,
    ),
    APK_FILES(
        title = "APK Files",
        description = "Accessible Android installation packages (.apk). Review before removing.",
        defaultSafetyTier = CleanupSafetyTier.MANUAL_CONFIRMATION,
    ),
    EMPTY_DIRECTORIES(
        title = "Empty Directories",
        description = "Accessible directories containing no files or subdirectories.",
        defaultSafetyTier = CleanupSafetyTier.MANUAL_CONFIRMATION,
    ),
}

data class SmartScanEntry(
    val id: String,
    val name: String,
    val category: SmartScanCategory,
    val safetyTier: CleanupSafetyTier,
    val sizeBytes: Long,
    val locationLabel: String,
    val pathOrUri: String,
    val reason: String,
    val lastModifiedMs: Long = 0L,
    val fileTypeLabel: String = "",
    val isSafDocument: Boolean = false,
    val isAppOwnedCache: Boolean = false,
    val isProtected: Boolean = false,
    val isDirectory: Boolean = false,
    val sha256Hash: String? = null,
    val duplicateGroupId: String? = null,
    val canDelete: Boolean = false,
)

data class SmartScanCategorySummary(
    val category: SmartScanCategory,
    val itemCount: Int,
    val totalSizeBytes: Long,
    val removableCount: Int,
    val safeCleanupBytes: Long,
)

data class SmartScanResult(
    val entries: List<SmartScanEntry> = emptyList(),
    val categorySummaries: List<SmartScanCategorySummary> = emptyList(),
    val inspectedFileCount: Int = 0,
    val skippedInaccessibleCount: Int = 0,
    val potentialSafeBytes: Long = 0L,
    val totalFoundBytes: Long = 0L,
    val safFolderLabel: String? = null,
    val hasSafFolder: Boolean = false,
    val limitationNotes: List<String> = emptyList(),
    val scanTimestampMs: Long = System.currentTimeMillis(),
    val wasCancelled: Boolean = false,
)

data class SmartCleanupResult(
    val deletedCount: Int = 0,
    val failedCount: Int = 0,
    val freedBytes: Long = 0L,
    val failureReasons: List<String> = emptyList(),
    val timestampMs: Long = System.currentTimeMillis(),
)

data class SmartCleanerUiState(
    val isScanning: Boolean = false,
    val stage: SmartScanStage = SmartScanStage.INITIALIZING,
    val progressFraction: Float = 0f,
    val inspectedFileCount: Int = 0,
    val potentialJunkBytes: Long = 0L,
    val statusMessage: String = "Ready to analyze accessible storage.",
    val selectedIds: Set<String> = emptySet(),
    val safTreeUri: String? = null,
    val safFolderLabel: String? = null,
    val result: SmartScanResult? = null,
    val showCleanupPreview: Boolean = false,
    val isDeleting: Boolean = false,
    val lastCleanupResult: SmartCleanupResult? = null,
    val errorMessage: String? = null,
)
