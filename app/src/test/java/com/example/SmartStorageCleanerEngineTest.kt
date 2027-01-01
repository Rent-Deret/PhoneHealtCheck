package com.example

import com.example.domain.model.CleanupSafetyTier
import com.example.domain.model.SmartScanCategory
import com.example.domain.model.SmartScanEntry
import com.example.domain.model.SmartScanStage
import com.example.hardware.SmartStorageCleanerEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SmartStorageCleanerEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun scanDirectories_detectsJunkCacheDuplicatesLargeApkAndEmptyDirsWithRealSha256(): Unit = runBlocking {
        val cacheRoot = tempFolder.newFolder("app_cache")
        val userRoot = tempFolder.newFolder("user_saf")

        // Junk + cache inside app cache
        File(cacheRoot, "pcc_bench_1.tmp").writeBytes(ByteArray(256) { 1 })
        File(cacheRoot, "debug.log").writeBytes(ByteArray(128) { 2 })
        File(cacheRoot, "thumb.bin").writeBytes(ByteArray(512) { 3 })

        // Duplicate pair (identical bytes, different names) -> MUST be grouped
        val dupBytes = ByteArray(1024) { 42 }
        File(userRoot, "copy_a.dat").writeBytes(dupBytes)
        File(userRoot, "copy_b.dat").writeBytes(dupBytes)

        // Same name in subfolder, different bytes -> MUST NOT be grouped as duplicate
        val subDir = File(userRoot, "sub").apply { mkdirs() }
        File(userRoot, "notes.txt").writeText("hello world 123")
        File(subDir, "notes.txt").writeText("different data!")

        // Large file (threshold lowered for unit test speed)
        File(userRoot, "archive_video.mp4").writeBytes(ByteArray(4096) { 7 })

        // APK package
        File(userRoot, "installer_v2.apk").writeBytes(ByteArray(2048) { 9 })

        // Protected backup, DB, and personal media folder -> NEVER classified as junk
        File(userRoot, "important.bak").writeBytes(ByteArray(512) { 5 })
        File(userRoot, "phonecarecheck.db").writeBytes(ByteArray(512) { 6 })
        val whatsappDir = File(userRoot, "WhatsApp").apply { mkdirs() }
        File(whatsappDir, "temp.tmp").writeBytes(ByteArray(300) { 8 })

        // Truly empty directory inside app cache vs non-empty directory
        File(cacheRoot, "empty_sub").mkdirs()

        val observedStages = mutableListOf<SmartScanStage>()
        val engine = SmartStorageCleanerEngine()
        val result = engine.scanDirectories(
            cacheRoots = listOf(cacheRoot),
            userRoots = listOf(userRoot),
            largeFileThresholdBytes = 3072L,
            onProgress = { progress ->
                if (observedStages.lastOrNull() != progress.stage) {
                    observedStages.add(progress.stage)
                }
            },
        )

        // Exact 8-stage progression
        assertEquals(SmartScanStage.entries, observedStages)

        // Junk files detected (excludes .bak, .db, WhatsApp/temp.tmp)
        val junkNames = result.entries.filter { it.category == SmartScanCategory.JUNK_FILES }.map { it.name }.toSet()
        assertTrue("pcc_bench_1.tmp" in junkNames)
        assertTrue("debug.log" in junkNames)
        assertFalse("important.bak" in junkNames)
        assertFalse("phonecarecheck.db" in junkNames)
        assertFalse("temp.tmp" in junkNames)

        // Accessible cache includes non-junk own cache item
        val cacheItems = result.entries.filter { it.category == SmartScanCategory.ACCESSIBLE_CACHE }
        assertTrue(cacheItems.any { it.name == "thumb.bin" && it.safetyTier == CleanupSafetyTier.SAFE_CLEANUP })

        // Duplicates verified strictly by SHA-256
        val dupNames = result.entries.filter { it.category == SmartScanCategory.DUPLICATE_CANDIDATES }.map { it.name }.toSet()
        assertEquals(setOf("copy_a.dat", "copy_b.dat"), dupNames)
        assertFalse("notes.txt" in dupNames)
        assertTrue(result.entries.filter { it.category == SmartScanCategory.DUPLICATE_CANDIDATES }.all { !it.sha256Hash.isNullOrBlank() })

        // Large file flagged as MANUAL_CONFIRMATION / INFORMATIONAL (never SAFE_CLEANUP)
        val large = result.entries.filter { it.category == SmartScanCategory.LARGE_FILES }
        assertTrue(large.any { it.name == "archive_video.mp4" })
        assertTrue(large.none { it.safetyTier == CleanupSafetyTier.SAFE_CLEANUP })

        // APK detected
        assertTrue(result.entries.filter { it.category == SmartScanCategory.APK_FILES }.any { it.name == "installer_v2.apk" })

        // Empty directory detected inside cacheRoot (protected WhatsApp dir is never listed)
        val empties = result.entries.filter { it.category == SmartScanCategory.EMPTY_DIRECTORIES }.map { it.name }
        assertTrue("empty_sub" in empties)
    }

    @Test
    fun deleteSelectedEntriesInternal_deletesOnlyAllowedCacheFilesAndReportsFailures() {
        val cacheRoot = tempFolder.newFolder("safe_cache")
        val outsideRoot = tempFolder.newFolder("outside")
        val safeFile = File(cacheRoot, "stale.tmp").apply { writeBytes(ByteArray(500) { 1 }) }
        val missingFile = File(cacheRoot, "already_gone.tmp")
        val outsideFile = File(outsideRoot, "personal.jpg").apply { writeBytes(ByteArray(500) { 2 }) }
        val dbFile = File(cacheRoot, "phonecarecheck.db").apply { writeBytes(ByteArray(500) { 3 }) }

        val entries = listOf(
            SmartScanEntry(
                id = "1",
                name = safeFile.name,
                category = SmartScanCategory.JUNK_FILES,
                safetyTier = CleanupSafetyTier.SAFE_CLEANUP,
                sizeBytes = 500L,
                locationLabel = "App Cache",
                pathOrUri = safeFile.absolutePath,
                reason = "temp",
                isAppOwnedCache = true,
                canDelete = true,
            ),
            SmartScanEntry(
                id = "2",
                name = missingFile.name,
                category = SmartScanCategory.JUNK_FILES,
                safetyTier = CleanupSafetyTier.SAFE_CLEANUP,
                sizeBytes = 100L,
                locationLabel = "App Cache",
                pathOrUri = missingFile.absolutePath,
                reason = "temp",
                isAppOwnedCache = true,
                canDelete = true,
            ),
            SmartScanEntry(
                id = "3",
                name = outsideFile.name,
                category = SmartScanCategory.LARGE_FILES,
                safetyTier = CleanupSafetyTier.MANUAL_CONFIRMATION,
                sizeBytes = 500L,
                locationLabel = "Outside",
                pathOrUri = outsideFile.absolutePath,
                reason = "outside",
                isAppOwnedCache = false,
                canDelete = true,
            ),
            SmartScanEntry(
                id = "4",
                name = dbFile.name,
                category = SmartScanCategory.JUNK_FILES,
                safetyTier = CleanupSafetyTier.SAFE_CLEANUP,
                sizeBytes = 500L,
                locationLabel = "App Cache",
                pathOrUri = dbFile.absolutePath,
                reason = "db",
                isAppOwnedCache = true,
                canDelete = true,
            ),
        )

        val engine = SmartStorageCleanerEngine()
        val outcome = engine.deleteSelectedEntriesInternal(
            selectedEntries = entries,
            allowedCanonicalCacheRoots = listOf(cacheRoot.canonicalPath),
        )

        assertEquals(1, outcome.deletedCount)
        assertEquals(500L, outcome.freedBytes)
        assertEquals(3, outcome.failedCount)
        assertFalse(safeFile.exists())
        assertTrue(outsideFile.exists())
        assertTrue(dbFile.exists())
    }

    @Test
    fun isJunkFileName_protectsDatabasesConfigsAndBackups() {
        assertTrue(SmartStorageCleanerEngine.isJunkFileName("pcc_bench_99.tmp"))
        assertTrue(SmartStorageCleanerEngine.isJunkFileName("session.log"))
        assertTrue(SmartStorageCleanerEngine.isJunkFileName("download.crdownload"))
        assertFalse(SmartStorageCleanerEngine.isJunkFileName("backup.bak"))
        assertFalse(SmartStorageCleanerEngine.isJunkFileName("photo.jpg"))
        assertFalse(SmartStorageCleanerEngine.isJunkFileName("app.db"))
        assertFalse(SmartStorageCleanerEngine.isJunkFileName("msgstore.db.crypt14"))
    }

    @Test
    fun scanDirectories_respectsSafDeletionFailureWhenRevoked() {
        val safEntry = SmartScanEntry(
            id = "saf:1",
            name = "old.tmp",
            category = SmartScanCategory.JUNK_FILES,
            safetyTier = CleanupSafetyTier.MANUAL_CONFIRMATION,
            sizeBytes = 200L,
            locationLabel = "SAF Folder",
            pathOrUri = "content://com.android.externalstorage.documents/tree/primary%3ATest/document/primary%3ATest%2Fold.tmp",
            reason = "temp",
            isSafDocument = true,
            canDelete = true,
        )
        val engine = SmartStorageCleanerEngine()
        val outcome = engine.deleteSelectedEntriesInternal(
            selectedEntries = listOf(safEntry),
            allowedCanonicalCacheRoots = emptyList(),
            deleteSafUri = { false },
        )
        assertEquals(0, outcome.deletedCount)
        assertEquals(1, outcome.failedCount)
        assertTrue(outcome.failureReasons.first().contains("revoked"))
    }

    @Test(expected = CancellationException::class)
    fun scanDirectories_propagatesCoroutineCancellation(): Unit = runBlocking {
        val cacheRoot = tempFolder.newFolder("cancel_cache")
        File(cacheRoot, "a.tmp").writeBytes(ByteArray(128))
        val engine = SmartStorageCleanerEngine()
        engine.scanDirectories(
            cacheRoots = listOf(cacheRoot),
            onProgress = { progress ->
                if (progress.stage == SmartScanStage.DETECTING_JUNK) {
                    throw CancellationException("User cancelled")
                }
            },
        )
    }
}
