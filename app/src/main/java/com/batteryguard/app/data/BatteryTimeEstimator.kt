package com.batteryguard.app.data

import kotlin.math.abs

enum class BatteryEstimateKind {
  TIME_TO_FULL,
  TIME_REMAINING,
}

data class BatteryTimeEstimate(
  val kind: BatteryEstimateKind,
  val durationMillis: Long,
)

/**
 * Pure, honest estimator for time-to-full (charging) and time-remaining (discharging).
 * Uses magnitude of current so devices with inverted kernel sign conventions remain accurate.
 * Always returns null when hardware current or capacity data is missing or implausible.
 */
object BatteryTimeEstimator {
  private const val MIN_CHARGE_CURRENT_MA = 50f
  private const val MIN_DISCHARGE_CURRENT_MA = 20f
  private const val MIN_DURATION_MS = 60_000L
  private const val MAX_CHARGE_DURATION_MS = 48L * 60L * 60L * 1000L
  private const val MAX_DISCHARGE_DURATION_MS = 168L * 60L * 60L * 1000L // 7 days
  private const val MILLIS_PER_HOUR = 3_600_000.0

  fun estimate(
    reading: BatteryReading,
    designCapacityMah: Int?,
    estimatedCapacityMah: Int?,
  ): BatteryTimeEstimate? {
    val level = reading.levelPercent ?: return null
    val currentMa = reading.currentMa?.let { abs(it) } ?: return null
    if (!currentMa.isFinite() || currentMa <= 0f) return null

    val effectiveFullCapacityMah = estimatedCapacityMah?.takeIf { it > 0 }
      ?: designCapacityMah?.takeIf { it > 0 }
    val chargeCounterMah = reading.chargeCounterMicroAh
      ?.takeIf { it > 0L && it != Long.MIN_VALUE && it != Int.MIN_VALUE.toLong() }
      ?.let { it / 1000.0 }

    return when (reading.status) {
      ChargeStatus.CHARGING -> {
        if (level >= 100 || currentMa < MIN_CHARGE_CURRENT_MA) return null
        val fullMah = effectiveFullCapacityMah?.toDouble()
          ?: if (chargeCounterMah != null && level >= 20) {
            chargeCounterMah / (level / 100.0)
          } else {
            return null
          }
        if (fullMah !in 500.0..20_000.0) return null

        val remainingMah = fullMah * ((100 - level) / 100.0)
        val durationMs = ((remainingMah / currentMa.toDouble()) * MILLIS_PER_HOUR).toLong()
        if (durationMs !in MIN_DURATION_MS..MAX_CHARGE_DURATION_MS) return null
        BatteryTimeEstimate(
          kind = BatteryEstimateKind.TIME_TO_FULL,
          durationMillis = durationMs,
        )
      }
      ChargeStatus.DISCHARGING -> {
        if (level <= 0 || currentMa < MIN_DISCHARGE_CURRENT_MA) return null
        val remainingMah = chargeCounterMah?.takeIf { it in 10.0..20_000.0 }
          ?: effectiveFullCapacityMah?.let { it.toDouble() * (level / 100.0) }
          ?: return null

        val durationMs = ((remainingMah / currentMa.toDouble()) * MILLIS_PER_HOUR).toLong()
        if (durationMs !in MIN_DURATION_MS..MAX_DISCHARGE_DURATION_MS) return null
        BatteryTimeEstimate(
          kind = BatteryEstimateKind.TIME_REMAINING,
          durationMillis = durationMs,
        )
      }
      else -> null
    }
  }
}
