package com.batteryguard.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AlertSettings(
  val warmTempEnabled: Boolean = true,
  val warmTempLimitC: Int = DEFAULT_WARM_TEMP_C,
  val hotTempEnabled: Boolean = true,
  val hotTempLimitC: Int = DEFAULT_HOT_TEMP_C,
  val chargeLimitEnabled: Boolean = true,
  val chargeLimitPercent: Int = DEFAULT_CHARGE_LIMIT_PERCENT,
  val charge100Enabled: Boolean = true,
) {
  companion object {
    const val DEFAULT_WARM_TEMP_C = 40
    const val DEFAULT_HOT_TEMP_C = 45
    const val MIN_WARM_TEMP_C = 32
    const val MAX_WARM_TEMP_C = 50
    const val MIN_HOT_TEMP_C = 35
    const val MAX_HOT_TEMP_C = 55
    const val DEFAULT_CHARGE_LIMIT_PERCENT = 80
    const val MIN_CHARGE_LIMIT_PERCENT = 60
    const val MAX_CHARGE_LIMIT_PERCENT = 100
  }
}

class AlertPreferences(context: Context) {
  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private val _settings = MutableStateFlow(readSettings())
  val settings: StateFlow<AlertSettings> = _settings.asStateFlow()

  private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
    _settings.value = readSettings()
  }

  init {
    prefs.registerOnSharedPreferenceChangeListener(listener)
  }

  fun readSettings(): AlertSettings {
    val warm = prefs.getInt(KEY_WARM_TEMP_C, AlertSettings.DEFAULT_WARM_TEMP_C)
      .coerceIn(AlertSettings.MIN_WARM_TEMP_C, AlertSettings.MAX_WARM_TEMP_C)
    val hotRaw = prefs.getInt(KEY_HOT_TEMP_C, AlertSettings.DEFAULT_HOT_TEMP_C)
      .coerceIn(AlertSettings.MIN_HOT_TEMP_C, AlertSettings.MAX_HOT_TEMP_C)
    val hot = if (hotRaw <= warm) (warm + 1).coerceAtMost(AlertSettings.MAX_HOT_TEMP_C) else hotRaw

    // Backward-compatible read of legacy charge_80_enabled key.
    val chargeLimitEnabled = if (prefs.contains(KEY_CHARGE_LIMIT_ENABLED)) {
      prefs.getBoolean(KEY_CHARGE_LIMIT_ENABLED, true)
    } else {
      prefs.getBoolean(KEY_LEGACY_CHARGE_80_ENABLED, true)
    }
    val chargeLimitPercent = prefs.getInt(KEY_CHARGE_LIMIT_PERCENT, AlertSettings.DEFAULT_CHARGE_LIMIT_PERCENT)
      .coerceIn(AlertSettings.MIN_CHARGE_LIMIT_PERCENT, AlertSettings.MAX_CHARGE_LIMIT_PERCENT)

    return AlertSettings(
      warmTempEnabled = prefs.getBoolean(KEY_WARM_ENABLED, true),
      warmTempLimitC = warm,
      hotTempEnabled = prefs.getBoolean(KEY_HOT_ENABLED, true),
      hotTempLimitC = hot,
      chargeLimitEnabled = chargeLimitEnabled,
      chargeLimitPercent = chargeLimitPercent,
      charge100Enabled = prefs.getBoolean(KEY_CHARGE_100_ENABLED, true),
    )
  }

  fun setWarmEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_WARM_ENABLED, enabled).apply()
    _settings.value = readSettings()
  }

  fun setHotEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_HOT_ENABLED, enabled).apply()
    _settings.value = readSettings()
  }

  fun setWarmLimitC(value: Int) {
    val clamped = value.coerceIn(AlertSettings.MIN_WARM_TEMP_C, AlertSettings.MAX_WARM_TEMP_C)
    val currentHot = readSettings().hotTempLimitC
    val editor = prefs.edit().putInt(KEY_WARM_TEMP_C, clamped)
    if (currentHot <= clamped) {
      editor.putInt(KEY_HOT_TEMP_C, (clamped + 1).coerceAtMost(AlertSettings.MAX_HOT_TEMP_C))
    }
    editor.apply()
    _settings.value = readSettings()
  }

  fun setHotLimitC(value: Int) {
    val clamped = value.coerceIn(AlertSettings.MIN_HOT_TEMP_C, AlertSettings.MAX_HOT_TEMP_C)
    val currentWarm = readSettings().warmTempLimitC
    val editor = prefs.edit().putInt(KEY_HOT_TEMP_C, clamped)
    if (clamped <= currentWarm) {
      editor.putInt(KEY_WARM_TEMP_C, (clamped - 1).coerceAtLeast(AlertSettings.MIN_WARM_TEMP_C))
    }
    editor.apply()
    _settings.value = readSettings()
  }

  fun resetTemperatureLimits() {
    prefs.edit()
      .putInt(KEY_WARM_TEMP_C, AlertSettings.DEFAULT_WARM_TEMP_C)
      .putInt(KEY_HOT_TEMP_C, AlertSettings.DEFAULT_HOT_TEMP_C)
      .apply()
    _settings.value = readSettings()
  }

  fun setChargeLimitEnabled(enabled: Boolean) {
    prefs.edit()
      .putBoolean(KEY_CHARGE_LIMIT_ENABLED, enabled)
      .putBoolean(KEY_LEGACY_CHARGE_80_ENABLED, enabled)
      .apply()
    _settings.value = readSettings()
  }

  fun setChargeLimitPercent(percent: Int) {
    val clamped = percent.coerceIn(
      AlertSettings.MIN_CHARGE_LIMIT_PERCENT,
      AlertSettings.MAX_CHARGE_LIMIT_PERCENT,
    )
    prefs.edit().putInt(KEY_CHARGE_LIMIT_PERCENT, clamped).apply()
    _settings.value = readSettings()
  }

  fun setCharge100Enabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_CHARGE_100_ENABLED, enabled).apply()
    _settings.value = readSettings()
  }

  fun release() {
    prefs.unregisterOnSharedPreferenceChangeListener(listener)
  }

  companion object {
    private const val PREFS_NAME = "battery_guard_alert_prefs"
    private const val KEY_WARM_ENABLED = "warm_enabled"
    private const val KEY_WARM_TEMP_C = "warm_temp_c"
    private const val KEY_HOT_ENABLED = "hot_enabled"
    private const val KEY_HOT_TEMP_C = "hot_temp_c"
    private const val KEY_CHARGE_LIMIT_ENABLED = "charge_limit_enabled"
    private const val KEY_CHARGE_LIMIT_PERCENT = "charge_limit_percent"
    private const val KEY_LEGACY_CHARGE_80_ENABLED = "charge_80_enabled"
    private const val KEY_CHARGE_100_ENABLED = "charge_100_enabled"
  }
}
