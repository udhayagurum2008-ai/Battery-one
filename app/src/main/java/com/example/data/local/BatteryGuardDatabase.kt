package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [ChargingSessionEntity::class, BatteryEventEntity::class],
  version = 1,
  exportSchema = false,
)
abstract class BatteryGuardDatabase : RoomDatabase() {
  abstract fun batteryHistoryDao(): BatteryHistoryDao

  companion object {
    @Volatile
    private var instance: BatteryGuardDatabase? = null

    fun getInstance(context: Context): BatteryGuardDatabase {
      return instance ?: synchronized(this) {
        instance ?: Room.databaseBuilder(
          context.applicationContext,
          BatteryGuardDatabase::class.java,
          "battery_guard.db",
        ).build().also { instance = it }
      }
    }
  }
}
