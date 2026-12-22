package com.example.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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
    val level = reading.levelPercent ?: return
    val lastLevel = if (prefs.contains(KEY_LAST_SEEN_LEVEL)) {
      prefs.getInt(KEY_LAST_SEEN_LEVEL, -1)
    } else {
      -1
    }

    val editor = prefs.edit().putInt(KEY_LAST_SEEN_LEVEL, level)
    val isCharging = reading.status == ChargeStatus.CHARGING ||
      (reading.status == ChargeStatus.FULL && reading.powerSource != PowerSource.BATTERY)

    if (lastLevel in 0..100 && level > lastLevel && isCharging) {
      val delta = level - lastLevel
      val nextTotal = readTotalPercentCharged() + delta
      editor.putInt(KEY_TOTAL_PERCENT_CHARGED, nextTotal)
      _totalPercentCharged.value = nextTotal
    }
    editor.apply()
  }

  fun release() {
    prefs.unregisterOnSharedPreferenceChangeListener(listener)
  }

  companion object {
    private const val PREFS_NAME = "battery_guard_cycle_prefs"
    private const val KEY_TOTAL_PERCENT_CHARGED = "total_percent_charged"
    private const val KEY_LAST_SEEN_LEVEL = "last_seen_level"
  }
}
