package com.batteryguard.app.ui.alerts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.batteryguard.app.data.AlertPreferences
import com.batteryguard.app.data.AlertSettings
import kotlinx.coroutines.flow.StateFlow

class AlertsViewModel(
  private val preferences: AlertPreferences,
) : ViewModel() {

  val settings: StateFlow<AlertSettings> = preferences.settings

  fun setWarmEnabled(enabled: Boolean) = preferences.setWarmEnabled(enabled)
  fun setHotEnabled(enabled: Boolean) = preferences.setHotEnabled(enabled)
  fun setWarmLimitC(value: Int) = preferences.setWarmLimitC(value)
  fun setHotLimitC(value: Int) = preferences.setHotLimitC(value)
  fun resetTemperatureLimits() = preferences.resetTemperatureLimits()
  fun setChargeLimitEnabled(enabled: Boolean) = preferences.setChargeLimitEnabled(enabled)
  fun setChargeLimitPercent(percent: Int) = preferences.setChargeLimitPercent(percent)
  fun setCharge100Enabled(enabled: Boolean) = preferences.setCharge100Enabled(enabled)

  override fun onCleared() {
    preferences.release()
    super.onCleared()
  }

  class Factory(
    private val preferences: AlertPreferences,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      if (modelClass.isAssignableFrom(AlertsViewModel::class.java)) {
        return AlertsViewModel(preferences) as T
      }
      throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
  }
}
