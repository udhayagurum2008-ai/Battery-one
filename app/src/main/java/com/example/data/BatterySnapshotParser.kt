package com.example.data

import android.content.Intent
import android.os.BatteryManager
import kotlin.math.roundToInt

object BatterySnapshotParser {
  private const val MIN_VALID_TEMP_TENTHS_C = -1000
  private const val MAX_VALID_TEMP_TENTHS_C = 1500
  private const val MAX_VALID_VOLTAGE_MV = 20_000
  private const val PLUGGED_DOCK_FLAG = 8

  fun parse(
    intent: Intent?,
    currentNowMicroAmps: Long?,
    timestampMillis: Long,
  ): BatteryReading {
    if (intent == null) {
      return BatteryReading(
        levelPercent = null,
        temperatureCelsius = null,
        voltageMv = null,
        currentMa = parseCurrentMa(currentNowMicroAmps, ChargeStatus.UNKNOWN),
        status = ChargeStatus.UNKNOWN,
        powerSource = PowerSource.UNKNOWN,
        updatedAtMillis = timestampMillis,
      )
    }

    val status = parseStatus(intent)
    return BatteryReading(
      levelPercent = parseLevelPercent(intent),
      temperatureCelsius = parseTemperatureCelsius(intent),
      voltageMv = parseVoltageMv(intent),
      currentMa = parseCurrentMa(currentNowMicroAmps, status),
      status = status,
      powerSource = parsePowerSource(intent),
      updatedAtMillis = timestampMillis,
      hardwareCycleCount = parseCycleCount(intent),
    )
  }

  private fun parseCycleCount(intent: Intent): Int? {
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      return null
    }
    if (!intent.hasExtra(BatteryManager.EXTRA_CYCLE_COUNT)) return null
    val count = intent.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1)
    return if (count >= 0) count else null
  }

  private fun parseLevelPercent(intent: Intent): Int? {
    if (!intent.hasExtra(BatteryManager.EXTRA_LEVEL) || !intent.hasExtra(BatteryManager.EXTRA_SCALE)) {
      return null
    }
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    if (level < 0 || scale <= 0) return null
    return ((level * 100f) / scale.toFloat()).roundToInt().coerceIn(0, 100)
  }

  private fun parseTemperatureCelsius(intent: Intent): Float? {
    if (!intent.hasExtra(BatteryManager.EXTRA_TEMPERATURE)) return null
    val rawTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
    if (rawTenths == Int.MIN_VALUE) return null
    if (rawTenths !in MIN_VALID_TEMP_TENTHS_C..MAX_VALID_TEMP_TENTHS_C) return null
    return rawTenths / 10f
  }

  private fun parseVoltageMv(intent: Intent): Int? {
    if (!intent.hasExtra(BatteryManager.EXTRA_VOLTAGE)) return null
    val voltageMv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)
    if (voltageMv <= 0 || voltageMv > MAX_VALID_VOLTAGE_MV) return null
    return voltageMv
  }

  private fun parseCurrentMa(rawMicroAmps: Long?, status: ChargeStatus): Float? {
    if (rawMicroAmps == null) return null
    if (rawMicroAmps == Long.MIN_VALUE || rawMicroAmps == Int.MIN_VALUE.toLong()) return null
    // Many devices without a current sensor return 0 during active charge/discharge.
    if (rawMicroAmps == 0L && status != ChargeStatus.FULL && status != ChargeStatus.NOT_CHARGING) {
      return null
    }
    return rawMicroAmps / 1000f
  }

  private fun parseStatus(intent: Intent): ChargeStatus {
    if (!intent.hasExtra(BatteryManager.EXTRA_STATUS)) return ChargeStatus.UNKNOWN
    return when (intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)) {
      BatteryManager.BATTERY_STATUS_CHARGING -> ChargeStatus.CHARGING
      BatteryManager.BATTERY_STATUS_DISCHARGING -> ChargeStatus.DISCHARGING
      BatteryManager.BATTERY_STATUS_FULL -> ChargeStatus.FULL
      BatteryManager.BATTERY_STATUS_NOT_CHARGING -> ChargeStatus.NOT_CHARGING
      else -> ChargeStatus.UNKNOWN
    }
  }

  private fun parsePowerSource(intent: Intent): PowerSource {
    if (!intent.hasExtra(BatteryManager.EXTRA_PLUGGED)) return PowerSource.UNKNOWN
    return when (intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)) {
      0 -> PowerSource.BATTERY
      BatteryManager.BATTERY_PLUGGED_AC -> PowerSource.AC
      BatteryManager.BATTERY_PLUGGED_USB -> PowerSource.USB
      BatteryManager.BATTERY_PLUGGED_WIRELESS -> PowerSource.WIRELESS
      PLUGGED_DOCK_FLAG -> PowerSource.DOCK
      else -> PowerSource.UNKNOWN
    }
  }
}
