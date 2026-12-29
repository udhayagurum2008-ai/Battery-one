package com.batteryguard.app.data

import kotlin.math.roundToInt

enum class HealthRating {
  COLLECTING_DATA,
  EXCELLENT,
  GOOD,
  FAIR,
  POOR,
}

data class HealthAssessment(
  val designCapacityMah: Int?,
  val estimatedCapacityMah: Int?,
  val healthPercent: Float?,
  val rating: HealthRating,
  val sampleCount: Int,
  val requiredSamples: Int,
  val counterSupported: Boolean,
)

object BatteryHealthCalculator {
  const val REQUIRED_HEALTH_SAMPLES = 3
  const val MIN_LEVEL_FOR_SAMPLE = 50

  fun estimateFullCapacityMah(
    chargeCounterMicroAh: Long?,
    levelPercent: Int?,
    designCapacityMah: Int?,
  ): Int? {
    if (chargeCounterMicroAh == null || chargeCounterMicroAh <= 0L) return null
    if (chargeCounterMicroAh == Long.MIN_VALUE || chargeCounterMicroAh == Int.MIN_VALUE.toLong()) return null
    if (levelPercent == null || levelPercent !in MIN_LEVEL_FOR_SAMPLE..100) return null

    val fullMah = (chargeCounterMicroAh / 1000.0) / (levelPercent / 100.0)
    val isPlausible = if (designCapacityMah != null && designCapacityMah > 0) {
      fullMah in (designCapacityMah * 0.25)..(designCapacityMah * 1.35)
    } else {
      fullMah in 500.0..20_000.0
    }
    return if (isPlausible) fullMah.roundToInt() else null
  }

  fun evaluateHealth(
    designCapacityMah: Int?,
    estimatedCapacityMah: Int?,
    sampleCount: Int,
    counterSupported: Boolean,
  ): HealthAssessment {
    if (designCapacityMah == null ||
      designCapacityMah <= 0 ||
      estimatedCapacityMah == null ||
      sampleCount < REQUIRED_HEALTH_SAMPLES
    ) {
      return HealthAssessment(
        designCapacityMah = designCapacityMah,
        estimatedCapacityMah = if (sampleCount >= REQUIRED_HEALTH_SAMPLES) estimatedCapacityMah else null,
        healthPercent = null,
        rating = HealthRating.COLLECTING_DATA,
        sampleCount = sampleCount,
        requiredSamples = REQUIRED_HEALTH_SAMPLES,
        counterSupported = counterSupported,
      )
    }

    val rawPercent = (estimatedCapacityMah.toFloat() / designCapacityMah.toFloat()) * 100f
    val rating = when {
      rawPercent >= 90f -> HealthRating.EXCELLENT
      rawPercent >= 80f -> HealthRating.GOOD
      rawPercent >= 70f -> HealthRating.FAIR
      else -> HealthRating.POOR
    }

    return HealthAssessment(
      designCapacityMah = designCapacityMah,
      estimatedCapacityMah = estimatedCapacityMah,
      healthPercent = rawPercent.coerceIn(0f, 150f),
      rating = rating,
      sampleCount = sampleCount,
      requiredSamples = REQUIRED_HEALTH_SAMPLES,
      counterSupported = counterSupported,
    )
  }
}
