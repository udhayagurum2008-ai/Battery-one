package com.batteryguard.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.batteryguard.app.data.ChargingHistoryRepository
import com.batteryguard.app.data.local.BatteryEventEntity
import com.batteryguard.app.data.local.ChargingSessionEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HistoryUiState(
  val sessions: List<ChargingSessionEntity> = emptyList(),
  val sessionEventsById: Map<Long, List<BatteryEventEntity>> = emptyMap(),
  val savedEventCount: Int = 0,
  val isLoading: Boolean = true,
)

class HistoryViewModel(
  private val repository: ChargingHistoryRepository,
) : ViewModel() {

  val uiState: StateFlow<HistoryUiState> = combine(
    repository.sessions,
    repository.eventCount,
    repository.sessionEvents,
  ) { sessions, count, sessionEvents ->
    HistoryUiState(
      sessions = sessions,
      sessionEventsById = sessionEvents.groupBy { it.sessionId ?: -1L },
      savedEventCount = count,
      isLoading = false,
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000),
    initialValue = HistoryUiState(),
  )

  fun clearHistory() {
    viewModelScope.launch {
      repository.clearAllHistory()
    }
  }

  class Factory(
    private val repository: ChargingHistoryRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      if (modelClass.isAssignableFrom(HistoryViewModel::class.java)) {
        return HistoryViewModel(repository) as T
      }
      throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
  }
}
