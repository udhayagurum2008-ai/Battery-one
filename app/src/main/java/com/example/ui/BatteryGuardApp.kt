package com.example.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.MonitorPreferences
import com.example.service.BatteryAlertNotifier
import com.example.service.BatteryMonitorService
import com.example.ui.alerts.ActiveAlarmBanner
import com.example.ui.alerts.AlertsScreen
import com.example.ui.alerts.AlertsViewModel
import com.example.ui.components.BackgroundMonitorCard
import com.example.ui.components.NotificationPermissionDialog
import com.example.ui.health.HealthScreen
import com.example.ui.health.HealthViewModel
import com.example.ui.history.HistoryScreen
import com.example.ui.history.HistoryViewModel
import com.example.ui.home.HomeScreen
import com.example.ui.home.HomeViewModel
import com.example.ui.usage.UsageScreen
import com.example.ui.usage.UsageViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppDestination {
  HOME,
  USAGE,
  HISTORY,
  ALERTS,
  HEALTH,
}

private enum class PendingNotificationAction {
  START_MONITOR,
  ENABLE_NOTIFICATIONS_ONLY,
  TEST_WARM,
  TEST_ALARM,
  ENABLE_DAILY_SUMMARY,
  PREVIEW_DAILY_SUMMARY,
}

