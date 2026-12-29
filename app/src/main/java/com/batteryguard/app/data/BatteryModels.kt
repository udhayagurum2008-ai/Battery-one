package com.batteryguard.app.data

import androidx.annotation.StringRes

enum class ChargeStatus {
  CHARGING,
  DISCHARGING,
  FULL,
  NOT_CHARGING,
  UNKNOWN,
}

enum class PowerSource {
  AC,
  USB,
  WIRELESS,
  DOCK,
  BATTERY,
  UNKNOWN,
}

data class BatteryReading(
  val levelPercent: Int?,
  val temperatureCelsius: Float?,
  val voltageMv: Int?,
  val currentMa: Float?,
  val status: ChargeStatus,
  val powerSource: PowerSource,
  val updatedAtMillis: Long,
  val hardwareCycleCount: Int? = null,
  val powerWatts: Float? = null,
  val chargeCounterMicroAh: Long? = null,
) {
  val hasAnyData: Boolean
    get() = levelPercent != null ||
      temperatureCelsius != null ||
      voltageMv != null ||
      currentMa != null ||
      powerWatts != null ||
      status != ChargeStatus.UNKNOWN
}

sealed interface BatteryUiState {
  data object Loading : BatteryUiState
  data class Ready(val reading: BatteryReading) : BatteryUiState
  data class Error(@StringRes val messageResId: Int) : BatteryUiState
}
