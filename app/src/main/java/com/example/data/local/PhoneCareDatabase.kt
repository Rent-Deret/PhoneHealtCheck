package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        DiagnosticReportEntity::class,
        BatteryHistoryEntity::class,
        ThermalHistoryEntity::class,
        BatterySectorObservationEntity::class,
        BatterySectorScanEntity::class,
        BatterySurfaceScanEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class PhoneCareDatabase : RoomDatabase() {
    abstract fun diagnosticDao(): DiagnosticDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `battery_sector_observations` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `sessionId` INTEGER NOT NULL,
                        `sectorNumber` INTEGER NOT NULL,
                        `timestampMs` INTEGER NOT NULL,
                        `percentage` INTEGER NOT NULL,
                        `voltageMv` INTEGER,
                        `currentMa` INTEGER,
                        `currentAvgMa` INTEGER,
                        `temperatureC` REAL,
                        `chargeCounterMah` INTEGER,
                        `isCharging` INTEGER NOT NULL,
                        `statusLabel` TEXT NOT NULL,
                        `plugTypeLabel` TEXT NOT NULL,
                        `osHealthLabel` TEXT NOT NULL,
                        `cycleCount` INTEGER
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `battery_sector_scans` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `modeName` TEXT NOT NULL,
                        `startedAtMs` INTEGER NOT NULL,
                        `endedAtMs` INTEGER NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `completedSectors` INTEGER NOT NULL,
                        `warningSectors` INTEGER NOT NULL,
                        `anomalySectors` INTEGER NOT NULL,
                        `totalObservations` INTEGER NOT NULL,
                        `summary` TEXT NOT NULL,
                        `sectorsJson` TEXT NOT NULL,
                        `supplementJson` TEXT NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `battery_surface_scans` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `modeName` TEXT NOT NULL,
                        `gridCols` INTEGER NOT NULL,
                        `gridRows` INTEGER NOT NULL,
                        `currentBlockIndex` INTEGER NOT NULL,
                        `runStateName` TEXT NOT NULL,
                        `startedAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        `elapsedMs` INTEGER NOT NULL,
                        `totalObservations` INTEGER NOT NULL,
                        `blocksJson` TEXT NOT NULL,
                        `summary` TEXT NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `battery_history` ADD COLUMN `chargeCounterMah` INTEGER")
                db.execSQL("ALTER TABLE `battery_history` ADD COLUMN `sourceName` TEXT NOT NULL DEFAULT 'MEASURED'")
                db.execSQL("ALTER TABLE `battery_history` ADD COLUMN `confidenceName` TEXT NOT NULL DEFAULT 'MEDIUM'")
                db.execSQL("ALTER TABLE `battery_history` ADD COLUMN `anomaliesSummary` TEXT NOT NULL DEFAULT ''")
            }
        }

        @Volatile
        private var instance: PhoneCareDatabase? = null

        fun getInstance(context: Context): PhoneCareDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    PhoneCareDatabase::class.java,
                    "phonecarecheck.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
