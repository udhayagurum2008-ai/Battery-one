package com.batteryguard.app.ui.health

import android.content.Context
import android.os.BatteryManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.batteryguard.app.data.AppSettingsPreferences
import com.batteryguard.app.data.AppSettingsState
import com.batteryguard.app.data.BatteryDataSource
import com.batteryguard.app.data.BatteryHealthCalculator
import com.batteryguard.app.data.ChargingHistoryRepository
import com.batteryguard.app.data.CsvHistoryExporter
import com.batteryguard.app.data.HealthAssessment
import com.batteryguard.app.data.ThemeMode
import com.batteryguard.app.data.local.HealthSampleEntity
import com.batteryguard.app.service.DailySummaryScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class HealthUiState(
  val settings: AppSettingsState = AppSettingsState(),
  val assessment: HealthAssessment = BatteryHealthCalculator.evaluateHealth(null, null, 0, true),
  val healthTrendSamples: List<HealthSampleEntity> = emptyList(),
)

class HealthViewModel(
  private val appContext: Context,
  private val settingsPreferences: AppSettingsPreferences,
  private val historyRepository: ChargingHistoryRepository,
  private val batteryDataSource: BatteryDataSource,
) : ViewModel() {

  val themeMode: StateFlow<ThemeMode> = settingsPreferences.state
    .map { it.themeMode }
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = settingsPreferences.readState().themeMode,
    )

  val uiState: StateFlow<HealthUiState> = combine(
    settingsPreferences.state,
    historyRepository.healthSamples,
  ) { state, trendSamples ->
    HealthUiState(
      settings = state,
      assessment = BatteryHealthCalculator.evaluateHealth(
        designCapacityMah = state.designCapacityMah,
        estimatedCapacityMah = state.estimatedCapacityMah,
        sampleCount = state.healthSampleCount,
        counterSupported = state.chargeCounterSupported,
      ),
      healthTrendSamples = trendSamples,
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000),
    initialValue = HealthUiState(),
  )

  init {
    sampleChargeCounterNow()
  }

  fun sampleChargeCounterNow() {
    viewModelScope.launch(Dispatchers.IO) {
      val manager = appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
      val chargeCounter = try {
        val value = manager?.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        if (value == null || value == Long.MIN_VALUE || value == Int.MIN_VALUE.toLong()) null else value
      } catch (_: Exception) {
        null
      }
      val currentLevel = batteryDataSource.readCurrentSnapshot().levelPercent
      val sample = settingsPreferences.recordHealthSample(
        chargeCounterMicroAh = chargeCounter,
        levelPercent = currentLevel,
        timestampMillis = System.currentTimeMillis(),
      )
      if (sample != null) {
        historyRepository.insertHealthSample(sample)
      }
    }
  }

  fun setThemeMode(mode: ThemeMode) {
    settingsPreferences.setThemeMode(mode)
  }

  fun setDesignCapacityMah(capacityMah: Int) {
    val changed = settingsPreferences.setDesignCapacityMah(capacityMah)
    if (changed) {
      viewModelScope.launch(Dispatchers.IO) {
        historyRepository.clearHealthSamples()
        sampleChargeCounterNow()
      }
    } else {
      sampleChargeCounterNow()
    }
  }

  fun setDailySummaryEnabled(enabled: Boolean) {
    settingsPreferences.setDailySummaryEnabled(enabled)
    val hour = settingsPreferences.readState().dailySummaryHour
    if (enabled) {
      DailySummaryScheduler.schedule(appContext, hour)
    } else {
      DailySummaryScheduler.cancel(appContext)
    }
  }

  fun setDailySummaryHour(hour: Int) {
    settingsPreferences.setDailySummaryHour(hour)
    if (settingsPreferences.readState().dailySummaryEnabled) {
      DailySummaryScheduler.schedule(appContext, hour)
    }
  }

  fun sendDailySummaryPreview() {
    viewModelScope.launch(Dispatchers.IO) {
      DailySummaryScheduler.postSummaryNotification(appContext)
    }
  }

  suspend fun getExportSessionCount(): Int = withContext(Dispatchers.IO) {
    historyRepository.getSessionCount()
  }

  suspend fun buildCsvExport(): Pair<Int, String> = withContext(Dispatchers.IO) {
    val sessions = historyRepository.getAllSessions()
    sessions.size to CsvHistoryExporter.toCsv(sessions)
  }

  override fun onCleared() {
    settingsPreferences.release()
    super.onCleared()
  }

  class Factory(
    private val appContext: Context,
    private val settingsPreferences: AppSettingsPreferences,
    private val historyRepository: ChargingHistoryRepository,
    private val batteryDataSource: BatteryDataSource,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      if (modelClass.isAssignableFrom(HealthViewModel::class.java)) {
        return HealthViewModel(
          appContext = appContext.applicationContext,
          settingsPreferences = settingsPreferences,
          historyRepository = historyRepository,
          batteryDataSource = batteryDataSource,
        ) as T
      }
      throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
  }
}
