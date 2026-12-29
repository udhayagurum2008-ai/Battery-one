package com.batteryguard.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.batteryguard.app.data.AlertPreferences
import com.batteryguard.app.data.AndroidBatteryRepository
import com.batteryguard.app.data.AppSettingsPreferences
import com.batteryguard.app.data.ChargingHistoryRepository
import com.batteryguard.app.data.CyclePreferences
import com.batteryguard.app.data.ThemeMode
import com.batteryguard.app.data.UsageStatsReader
import com.batteryguard.app.data.local.BatteryGuardDatabase
import com.batteryguard.app.ui.BatteryGuardApp
import com.batteryguard.app.ui.alerts.AlertsViewModel
import com.batteryguard.app.ui.health.HealthViewModel
import com.batteryguard.app.ui.history.HistoryViewModel
import com.batteryguard.app.ui.home.HomeViewModel
import com.batteryguard.app.ui.theme.BatteryGuardTheme
import com.batteryguard.app.ui.usage.UsageViewModel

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
