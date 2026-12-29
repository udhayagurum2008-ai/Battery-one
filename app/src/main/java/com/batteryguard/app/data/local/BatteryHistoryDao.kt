package com.batteryguard.app.data.local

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

  @Query("SELECT * FROM charging_sessions ORDER BY isActive DESC, startTimeMillis DESC")
  suspend fun getAllSessions(): List<ChargingSessionEntity>

  @Query("SELECT COUNT(*) FROM charging_sessions")
  suspend fun getSessionCount(): Int

  @Query("SELECT * FROM charging_sessions WHERE isActive = 1 ORDER BY startTimeMillis DESC LIMIT 1")
  suspend fun getActiveSession(): ChargingSessionEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertSession(session: ChargingSessionEntity): Long

  @Update
  suspend fun updateSession(session: ChargingSessionEntity)

  @Query("SELECT * FROM battery_events ORDER BY timestampMillis DESC LIMIT 1")
  suspend fun getLatestEvent(): BatteryEventEntity?

  @Query("SELECT * FROM battery_events WHERE timestampMillis < :beforeMillis ORDER BY timestampMillis DESC LIMIT 1")
  suspend fun getLatestEventBefore(beforeMillis: Long): BatteryEventEntity?

  @Query("SELECT COUNT(*) FROM battery_events")
  fun observeEventCount(): Flow<Int>

  @Query("SELECT * FROM battery_events WHERE timestampMillis >= :sinceMillis ORDER BY timestampMillis ASC")
  fun observeEventsSince(sinceMillis: Long): Flow<List<BatteryEventEntity>>

  @Query("SELECT * FROM battery_events WHERE sessionId = :sessionId ORDER BY timestampMillis ASC")
  fun observeEventsForSession(sessionId: Long): Flow<List<BatteryEventEntity>>

  @Query("SELECT * FROM battery_events WHERE sessionId IS NOT NULL ORDER BY timestampMillis ASC")
  fun observeAllSessionEvents(): Flow<List<BatteryEventEntity>>

  @Query("SELECT * FROM charging_sessions WHERE startTimeMillis >= :sinceMillis ORDER BY startTimeMillis DESC")
  fun observeSessionsSince(sinceMillis: Long): Flow<List<ChargingSessionEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertEvent(event: BatteryEventEntity): Long

  @Query("DELETE FROM battery_events WHERE timestampMillis < :cutoffMillis")
  suspend fun pruneEventsOlderThan(cutoffMillis: Long): Int

  @Query("DELETE FROM charging_sessions")
  suspend fun clearAllSessions()

  @Query("DELETE FROM battery_events")
  suspend fun clearAllEvents()

  @Query("SELECT * FROM health_samples ORDER BY timestampMillis ASC")
  fun observeHealthSamples(): Flow<List<HealthSampleEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertHealthSample(sample: HealthSampleEntity): Long

  @Query("DELETE FROM health_samples WHERE timestampMillis < :cutoffMillis")
  suspend fun pruneHealthSamplesOlderThan(cutoffMillis: Long): Int

  @Query("DELETE FROM health_samples")
  suspend fun clearHealthSamples()
}
