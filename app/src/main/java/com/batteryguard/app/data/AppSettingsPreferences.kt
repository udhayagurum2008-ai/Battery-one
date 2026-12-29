package com.batteryguard.app.data

import android.content.Context
import android.content.SharedPreferences
import com.batteryguard.app.data.local.HealthSampleEntity
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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

/**
 * Exact bounded rolling window for battery capacity estimates (in mAh).
 * Stores raw double samples instead of integer running sums to eliminate truncation drift.
 */
object HealthSampleBuffer {
  const val MAX_ROLLING_SAMPLES = 50

  fun parse(csv: String?): List<Double> {
    if (csv.isNullOrBlank()) return emptyList()
    return csv.split(',')
      .mapNotNull { token -> token.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } }
      .takeLast(MAX_ROLLING_SAMPLES)
  }

  fun append(existing: List<Double>, sampleMah: Double): List<Double> {
    if (!sampleMah.isFinite() || sampleMah <= 0.0) return existing
    val next = existing.toMutableList()
    next.add(sampleMah)
    return if (next.size > MAX_ROLLING_SAMPLES) {
      next.subList(next.size - MAX_ROLLING_SAMPLES, next.size).toList()
    } else {
      next
    }
  }

  fun serialize(samples: List<Double>): String =
    samples.joinToString(",") { it.toString() }

  fun averageMah(samples: List<Double>): Int? {
    if (samples.isEmpty()) return null
    val avg = samples.sum() / samples.size.toDouble()
    return if (avg.isFinite() && avg > 0.0) avg.roundToInt() else null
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

    val samples = loadSamples()
    val count = samples.size
    val estimated = HealthSampleBuffer.averageMah(samples)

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

  /**
   * Updates original design capacity and automatically resets saved health samples
   * whenever the value changes so estimates are always validated against the active capacity.
   *
   * @return true if the capacity changed (and samples were reset), false if unchanged.
   */
  fun setDesignCapacityMah(capacityMah: Int): Boolean {
    val clamped = capacityMah.coerceIn(AppSettingsState.MIN_CAPACITY_MAH, AppSettingsState.MAX_CAPACITY_MAH)
    val previous = if (prefs.contains(KEY_DESIGN_CAPACITY_MAH)) {
      prefs.getInt(KEY_DESIGN_CAPACITY_MAH, -1).takeIf { it > 0 }
    } else {
      null
    }

    val editor = prefs.edit().putInt(KEY_DESIGN_CAPACITY_MAH, clamped)
    val changed = previous != clamped
    if (changed) {
      editor
        .remove(KEY_HEALTH_SAMPLES_CSV)
        .remove(KEY_HEALTH_SAMPLE_COUNT)
        .remove(KEY_HEALTH_SAMPLE_SUM)
        .remove(KEY_LAST_HEALTH_SAMPLE_LEVEL)
    }
    editor.apply()
    _state.value = readState()
    return changed
  }

  fun setDailySummaryEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_DAILY_SUMMARY_ENABLED, enabled).apply()
    _state.value = readState()
  }

  fun setDailySummaryHour(hour: Int) {
    prefs.edit().putInt(KEY_DAILY_SUMMARY_HOUR, hour.coerceIn(0, 23)).apply()
    _state.value = readState()
  }

  /**
   * Records a charge-counter reading into the exact rolling buffer if valid and at a new % step.
   * Returns a [HealthSampleEntity] when accepted so callers can persist the trend point in Room.
   */
  fun recordHealthSample(
    chargeCounterMicroAh: Long?,
    levelPercent: Int?,
    timestampMillis: Long = System.currentTimeMillis(),
  ): HealthSampleEntity? {
    val currentSamples = loadSamples()
    if (chargeCounterMicroAh == null ||
      chargeCounterMicroAh <= 0L ||
      chargeCounterMicroAh == Long.MIN_VALUE ||
      chargeCounterMicroAh == Int.MIN_VALUE.toLong()
    ) {
      if (currentSamples.isEmpty() && prefs.getBoolean(KEY_COUNTER_SUPPORTED, true)) {
        prefs.edit().putBoolean(KEY_COUNTER_SUPPORTED, false).apply()
        _state.value = readState()
      }
      return null
    }

    if (!prefs.getBoolean(KEY_COUNTER_SUPPORTED, true)) {
      prefs.edit().putBoolean(KEY_COUNTER_SUPPORTED, true).apply()
    }

    if (levelPercent == null || levelPercent < BatteryHealthCalculator.MIN_LEVEL_FOR_SAMPLE) {
      _state.value = readState()
      return null
    }

    // Deduplicate consecutive samples at the exact same % level so rolling average reflects real steps.
    val lastLevel = prefs.getInt(KEY_LAST_HEALTH_SAMPLE_LEVEL, -1)
    if (lastLevel == levelPercent) return null

    val design = if (prefs.contains(KEY_DESIGN_CAPACITY_MAH)) {
      prefs.getInt(KEY_DESIGN_CAPACITY_MAH, -1).takeIf { it > 0 }
    } else {
      null
    }

    val estimatedMah = BatteryHealthCalculator.estimateFullCapacityMah(
      chargeCounterMicroAh = chargeCounterMicroAh,
      levelPercent = levelPercent,
      designCapacityMah = design,
    ) ?: return null

    val updatedSamples = HealthSampleBuffer.append(currentSamples, estimatedMah.toDouble())
    prefs.edit()
      .putString(KEY_HEALTH_SAMPLES_CSV, HealthSampleBuffer.serialize(updatedSamples))
      .putInt(KEY_HEALTH_SAMPLE_COUNT, updatedSamples.size)
      .remove(KEY_HEALTH_SAMPLE_SUM)
      .putInt(KEY_LAST_HEALTH_SAMPLE_LEVEL, levelPercent)
      .putBoolean(KEY_COUNTER_SUPPORTED, true)
      .apply()
    _state.value = readState()

    val rollingMean = HealthSampleBuffer.averageMah(updatedSamples) ?: estimatedMah
    val healthPct = if (design != null && design > 0) {
      ((rollingMean.toFloat() / design.toFloat()) * 100f).coerceIn(0f, 150f)
    } else {
      null
    }

    return HealthSampleEntity(
      timestampMillis = timestampMillis,
      estimatedCapacityMah = estimatedMah,
      levelPercent = levelPercent,
      designCapacityMah = design,
      healthPercent = healthPct,
    )
  }

  private fun loadSamples(): List<Double> {
    if (prefs.contains(KEY_HEALTH_SAMPLES_CSV)) {
      return HealthSampleBuffer.parse(prefs.getString(KEY_HEALTH_SAMPLES_CSV, null))
    }
    // Seamless migration from legacy integer count/sum keys.
    val legacyCount = prefs.getInt(KEY_HEALTH_SAMPLE_COUNT, 0).coerceAtLeast(0)
    val legacySum = prefs.getLong(KEY_HEALTH_SAMPLE_SUM, 0L).coerceAtLeast(0L)
    if (legacyCount <= 0 || legacySum <= 0L) return emptyList()

    val mean = legacySum.toDouble() / legacyCount.toDouble()
    val migratedCount = legacyCount.coerceAtMost(HealthSampleBuffer.MAX_ROLLING_SAMPLES)
    return List(migratedCount) { mean }
  }

  fun release() {
    prefs.unregisterOnSharedPreferenceChangeListener(listener)
  }

  companion object {
    private const val PREFS_NAME = "battery_guard_settings_prefs"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_DESIGN_CAPACITY_MAH = "design_capacity_mah"
    private const val KEY_HEALTH_SAMPLES_CSV = "health_samples_csv"
    private const val KEY_HEALTH_SAMPLE_COUNT = "health_sample_count"
    private const val KEY_HEALTH_SAMPLE_SUM = "health_sample_sum"
    private const val KEY_LAST_HEALTH_SAMPLE_LEVEL = "last_health_sample_level"
    private const val KEY_COUNTER_SUPPORTED = "charge_counter_supported"
    private const val KEY_DAILY_SUMMARY_ENABLED = "daily_summary_enabled"
    private const val KEY_DAILY_SUMMARY_HOUR = "daily_summary_hour"
  }
}
