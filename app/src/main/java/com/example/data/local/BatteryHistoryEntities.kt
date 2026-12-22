package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "charging_sessions")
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

@Entity(tableName = "battery_events")
data class BatteryEventEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val timestampMillis: Long,
  val levelPercent: Int?,
  val temperatureCelsius: Float?,
  val voltageMv: Int?,
  val status: String,
  val powerSource: String,
)