@Composable
fun BatteryGuardApp(
  homeViewModel: HomeViewModel,
  usageViewModel: UsageViewModel,
  historyViewModel: HistoryViewModel,
  alertsViewModel: AlertsViewModel,
  healthViewModel: HealthViewModel,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }

  val isServiceRunning by BatteryMonitorService.isRunning.collectAsStateWithLifecycle()
  val alertSettings by alertsViewModel.settings.collectAsStateWithLifecycle()
  val activeAlarmTitle by BatteryAlertNotifier.activeAlarmTitle.collectAsStateWithLifecycle()

  var currentDestination by rememberSaveable { mutableStateOf(AppDestination.HOME) }
  var pendingNotifAction by rememberSaveable { mutableStateOf<PendingNotificationAction?>(null) }
  var notificationsGranted by rememberSaveable {
    mutableStateOf(hasNotificationPermission(context))
  }
  var monitorEnabledPref by rememberSaveable {
    mutableStateOf(MonitorPreferences(context).isMonitoringEnabled)
  }

  DisposableEffect(lifecycleOwner, context) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        notificationsGranted = hasNotificationPermission(context)
        val enabled = MonitorPreferences(context).isMonitoringEnabled
        monitorEnabledPref = enabled
        if (enabled && !BatteryMonitorService.isRunning.value) {
          BatteryMonitorService.start(context)
        }
        usageViewModel.refreshUsageStats()
        healthViewModel.sampleChargeCounterNow()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  val exportCsvLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("text/csv"),
  ) { uri: Uri? ->
    if (uri == null) return@rememberLauncherForActivityResult
    scope.launch {
      try {
        val (count, csv) = healthViewModel.buildCsvExport()
        withContext(Dispatchers.IO) {
          context.contentResolver.openOutputStream(uri)?.use { stream ->
            stream.write(csv.toByteArray(Charsets.UTF_8))
          } ?: error("Output stream unavailable")
        }
        snackbarHostState.showSnackbar(context.getString(R.string.export_success, count))
      } catch (_: Exception) {
        snackbarHostState.showSnackbar(context.getString(R.string.export_error))
      }
    }
  }

  val executeAction: (PendingNotificationAction) -> Unit = { action ->
    when (action) {
      PendingNotificationAction.START_MONITOR -> {
        monitorEnabledPref = true
        BatteryMonitorService.start(context)
      }
      PendingNotificationAction.ENABLE_NOTIFICATIONS_ONLY -> Unit
      PendingNotificationAction.TEST_WARM -> BatteryAlertNotifier.showTestWarm(context)
      PendingNotificationAction.TEST_ALARM -> BatteryAlertNotifier.showTestAlarm(context)
      PendingNotificationAction.ENABLE_DAILY_SUMMARY -> healthViewModel.setDailySummaryEnabled(true)
      PendingNotificationAction.PREVIEW_DAILY_SUMMARY -> healthViewModel.sendDailySummaryPreview()
    }
  }

  val notificationPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    notificationsGranted = granted
    val action = pendingNotifAction
    pendingNotifAction = null
    if (action == PendingNotificationAction.START_MONITOR) {
      monitorEnabledPref = true
      BatteryMonitorService.start(context)
    } else if (granted && action != null) {
      executeAction(action)
    }
  }

  val requestWithRationale: (PendingNotificationAction) -> Unit = { action ->
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission(context)) {
      pendingNotifAction = action
    } else {
      notificationsGranted = hasNotificationPermission(context)
      executeAction(action)
    }
  }

  val onStopMonitoringClick: () -> Unit = {
    monitorEnabledPref = false
    BatteryMonitorService.stop(context)
  }

  val onExportCsvClick: () -> Unit = {
    scope.launch {
      val (count, _) = healthViewModel.buildCsvExport()
      if (count == 0) {
        snackbarHostState.showSnackbar(context.getString(R.string.export_empty))
      } else {
        exportCsvLauncher.launch("battery_guard_history.csv")
      }
    }
  }

  val isMonitoringActive = isServiceRunning || monitorEnabledPref

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useNavRail = maxWidth >= 600.dp

    if (useNavRail) {
      Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
      ) { innerPadding ->
        Row(
          modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding),
        ) {
          NavigationRail(
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.testTag("navigation_rail"),
          ) {
            AppDestination.entries.forEach { dest ->
              val selected = currentDestination == dest
              NavigationRailItem(
                selected = selected,
                onClick = { currentDestination = dest },
                icon = { DestinationIcon(dest, selected) },
                label = { Text(stringResource(destinationLabelRes(dest))) },
                modifier = Modifier.testTag(destinationTag(dest)),
              )
            }
          }

          Box(modifier = Modifier.weight(1f)) {
            DestinationContent(
              destination = currentDestination,
              homeViewModel = homeViewModel,
              usageViewModel = usageViewModel,
              historyViewModel = historyViewModel,
              alertsViewModel = alertsViewModel,
              healthViewModel = healthViewModel,
              snackbarHostState = snackbarHostState,
              warmThresholdC = alertSettings.warmTempLimitC,
              hotThresholdC = alertSettings.hotTempLimitC,
              isMonitoringActive = isMonitoringActive,
              notificationsGranted = notificationsGranted,
              activeAlarmTitle = activeAlarmTitle,
              onStartMonitoring = { requestWithRationale(PendingNotificationAction.START_MONITOR) },
              onStopMonitoring = onStopMonitoringClick,
              onRequestNotifications = {
                requestWithRationale(PendingNotificationAction.ENABLE_NOTIFICATIONS_ONLY)
              },
              onOpenUsageAccessSettings = { openUsageAccessSettings(context) },
              onDismissAlarm = { BatteryAlertNotifier.dismissAlarm(context) },
              onTestWarmAlert = { requestWithRationale(PendingNotificationAction.TEST_WARM) },
              onTestLoudAlarm = { requestWithRationale(PendingNotificationAction.TEST_ALARM) },
              onExportCsvClick = onExportCsvClick,
              onPreviewSummaryClick = {
                requestWithRationale(PendingNotificationAction.PREVIEW_DAILY_SUMMARY)
              },
              onEnableSummaryToggle = { enabled ->
                if (enabled) {
                  requestWithRationale(PendingNotificationAction.ENABLE_DAILY_SUMMARY)
                } else {
                  healthViewModel.setDailySummaryEnabled(false)
                }
              },
              onNavigateHome = { currentDestination = AppDestination.HOME },
            )
          }
        }
      }
    } else {
      Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
          NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.testTag("navigation_bar"),
          ) {
            AppDestination.entries.forEach { dest ->
              val selected = currentDestination == dest
              NavigationBarItem(
                selected = selected,
                onClick = { currentDestination = dest },
                icon = { DestinationIcon(dest, selected) },
                label = { Text(stringResource(destinationLabelRes(dest))) },
                modifier = Modifier.testTag(destinationTag(dest)),
              )
            }
          }
        },
      ) { innerPadding ->
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding),
        ) {
          DestinationContent(
            destination = currentDestination,
            homeViewModel = homeViewModel,
            usageViewModel = usageViewModel,
            historyViewModel = historyViewModel,
            alertsViewModel = alertsViewModel,
            healthViewModel = healthViewModel,
            snackbarHostState = snackbarHostState,
            warmThresholdC = alertSettings.warmTempLimitC,
            hotThresholdC = alertSettings.hotTempLimitC,
            isMonitoringActive = isMonitoringActive,
            notificationsGranted = notificationsGranted,
            activeAlarmTitle = activeAlarmTitle,
            onStartMonitoring = { requestWithRationale(PendingNotificationAction.START_MONITOR) },
            onStopMonitoring = onStopMonitoringClick,
            onRequestNotifications = {
              requestWithRationale(PendingNotificationAction.ENABLE_NOTIFICATIONS_ONLY)
            },
            onOpenUsageAccessSettings = { openUsageAccessSettings(context) },
            onDismissAlarm = { BatteryAlertNotifier.dismissAlarm(context) },
            onTestWarmAlert = { requestWithRationale(PendingNotificationAction.TEST_WARM) },
            onTestLoudAlarm = { requestWithRationale(PendingNotificationAction.TEST_ALARM) },
            onExportCsvClick = onExportCsvClick,
            onPreviewSummaryClick = {
              requestWithRationale(PendingNotificationAction.PREVIEW_DAILY_SUMMARY)
            },
            onEnableSummaryToggle = { enabled ->
              if (enabled) {
                requestWithRationale(PendingNotificationAction.ENABLE_DAILY_SUMMARY)
              } else {
                healthViewModel.setDailySummaryEnabled(false)
              }
            },
            onNavigateHome = { currentDestination = AppDestination.HOME },
          )
        }
      }
    }
  }

  if (pendingNotifAction != null) {
    NotificationPermissionDialog(
      onContinue = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
          val action = pendingNotifAction
          pendingNotifAction = null
          if (action != null) executeAction(action)
        }
      },
      onDismiss = {
        pendingNotifAction = null
      },
    )
  }
}

