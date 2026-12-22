package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BatteryHistoryDao {

  @Query("SELECT * FROM charging_sessions ORDER BY isActive DESC, startTimeMillis DESC")
  fun observeAllSessions(): Flow<List<ChargingSessionEntity>>

  @Query("SELECT * FROM charging_sessions WHERE isActive = 1 ORDER BY startTimeMillis DESC LIMIT 1")
  suspend fun getActiveSession(): ChargingSessionEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertSession(session: ChargingSessionEntity): Long

  @Update
  suspend fun updateSession(session: ChargingSessionEntity)

  @Query("SELECT * FROM battery_events ORDER BY timestampMillis DESC LIMIT 1")
  suspend fun getLatestEvent(): BatteryEventEntity?

  @Query("SELECT COUNT(*) FROM battery_events")
  fun observeEventCount(): Flow<Int>

  @Query("SELECT * FROM battery_events WHERE timestampMillis >= :sinceMillis ORDER BY timestampMillis ASC")
  fun observeEventsSince(sinceMillis: Long): Flow<List<BatteryEventEntity>>

  @Query("SELECT * FROM charging_sessions WHERE startTimeMillis >= :sinceMillis ORDER BY startTimeMillis DESC")
  fun observeSessionsSince(sinceMillis: Long): Flow<List<ChargingSessionEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertEvent(event: BatteryEventEntity): Long

  @Query("DELETE FROM charging_sessions")
  suspend fun clearAllSessions()

  @Query("DELETE FROM battery_events")
  suspend fun clearAllEvents()
}
