package com.batteryguard.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CycleCounterState(
  val totalPercentCharged: Int = 0,
  val lastSeenLevel: Int = -1,
  val sessionHighWaterLevel: Int = -1,
)

/**
 * Pure cycle counter with high-water-mark hysteresis so level bouncing (e.g. 79% <-> 80% while
 * charging or across a brief unplug jitter) does not double-count charge cycles.
 */
object CycleCounterCalculator {
  const val HYSTERESIS_DROP_PERCENT = 2

  fun applyReading(
    current: CycleCounterState,
    reading: BatteryReading,
  ): CycleCounterState {
    val level = reading.levelPercent ?: return current
    if (level !in 0..100) return current

    val isCharging = reading.status == ChargeStatus.CHARGING ||
      (reading.status == ChargeStatus.FULL && reading.powerSource != PowerSource.BATTERY)

    var nextTotal = current.totalPercentCharged.coerceAtLeast(0)
    var nextHighWater = current.sessionHighWaterLevel

    if (isCharging) {
      if (nextHighWater < 0) {
        // Seed baseline from the prior level only if it was legitimately lower (e.g. plugged in and ticked up).
        val baseline = if (current.lastSeenLevel in 0..100 && level > current.lastSeenLevel) {
          current.lastSeenLevel
        } else {
          level
        }
        nextTotal += (level - baseline)
        nextHighWater = level
      } else if (level > nextHighWater) {
        nextTotal += (level - nextHighWater)
        nextHighWater = level
      }
      // If level <= nextHighWater while charging, ignore bounce (no double-count).
    } else if (nextHighWater >= 0 && level <= nextHighWater - HYSTERESIS_DROP_PERCENT) {
      // Clear high-water mark only after a genuine drop of at least HYSTERESIS_DROP_PERCENT.
      nextHighWater = -1
    }

    return CycleCounterState(
      totalPercentCharged = nextTotal,
      lastSeenLevel = level,
      sessionHighWaterLevel = nextHighWater,
    )
  }
}

/**
 * Tracks total percentage points charged since app install so devices without
 * Android 14+ hardware cycle counts display honest "cycles since install"
 * (100% total charged = 1.00 cycle).
 */
class CyclePreferences(context: Context) {
  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private val _totalPercentCharged = MutableStateFlow(readTotalPercentCharged())
  val totalPercentCharged: StateFlow<Int> = _totalPercentCharged.asStateFlow()

  private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
    if (key == KEY_TOTAL_PERCENT_CHARGED) {
      _totalPercentCharged.value = readTotalPercentCharged()
    }
  }

  init {
    prefs.registerOnSharedPreferenceChangeListener(listener)
  }

  fun readTotalPercentCharged(): Int = prefs.getInt(KEY_TOTAL_PERCENT_CHARGED, 0).coerceAtLeast(0)

  fun recordReading(reading: BatteryReading) {
    val currentState = CycleCounterState(
      totalPercentCharged = readTotalPercentCharged(),
      lastSeenLevel = if (prefs.contains(KEY_LAST_SEEN_LEVEL)) prefs.getInt(KEY_LAST_SEEN_LEVEL, -1) else -1,
      sessionHighWaterLevel = if (prefs.contains(KEY_SESSION_HIGH_WATER)) {
        prefs.getInt(KEY_SESSION_HIGH_WATER, -1)
      } else {
        -1
      },
    )

    val nextState = CycleCounterCalculator.applyReading(currentState, reading)
    if (nextState == currentState) return

    prefs.edit()
      .putInt(KEY_TOTAL_PERCENT_CHARGED, nextState.totalPercentCharged)
      .putInt(KEY_LAST_SEEN_LEVEL, nextState.lastSeenLevel)
      .putInt(KEY_SESSION_HIGH_WATER, nextState.sessionHighWaterLevel)
      .apply()
    _totalPercentCharged.value = nextState.totalPercentCharged
  }

  fun release() {
    prefs.unregisterOnSharedPreferenceChangeListener(listener)
  }

  companion object {
    private const val PREFS_NAME = "battery_guard_cycle_prefs"
    private const val KEY_TOTAL_PERCENT_CHARGED = "total_percent_charged"
    private const val KEY_LAST_SEEN_LEVEL = "last_seen_level"
    private const val KEY_SESSION_HIGH_WATER = "session_high_water_level"
  }
}
