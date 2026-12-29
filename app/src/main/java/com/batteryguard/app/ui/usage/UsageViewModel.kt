package com.batteryguard.app.ui.usage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.batteryguard.app.data.AppUsageEstimate
import com.batteryguard.app.data.BatteryDataSource
import com.batteryguard.app.data.ChargingHistoryRepository
import com.batteryguard.app.data.CyclePreferences
import com.batteryguard.app.data.DailyUsagePoint
import com.batteryguard.app.data.TodayUsageSnapshot
import com.batteryguard.app.data.UsageAnalyticsCalculator
import com.batteryguard.app.data.UsageStatsReader
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class UsageUiState(
  val hardwareCycleCount: Int? = null,
  val totalPercentChargedSinceInstall: Int = 0,
  val sevenDayPoints: List<DailyUsagePoint> = emptyList(),
  val batteryUsedTodayPercent: Int? = null,
  val timesChargedToday: Int = 0,
  val hasUsageAccess: Boolean = false,
  val screenOnTimeMillis: Long? = null,
  val appEstimates: List<AppUsageEstimate> = emptyList(),
  val isLoading: Boolean = true,
) {
  val cyclesSinceInstall: Float
    get() = totalPercentChargedSinceInstall / 100f
}

class UsageViewModel(
  private val batteryDataSource: BatteryDataSource,
  private val historyRepository: ChargingHistoryRepository,
  private val cyclePreferences: CyclePreferences,
  private val usageStatsReader: UsageStatsReader,
) : ViewModel() {

  private val todayUsageSnapshot = MutableStateFlow(
    TodayUsageSnapshot(
      hasUsageAccess = usageStatsReader.hasUsageAccess(),
      screenOnTimeMillis = null,
      appScreenTimesMs = emptyMap(),
      appLabels = emptyMap(),
    ),
  )

  private val sevenDayStartMillis: Long = Calendar.getInstance().apply {
    timeInMillis = UsageAnalyticsCalculator.startOfDayMillis(System.currentTimeMillis())
    add(Calendar.DAY_OF_YEAR, -6)
  }.timeInMillis

  // Query one extra day back so drops spanning midnight into the oldest visible day are captured.
  private val eventsQueryStartMillis: Long = sevenDayStartMillis - 24L * 60L * 60L * 1000L

  val uiState: StateFlow<UsageUiState> = combine(
    batteryDataSource.observeBatteryChanges(),
    cyclePreferences.totalPercentCharged,
    historyRepository.observeEventsSince(eventsQueryStartMillis),
    historyRepository.observeSessionsSince(sevenDayStartMillis),
    todayUsageSnapshot,
  ) { reading, totalChargedPct, events, sessions, usageSnapshot ->
    val now = System.currentTimeMillis()
    val dailyPoints = UsageAnalyticsCalculator.computeSevenDayUsage(
      events = events,
      sessions = sessions,
      nowMillis = now,
    )
    val todayPoint = dailyPoints.lastOrNull()
    val usedToday = todayPoint?.batteryPercentUsed
    val appEstimates = if (usageSnapshot.hasUsageAccess) {
      UsageAnalyticsCalculator.computeAppEstimates(
        rawScreenTimesMs = usageSnapshot.appScreenTimesMs,
        appLabels = usageSnapshot.appLabels,
        batteryUsedTodayPercent = usedToday,
      )
    } else {
      emptyList()
    }

    UsageUiState(
      hardwareCycleCount = reading.hardwareCycleCount,
      totalPercentChargedSinceInstall = totalChargedPct,
      sevenDayPoints = dailyPoints,
      batteryUsedTodayPercent = usedToday,
      timesChargedToday = todayPoint?.timesCharged ?: 0,
      hasUsageAccess = usageSnapshot.hasUsageAccess,
      screenOnTimeMillis = usageSnapshot.screenOnTimeMillis,
      appEstimates = appEstimates,
      isLoading = false,
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000),
    initialValue = UsageUiState(),
  )

  init {
    refreshUsageStats()
  }

  fun refreshUsageStats() {
    viewModelScope.launch {
      val snapshot = withContext(Dispatchers.IO) {
        usageStatsReader.readTodayUsage()
      }
      todayUsageSnapshot.value = snapshot
    }
  }

  override fun onCleared() {
    cyclePreferences.release()
    super.onCleared()
  }

  class Factory(
    private val batteryDataSource: BatteryDataSource,
    private val historyRepository: ChargingHistoryRepository,
    private val cyclePreferences: CyclePreferences,
    private val usageStatsReader: UsageStatsReader,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      if (modelClass.isAssignableFrom(UsageViewModel::class.java)) {
        return UsageViewModel(
          batteryDataSource = batteryDataSource,
          historyRepository = historyRepository,
          cyclePreferences = cyclePreferences,
          usageStatsReader = usageStatsReader,
        ) as T
      }
      throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
  }
}