@Composable
private fun DestinationIcon(destination: AppDestination, selected: Boolean) {
  val icon = when (destination) {
    AppDestination.HOME -> if (selected) Icons.Rounded.BatteryChargingFull else Icons.Outlined.BatteryStd
    AppDestination.USAGE -> if (selected) Icons.Rounded.BarChart else Icons.Outlined.BarChart
    AppDestination.HISTORY -> if (selected) Icons.Rounded.History else Icons.Outlined.History
    AppDestination.ALERTS -> if (selected) Icons.Rounded.NotificationsActive else Icons.Outlined.Notifications
    AppDestination.HEALTH -> if (selected) Icons.Rounded.HealthAndSafety else Icons.Outlined.HealthAndSafety
  }
  Icon(imageVector = icon, contentDescription = null)
}

private fun destinationLabelRes(destination: AppDestination): Int = when (destination) {
  AppDestination.HOME -> R.string.nav_home
  AppDestination.USAGE -> R.string.nav_usage
  AppDestination.HISTORY -> R.string.nav_history
  AppDestination.ALERTS -> R.string.nav_alerts
  AppDestination.HEALTH -> R.string.nav_health
}

private fun destinationTag(destination: AppDestination): String = when (destination) {
  AppDestination.HOME -> "nav_home_item"
  AppDestination.USAGE -> "nav_usage_item"
  AppDestination.HISTORY -> "nav_history_item"
  AppDestination.ALERTS -> "nav_alerts_item"
  AppDestination.HEALTH -> "nav_health_item"
}

