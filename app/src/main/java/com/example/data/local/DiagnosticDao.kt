package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DiagnosticDao {
    @Query("SELECT * FROM diagnostic_reports ORDER BY timestampMs DESC LIMIT 100")
    fun observeReports(): Flow<List<DiagnosticReportEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReport(report: DiagnosticReportEntity): Long

    @Query("DELETE FROM diagnostic_reports WHERE id = :id")
    suspend fun deleteReportById(id: Long)

    @Query("DELETE FROM diagnostic_reports")
    suspend fun clearReports()

    @Query("SELECT * FROM battery_history ORDER BY timestampMs DESC LIMIT 180")
    fun observeBatteryHistory(): Flow<List<BatteryHistoryEntity>>

    @Query("SELECT * FROM battery_history ORDER BY timestampMs DESC LIMIT 1")
    suspend fun getLatestBatterySample(): BatteryHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBatterySample(sample: BatteryHistoryEntity)

    @Query("DELETE FROM battery_history WHERE id NOT IN (SELECT id FROM battery_history ORDER BY timestampMs DESC LIMIT 360)")
    suspend fun trimBatteryHistory()

    @Query("DELETE FROM battery_history")
    suspend fun clearBatteryHistory()

    @Query("SELECT * FROM thermal_history ORDER BY timestampMs DESC LIMIT 180")
    fun observeThermalHistory(): Flow<List<ThermalHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertThermalSample(sample: ThermalHistoryEntity)

    @Query("DELETE FROM thermal_history WHERE id NOT IN (SELECT id FROM thermal_history ORDER BY timestampMs DESC LIMIT 360)")
    suspend fun trimThermalHistory()

    @Query("DELETE FROM thermal_history")
    suspend fun clearThermalHistory()

    @Query("SELECT * FROM battery_sector_observations ORDER BY timestampMs DESC LIMIT 1200")
    fun observeSectorObservations(): Flow<List<BatterySectorObservationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSectorObservation(observation: BatterySectorObservationEntity): Long

    @Query("DELETE FROM battery_sector_observations WHERE id NOT IN (SELECT id FROM battery_sector_observations ORDER BY timestampMs DESC LIMIT 2000)")
    suspend fun trimSectorObservations()

    @Query("DELETE FROM battery_sector_observations")
    suspend fun clearSectorObservations()

    @Query("SELECT * FROM battery_sector_scans ORDER BY endedAtMs DESC LIMIT 50")
    fun observeSectorScans(): Flow<List<BatterySectorScanEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSectorScan(scan: BatterySectorScanEntity): Long

    @Query("DELETE FROM battery_sector_scans WHERE id = :id")
    suspend fun deleteSectorScanById(id: Long)

    @Query("DELETE FROM battery_sector_scans")
    suspend fun clearSectorScans()

    @Query("SELECT * FROM battery_surface_scans ORDER BY updatedAtMs DESC LIMIT 30")
    fun observeSurfaceScans(): Flow<List<BatterySurfaceScanEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSurfaceScan(scan: BatterySurfaceScanEntity): Long

    @Query("DELETE FROM battery_surface_scans WHERE id = :id")
    suspend fun deleteSurfaceScanById(id: Long)

    @Query("DELETE FROM battery_surface_scans")
    suspend fun clearSurfaceScans()
}
