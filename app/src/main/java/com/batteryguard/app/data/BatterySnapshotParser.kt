package com.batteryguard.app.data

import android.content.Intent
import android.os.BatteryManager
import kotlin.math.abs
import kotlin.math.roundToInt

object BatterySnapshotParser {
  private const val MIN_VALID_TEMP_TENTHS_C = -1000
  private const val MAX_VALID_TEMP_TENTHS_C = 1500
  private const val MAX_VALID_VOLTAGE_MV = 20_000
  private const val MAX_PLAUSIBLE_WATTS = 250f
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
        powerWatts = null,
      )
    }

    val status = parseStatus(intent)
    val voltageMv = parseVoltageMv(intent)
    val currentMa = parseCurrentMa(currentNowMicroAmps, status)
    return BatteryReading(
      levelPercent = parseLevelPercent(intent),
      temperatureCelsius = parseTemperatureCelsius(intent),
      voltageMv = voltageMv,
      currentMa = currentMa,
      status = status,
      powerSource = parsePowerSource(intent),
      updatedAtMillis = timestampMillis,
      hardwareCycleCount = parseCycleCount(intent),
      powerWatts = computePowerWatts(voltageMv = voltageMv, currentMa = currentMa),
    )
  }

  /**
   * Computes honest instantaneous electrical power in Watts from voltage (mV) and current (mA).
   * Returns null whenever either sensor reading is missing, zero, or implausible.
   */
  fun computePowerWatts(voltageMv: Int?, currentMa: Float?): Float? {
    if (voltageMv == null || voltageMv <= 0 || currentMa == null) return null
    val absMa = abs(currentMa)
    if (!absMa.isFinite() || absMa == 0f) return null
    val watts = (voltageMv.toDouble() * absMa.toDouble() / 1_000_000.0).toFloat()
    return if (watts.isFinite() && watts > 0f && watts <= MAX_PLAUSIBLE_WATTS) watts else null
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

  internal fun parsePowerSourceFlag(plugged: Int): PowerSource {
    if (plugged < 0) return PowerSource.UNKNOWN
    if (plugged == 0) return PowerSource.BATTERY
    return when {
      (plugged and BatteryManager.BATTERY_PLUGGED_AC) != 0 -> PowerSource.AC
      (plugged and BatteryManager.BATTERY_PLUGGED_USB) != 0 -> PowerSource.USB
      (plugged and BatteryManager.BATTERY_PLUGGED_WIRELESS) != 0 -> PowerSource.WIRELESS
      (plugged and PLUGGED_DOCK_FLAG) != 0 -> PowerSource.DOCK
      else -> PowerSource.UNKNOWN
    }
  }

  private fun parsePowerSource(intent: Intent): PowerSource {
    if (!intent.hasExtra(BatteryManager.EXTRA_PLUGGED)) return PowerSource.UNKNOWN
    return parsePowerSourceFlag(intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1))
  }
}
