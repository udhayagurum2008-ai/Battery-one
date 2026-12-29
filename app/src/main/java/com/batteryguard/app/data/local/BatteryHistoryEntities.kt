package com.batteryguard.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "charging_sessions",
  indices = [
    Index(value = ["startTimeMillis"]),
    Index(value = ["isActive"]),
  ],
)
data class ChargingSessionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val startTimeMillis: Long,
  val stopTimeMillis: Long?,
  val durationMillis: Long?,
  val startPercent: Int?,
  val endPercent: Int?,
  val maxTemperatureCelsius: Float?,
  val powerSource: String,
  val isActive: Boolean,
)

@Entity(
  tableName = "battery_events",
  indices = [
    Index(value = ["timestampMillis"]),
    Index(value = ["sessionId"]),
  ],
)
data class BatteryEventEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val timestampMillis: Long,
  val levelPercent: Int?,
  val temperatureCelsius: Float?,
  val voltageMv: Int?,
  val status: String,
  val powerSource: String,
  val currentMa: Float? = null,
  val powerWatts: Float? = null,
  val sessionId: Long? = null,
)

@Entity(
  tableName = "health_samples",
  indices = [
    Index(value = ["timestampMillis"]),
  ],
)
data class HealthSampleEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val timestampMillis: Long,
  val estimatedCapacityMah: Int,
  val levelPercent: Int,
  val designCapacityMah: Int?,
  val healthPercent: Float?,
)
