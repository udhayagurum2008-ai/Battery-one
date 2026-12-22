package com.example.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

enum class ThemeMode {
  SYSTEM,
  LIGHT,
  DARK,
}

data class AppSettingsState(
  val themeMode: ThemeMode = ThemeMode.SYSTEM,
  val designCapacityMah: Int? = null,
  val estimatedCapacityMah: Int? = null,
  val healthSampleCount: Int = 0,
  val chargeCounterSupported: Boolean = true,
  val dailySummaryEnabled: Boolean = false,
  val dailySummaryHour: Int = DEFAULT_SUMMARY_HOUR,
) {
  companion object {
    const val DEFAULT_SUMMARY_HOUR = 21 // 9:00 PM
    const val MIN_CAPACITY_MAH = 1000
    const val MAX_CAPACITY_MAH = 15000
  }
}

class AppSettingsPreferences(context: Context) {
  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private val _state = MutableStateFlow(readState())
  val state: StateFlow<AppSettingsState> = _state.asStateFlow()

  private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
    _state.value = readState()
  }

  init {
    prefs.registerOnSharedPreferenceChangeListener(listener)
  }

  fun readState(): AppSettingsState {
    val themeName = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
    val themeMode = try {
      ThemeMode.valueOf(themeName ?: ThemeMode.SYSTEM.name)
    } catch (_: IllegalArgumentException) {
      ThemeMode.SYSTEM
    }

    val design = if (prefs.contains(KEY_DESIGN_CAPACITY_MAH)) {
      prefs.getInt(KEY_DESIGN_CAPACITY_MAH, -1).takeIf { it > 0 }
    } else {
      null
    }

    val count = prefs.getInt(KEY_HEALTH_SAMPLE_COUNT, 0).coerceAtLeast(0)
    val sum = prefs.getLong(KEY_HEALTH_SAMPLE_SUM, 0L).coerceAtLeast(0L)
    val estimated = if (count > 0 && sum > 0L) (sum.toDouble() / count.toDouble()).roundToInt() else null

    return AppSettingsState(
      themeMode = themeMode,
      designCapacityMah = design,
      estimatedCapacityMah = estimated,
      healthSampleCount = count,
      chargeCounterSupported = prefs.getBoolean(KEY_COUNTER_SUPPORTED, true),
      dailySummaryEnabled = prefs.getBoolean(KEY_DAILY_SUMMARY_ENABLED, false),
      dailySummaryHour = prefs.getInt(KEY_DAILY_SUMMARY_HOUR, AppSettingsState.DEFAULT_SUMMARY_HOUR).coerceIn(0, 23),
    )
  }

  fun setThemeMode(mode: ThemeMode) {
    prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
    _state.value = readState()
  }

  fun setDesignCapacityMah(capacityMah: Int) {
    val clamped = capacityMah.coerceIn(AppSettingsState.MIN_CAPACITY_MAH, AppSettingsState.MAX_CAPACITY_MAH)
    prefs.edit().putInt(KEY_DESIGN_CAPACITY_MAH, clamped).apply()
    _state.value = readState()
  }

  fun setDailySummaryEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_DAILY_SUMMARY_ENABLED, enabled).apply()
    _state.value = readState()
  }

  fun setDailySummaryHour(hour: Int) {
    prefs.edit().putInt(KEY_DAILY_SUMMARY_HOUR, hour.coerceIn(0, 23)).apply()
    _state.value = readState()
  }

  fun recordHealthSample(
    chargeCounterMicroAh: Long?,
    levelPercent: Int?,
  ) {
    if (chargeCounterMicroAh == null ||
      chargeCounterMicroAh <= 0L ||
      chargeCounterMicroAh == Long.MIN_VALUE ||
      chargeCounterMicroAh == Int.MIN_VALUE.toLong()
    ) {
      val currentCount = prefs.getInt(KEY_HEALTH_SAMPLE_COUNT, 0)
      if (currentCount == 0 && prefs.getBoolean(KEY_COUNTER_SUPPORTED, true)) {
        prefs.edit().putBoolean(KEY_COUNTER_SUPPORTED, false).apply()
        _state.value = readState()
      }
      return
    }

    if (!prefs.getBoolean(KEY_COUNTER_SUPPORTED, true)) {
      prefs.edit().putBoolean(KEY_COUNTER_SUPPORTED, true).apply()
    }

    if (levelPercent == null || levelPercent < BatteryHealthCalculator.MIN_LEVEL_FOR_SAMPLE) {
      _state.value = readState()
      return
    }

    // Deduplicate consecutive samples at the exact same % level so rolling average reflects real steps
    val lastLevel = prefs.getInt(KEY_LAST_HEALTH_SAMPLE_LEVEL, -1)
    if (lastLevel == levelPercent) return

    val design = if (prefs.contains(KEY_DESIGN_CAPACITY_MAH)) {
      prefs.getInt(KEY_DESIGN_CAPACITY_MAH, -1).takeIf { it > 0 }
    } else {
      null
    }

    val estimatedMah = BatteryHealthCalculator.estimateFullCapacityMah(
      chargeCounterMicroAh = chargeCounterMicroAh,
      levelPercent = levelPercent,
      designCapacityMah = design,
    ) ?: return

    // Cap rolling window at 50 samples cleanly by keeping current mean
    val oldCount = prefs.getInt(KEY_HEALTH_SAMPLE_COUNT, 0).coerceAtLeast(0)
    val oldSum = prefs.getLong(KEY_HEALTH_SAMPLE_SUM, 0L).coerceAtLeast(0L)
    val (newCount, newSum) = if (oldCount >= MAX_ROLLING_SAMPLES) {
      val trimmedSum = oldSum - (oldSum / oldCount) + estimatedMah
      oldCount to trimmedSum
    } else {
      (oldCount + 1) to (oldSum + estimatedMah)
    }

    prefs.edit()
      .putInt(KEY_HEALTH_SAMPLE_COUNT, newCount)
      .putLong(KEY_HEALTH_SAMPLE_SUM, newSum)
      .putInt(KEY_LAST_HEALTH_SAMPLE_LEVEL, levelPercent)
      .putBoolean(KEY_COUNTER_SUPPORTED, true)
      .apply()
    _state.value = readState()
  }

  fun release() {
    prefs.unregisterOnSharedPreferenceChangeListener(listener)
  }

  companion object {
    private const val PREFS_NAME = "battery_guard_settings_prefs"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_DESIGN_CAPACITY_MAH = "design_capacity_mah"
    private const val KEY_HEALTH_SAMPLE_COUNT = "health_sample_count"
    private const val KEY_HEALTH_SAMPLE_SUM = "health_sample_sum"
    private const val KEY_LAST_HEALTH_SAMPLE_LEVEL = "last_health_sample_level"
    private const val KEY_COUNTER_SUPPORTED = "charge_counter_supported"
    private const val KEY_DAILY_SUMMARY_ENABLED = "daily_summary_enabled"
    private const val KEY_DAILY_SUMMARY_HOUR = "daily_summary_hour"
    private const val MAX_ROLLING_SAMPLES = 50
  }
}
