package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AlertPreferences
import com.example.data.AndroidBatteryRepository
import com.example.data.AppSettingsPreferences
import com.example.data.ChargingHistoryRepository
import com.example.data.CyclePreferences
import com.example.data.ThemeMode
import com.example.data.UsageStatsReader
import com.example.data.local.BatteryGuardDatabase
import com.example.ui.BatteryGuardApp
import com.example.ui.alerts.AlertsViewModel
import com.example.ui.health.HealthViewModel
import com.example.ui.history.HistoryViewModel
import com.example.ui.home.HomeViewModel
import com.example.ui.theme.BatteryGuardTheme
import com.example.ui.usage.UsageViewModel

class MainActivity : ComponentActivity() {

  private val homeViewModel: HomeViewModel by viewModels {
    HomeViewModel.Factory(AndroidBatteryRepository(applicationContext))
  }

  private val usageViewModel: UsageViewModel by viewModels {
    val dao = BatteryGuardDatabase.getInstance(applicationContext).batteryHistoryDao()
    UsageViewModel.Factory(
      batteryDataSource = AndroidBatteryRepository(applicationContext),
      historyRepository = ChargingHistoryRepository(dao),
      cyclePreferences = CyclePreferences(applicationContext),
      usageStatsReader = UsageStatsReader(applicationContext),
    )
  }

  private val historyViewModel: HistoryViewModel by viewModels {
    val dao = BatteryGuardDatabase.getInstance(applicationContext).batteryHistoryDao()
    HistoryViewModel.Factory(ChargingHistoryRepository(dao))
  }

  private val alertsViewModel: AlertsViewModel by viewModels {
    AlertsViewModel.Factory(AlertPreferences(applicationContext))
  }

  private val healthViewModel: HealthViewModel by viewModels {
    val dao = BatteryGuardDatabase.getInstance(applicationContext).batteryHistoryDao()
    HealthViewModel.Factory(
      appContext = applicationContext,
      settingsPreferences = AppSettingsPreferences(applicationContext),
      historyRepository = ChargingHistoryRepository(dao),
      batteryDataSource = AndroidBatteryRepository(applicationContext),
    )
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      val themeMode by healthViewModel.themeMode.collectAsStateWithLifecycle()
      val useDarkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
      }

      BatteryGuardTheme(darkTheme = useDarkTheme) {
        BatteryGuardApp(
          homeViewModel = homeViewModel,
          usageViewModel = usageViewModel,
          historyViewModel = historyViewModel,
          alertsViewModel = alertsViewModel,
          healthViewModel = healthViewModel,
        )
      }
    }
  }
}
