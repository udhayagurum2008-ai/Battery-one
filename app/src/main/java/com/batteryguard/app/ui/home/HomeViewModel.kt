package com.batteryguard.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.batteryguard.app.R
import com.batteryguard.app.data.BatteryDataSource
import com.batteryguard.app.data.BatteryUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

class HomeViewModel(
  private val repository: BatteryDataSource,
) : ViewModel() {

  private val _uiState = MutableStateFlow<BatteryUiState>(BatteryUiState.Loading)
  val uiState: StateFlow<BatteryUiState> = _uiState.asStateFlow()

  init {
    observeBattery()
  }

  private fun observeBattery() {
    viewModelScope.launch {
      repository.observeBatteryChanges()
        .catch {
          _uiState.value = BatteryUiState.Error(R.string.error_reading_battery)
        }
        .collect { reading ->
          _uiState.value = BatteryUiState.Ready(reading)
        }
    }
  }

  fun refresh() {
    try {
      val reading = repository.readCurrentSnapshot()
      _uiState.value = BatteryUiState.Ready(reading)
    } catch (_: Exception) {
      _uiState.value = BatteryUiState.Error(R.string.error_reading_battery)
    }
  }

  class Factory(
    private val repository: BatteryDataSource,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      if (modelClass.isAssignableFrom(HomeViewModel::class.java)) {
        return HomeViewModel(repository) as T
      }
      throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
  }
}
