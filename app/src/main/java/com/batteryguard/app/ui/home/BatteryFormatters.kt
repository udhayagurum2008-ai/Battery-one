package com.batteryguard.app.ui.home

import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

object BatteryFormatters {
  const val WARM_THRESHOLD_CELSIUS = 40.0f
  const val HOT_THRESHOLD_CELSIUS = 45.0f

  fun formatTemperature(tempCelsius: Float?): String? {
    if (tempCelsius == null) return null
    return String.format(Locale.US, "%.1f °C", tempCelsius)
  }

  fun formatVoltageVolts(voltageMv: Int?): String? {
    if (voltageMv == null) return null
    return String.format(Locale.US, "%.3f V", voltageMv / 1000.0)
  }

  fun formatCurrentMa(currentMa: Float?): String? {
    if (currentMa == null) return null
    val absValue = abs(currentMa)
    val prefix = if (currentMa > 0f) "+" else if (currentMa < 0f) "-" else ""
    return when {
      absValue == 0f -> "0 mA"
      absValue < 1f -> String.format(Locale.US, "%s%.2f mA", prefix, absValue)
      absValue < 10f -> String.format(Locale.US, "%s%.1f mA", prefix, absValue)
      else -> "$prefix${absValue.roundToInt()} mA"
    }
  }

  fun formatPowerWatts(powerWatts: Float?): String? {
    if (powerWatts == null || !powerWatts.isFinite() || powerWatts <= 0f) return null
    return if (powerWatts >= 10f) {
      String.format(Locale.US, "%.1f W", powerWatts)
    } else {
      String.format(Locale.US, "%.2f W", powerWatts)
    }
  }

  fun formatEtaCompact(durationMillis: Long): String {
    val parts = computeDurationParts(durationMillis)
    return when {
      parts.isUnderOneMinute -> "< 1 min"
      parts.hours > 0L && parts.minutes > 0L -> "${parts.hours} hr ${parts.minutes} min"
      parts.hours > 0L -> "${parts.hours} hr"
      else -> "${parts.minutes} min"
    }
  }

  fun formatTimestamp(timestampMillis: Long): String {
    return DateFormat.getTimeInstance(DateFormat.MEDIUM).format(Date(timestampMillis))
  }

  fun formatDateTime(timestampMillis: Long): String {
    return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(timestampMillis))
  }

  fun formatShortDate(timestampMillis: Long): String {
    return DateFormat.getDateInstance(DateFormat.SHORT).format(Date(timestampMillis))
  }

  fun formatChargeRange(startPercent: Int?, endPercent: Int?, unavailableText: String): String {
    return when {
      startPercent != null && endPercent != null -> {
        val delta = endPercent - startPercent
        val deltaText = when {
          delta > 0 -> " (+$delta%)"
          delta < 0 -> " ($delta%)"
          else -> ""
        }
        "$startPercent% → $endPercent%$deltaText"
      }
      startPercent != null -> "$startPercent% → $unavailableText"
      endPercent != null -> "$unavailableText → $endPercent%"
      else -> unavailableText
    }
  }

  data class DurationParts(val hours: Long, val minutes: Long, val isUnderOneMinute: Boolean)

  fun computeDurationParts(durationMillis: Long): DurationParts {
    val totalMinutes = durationMillis.coerceAtLeast(0L) / 60_000L
    if (totalMinutes < 1L) {
      return DurationParts(hours = 0L, minutes = 0L, isUnderOneMinute = true)
    }
    return DurationParts(
      hours = totalMinutes / 60L,
      minutes = totalMinutes % 60L,
      isUnderOneMinute = false,
    )
  }
}