@Composable
private fun DestinationContent(
  destination: AppDestination,
  homeViewModel: HomeViewModel,
  usageViewModel: UsageViewModel,
  historyViewModel: HistoryViewModel,
  alertsViewModel: AlertsViewModel,
  healthViewModel: HealthViewModel,
  snackbarHostState: SnackbarHostState,
  warmThresholdC: Int,
  hotThresholdC: Int,
  isMonitoringActive: Boolean,
  notificationsGranted: Boolean,
  activeAlarmTitle: String?,
  onStartMonitoring: () -> Unit,
  onStopMonitoring: () -> Unit,
  onRequestNotifications: () -> Unit,
  onOpenUsageAccessSettings: () -> Unit,
  onDismissAlarm: () -> Unit,
  onTestWarmAlert: () -> Unit,
  onTestLoudAlarm: () -> Unit,
  onExportCsvClick: () -> Unit,
  onPreviewSummaryClick: () -> Unit,
  onEnableSummaryToggle: (Boolean) -> Unit,
  onNavigateHome: () -> Unit,
) {
  when (destination) {
    AppDestination.HOME -> {
      HomeScreen(
        viewModel = homeViewModel,
        warmThresholdC = warmThresholdC,
        hotThresholdC = hotThresholdC,
        topBanner = {
          if (activeAlarmTitle != null) {
            ActiveAlarmBanner(
              title = activeAlarmTitle,
              onStopAlarm = onDismissAlarm,
            )
          }
        },
        monitorCard = {
          BackgroundMonitorCard(
            isMonitoringActive = isMonitoringActive,
            notificationsBlocked = !notificationsGranted,
            onStartClick = onStartMonitoring,
            onStopClick = onStopMonitoring,
          )
        },
      )
    }
    AppDestination.USAGE -> {
      UsageScreen(
        viewModel = usageViewModel,
        onOpenUsageAccessSettings = onOpenUsageAccessSettings,
        onNavigateBack = onNavigateHome,
      )
    }
    AppDestination.HISTORY -> {
      HistoryScreen(
        viewModel = historyViewModel,
        onNavigateBack = onNavigateHome,
      )
    }
    AppDestination.ALERTS -> {
      AlertsScreen(
        viewModel = alertsViewModel,
        isMonitoringActive = isMonitoringActive,
        notificationsGranted = notificationsGranted,
        activeAlarmTitle = activeAlarmTitle,
        onStartMonitoring = onStartMonitoring,
        onRequestNotifications = onRequestNotifications,
        onDismissAlarm = onDismissAlarm,
        onTestWarmAlert = onTestWarmAlert,
        onTestLoudAlarm = onTestLoudAlarm,
        onNavigateBack = onNavigateHome,
      )
    }
    AppDestination.HEALTH -> {
      HealthScreen(
        viewModel = healthViewModel,
        snackbarHostState = snackbarHostState,
        onExportCsvClick = onExportCsvClick,
        onPreviewSummaryClick = onPreviewSummaryClick,
        onEnableSummaryWithPermission = onEnableSummaryToggle,
        onNavigateBack = onNavigateHome,
      )
    }
  }
}

private fun openUsageAccessSettings(context: Context) {
  val appSpecificIntent = Intent(
    Settings.ACTION_USAGE_ACCESS_SETTINGS,
    Uri.parse("package:${context.packageName}"),
  ).apply {
    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
  }
  try {
    context.startActivity(appSpecificIntent)
  } catch (_: Exception) {
    try {
      context.startActivity(
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        },
      )
    } catch (_: Exception) {
      // Device does not expose Usage Access settings screen.
    }
  }
}

private fun hasNotificationPermission(context: Context): Boolean {
  return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.POST_NOTIFICATIONS,
    ) == PackageManager.PERMISSION_GRANTED
  } else {
    true
  }
}
