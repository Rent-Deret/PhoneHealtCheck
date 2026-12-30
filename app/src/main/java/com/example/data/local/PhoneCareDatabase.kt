package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        DiagnosticReportEntity::class,
        BatteryHistoryEntity::class,
        ThermalHistoryEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class PhoneCareDatabase : RoomDatabase() {
    abstract fun diagnosticDao(): DiagnosticDao

    companion object {
        @Volatile
        private var instance: PhoneCareDatabase? = null

        fun getInstance(context: Context): PhoneCareDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    PhoneCareDatabase::class.java,
                    "phonecarecheck.db",
                ).build().also { instance = it }
            }
        }
    }
}
