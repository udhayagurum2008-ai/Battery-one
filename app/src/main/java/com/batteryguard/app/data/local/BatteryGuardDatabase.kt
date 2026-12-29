package com.batteryguard.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities = [
    ChargingSessionEntity::class,
    BatteryEventEntity::class,
    HealthSampleEntity::class,
  ],
  version = 2,
  exportSchema = true,
)
abstract class BatteryGuardDatabase : RoomDatabase() {
  abstract fun batteryHistoryDao(): BatteryHistoryDao

  companion object {
    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE battery_events ADD COLUMN currentMa REAL")
        db.execSQL("ALTER TABLE battery_events ADD COLUMN powerWatts REAL")
        db.execSQL("ALTER TABLE battery_events ADD COLUMN sessionId INTEGER")

        db.execSQL(
          "CREATE INDEX IF NOT EXISTS index_charging_sessions_startTimeMillis ON charging_sessions(startTimeMillis)",
        )
        db.execSQL(
          "CREATE INDEX IF NOT EXISTS index_charging_sessions_isActive ON charging_sessions(isActive)",
        )
        db.execSQL(
          "CREATE INDEX IF NOT EXISTS index_battery_events_timestampMillis ON battery_events(timestampMillis)",
        )
        db.execSQL(
          "CREATE INDEX IF NOT EXISTS index_battery_events_sessionId ON battery_events(sessionId)",
        )

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS health_samples (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            timestampMillis INTEGER NOT NULL,
            estimatedCapacityMah INTEGER NOT NULL,
            levelPercent INTEGER NOT NULL,
            designCapacityMah INTEGER,
            healthPercent REAL
          )
          """.trimIndent(),
        )
        db.execSQL(
          "CREATE INDEX IF NOT EXISTS index_health_samples_timestampMillis ON health_samples(timestampMillis)",
        )
      }
    }

    @Volatile
    private var instance: BatteryGuardDatabase? = null

    fun getInstance(context: Context): BatteryGuardDatabase {
      return instance ?: synchronized(this) {
        instance ?: Room.databaseBuilder(
          context.applicationContext,
          BatteryGuardDatabase::class.java,
          "battery_guard.db",
        )
          .addMigrations(MIGRATION_1_2)
          .build()
          .also { instance = it }
      }
    }
  }
}
