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
}
