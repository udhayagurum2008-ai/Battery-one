package com.batteryguard.app.ui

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
import androidx.compose.material3.SnackbarHost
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.batteryguard.app.R
import com.batteryguard.app.data.MonitorPreferences
import com.batteryguard.app.service.BatteryAlertNotifier
import com.batteryguard.app.service.BatteryMonitorService
import com.batteryguard.app.ui.alerts.ActiveAlarmBanner
import com.batteryguard.app.ui.alerts.AlertsScreen
import com.batteryguard.app.ui.alerts.AlertsViewModel
import com.batteryguard.app.ui.components.BackgroundMonitorCard
import com.batteryguard.app.ui.components.NotificationPermissionDialog
import com.batteryguard.app.ui.health.HealthScreen
import com.batteryguard.app.ui.health.HealthViewModel
import com.batteryguard.app.ui.history.HistoryScreen
import com.batteryguard.app.ui.history.HistoryViewModel
import com.batteryguard.app.ui.home.HomeScreen
import com.batteryguard.app.ui.home.HomeViewModel
import com.batteryguard.app.ui.usage.UsageScreen
import com.batteryguard.app.ui.usage.UsageViewModel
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
  val resources = LocalResources.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }

  val isServiceRunning by BatteryMonitorService.isRunning.collectAsStateWithLifecycle()
  val alertSettings by alertsViewModel.settings.collectAsStateWithLifecycle()
  val healthUiState by healthViewModel.uiState.collectAsStateWithLifecycle()
  val activeAlarmTitle by BatteryAlertNotifier.activeAlarmTitle.collectAsStateWithLifecycle()
  val activeAlarmId by BatteryAlertNotifier.activeAlarmId.collectAsStateWithLifecycle()
  val activeAlarmCount by BatteryAlertNotifier.activeAlarmCount.collectAsStateWithLifecycle()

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
        val notifOk = hasNotificationPermission(context)
        notificationsGranted = notifOk
        val enabled = MonitorPreferences(context).isMonitoringEnabled
        if (enabled && !BatteryMonitorService.isRunning.value) {
          val started = BatteryMonitorService.start(context)
          monitorEnabledPref = started
          if (!started) {
            scope.launch {
              snackbarHostState.showSnackbar(resources.getString(R.string.monitor_start_failed))
            }
          }
        } else {
          monitorEnabledPref = enabled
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
        if (count == 0) {
          snackbarHostState.showSnackbar(resources.getString(R.string.export_empty))
          return@launch
        }
        withContext(Dispatchers.IO) {
          context.contentResolver.openOutputStream(uri)?.use { stream ->
            stream.write(csv.toByteArray(Charsets.UTF_8))
          } ?: error("Output stream unavailable")
        }
        snackbarHostState.showSnackbar(resources.getString(R.string.export_success, count))
      } catch (_: Exception) {
        snackbarHostState.showSnackbar(resources.getString(R.string.export_error))
      }
    }
  }

  val startMonitorSafely: () -> Unit = {
    val started = BatteryMonitorService.start(context)
    monitorEnabledPref = started
    if (!started) {
      scope.launch {
        snackbarHostState.showSnackbar(resources.getString(R.string.monitor_start_failed))
      }
    }
  }

  val executeAction: (PendingNotificationAction) -> Unit = { action ->
    when (action) {
      PendingNotificationAction.START_MONITOR -> startMonitorSafely()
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
    val notifAllowed = granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    notificationsGranted = notifAllowed
    val action = pendingNotifAction
    pendingNotifAction = null
    if (notifAllowed && action != null) {
      executeAction(action)
    } else if (action == PendingNotificationAction.START_MONITOR) {
      monitorEnabledPref = false
      scope.launch {
        snackbarHostState.showSnackbar(resources.getString(R.string.notif_permission_denied_monitor))
      }
    } else if (action != null) {
      scope.launch {
        snackbarHostState.showSnackbar(resources.getString(R.string.notif_permission_denied_generic))
      }
    }
  }

  val requestWithRationale: (PendingNotificationAction) -> Unit = { action ->
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasRuntimeNotificationPermission(context)) {
      pendingNotifAction = action
    } else {
      val notifAllowed = hasNotificationPermission(context)
      notificationsGranted = notifAllowed
      if (!notifAllowed && action == PendingNotificationAction.START_MONITOR) {
        scope.launch {
          snackbarHostState.showSnackbar(resources.getString(R.string.notif_permission_denied_monitor))
        }
      } else if (!notifAllowed) {
        scope.launch {
          snackbarHostState.showSnackbar(resources.getString(R.string.notif_permission_denied_generic))
        }
      } else {
        executeAction(action)
      }
    }
  }

  val onStopMonitoringClick: () -> Unit = {
    monitorEnabledPref = false
    BatteryMonitorService.stop(context)
  }

  val onExportCsvClick: () -> Unit = {
    scope.launch {
      // Only query session count before opening the document picker; build CSV once when writing.
      val count = healthViewModel.getExportSessionCount()
      if (count == 0) {
        snackbarHostState.showSnackbar(resources.getString(R.string.export_empty))
      } else {
        exportCsvLauncher.launch("battery_guard_history.csv")
      }
    }
  }

  val isMonitoringActive = isServiceRunning || monitorEnabledPref
  val onDismissActiveAlarm: () -> Unit = {
    BatteryAlertNotifier.dismissAlarm(context, activeAlarmId)
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useNavRail = maxWidth >= 600.dp

    if (useNavRail) {
      Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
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
              warmThresholdC = alertSettings.warmTempLimitC,
              hotThresholdC = alertSettings.hotTempLimitC,
              designCapacityMah = healthUiState.settings.designCapacityMah,
              estimatedCapacityMah = healthUiState.settings.estimatedCapacityMah,
              isMonitoringActive = isMonitoringActive,
              notificationsGranted = notificationsGranted,
              activeAlarmTitle = activeAlarmTitle,
              activeAlarmCount = activeAlarmCount,
              onStartMonitoring = { requestWithRationale(PendingNotificationAction.START_MONITOR) },
              onStopMonitoring = onStopMonitoringClick,
              onRequestNotifications = {
                requestWithRationale(PendingNotificationAction.ENABLE_NOTIFICATIONS_ONLY)
              },
              onOpenUsageAccessSettings = { openUsageAccessSettings(context) },
              onDismissAlarm = onDismissActiveAlarm,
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
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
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
            warmThresholdC = alertSettings.warmTempLimitC,
            hotThresholdC = alertSettings.hotTempLimitC,
            designCapacityMah = healthUiState.settings.designCapacityMah,
            estimatedCapacityMah = healthUiState.settings.estimatedCapacityMah,
            isMonitoringActive = isMonitoringActive,
            notificationsGranted = notificationsGranted,
            activeAlarmTitle = activeAlarmTitle,
            activeAlarmCount = activeAlarmCount,
            onStartMonitoring = { requestWithRationale(PendingNotificationAction.START_MONITOR) },
            onStopMonitoring = onStopMonitoringClick,
            onRequestNotifications = {
              requestWithRationale(PendingNotificationAction.ENABLE_NOTIFICATIONS_ONLY)
            },
            onOpenUsageAccessSettings = { openUsageAccessSettings(context) },
            onDismissAlarm = onDismissActiveAlarm,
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
  warmThresholdC: Int,
  hotThresholdC: Int,
  designCapacityMah: Int?,
  estimatedCapacityMah: Int?,
  isMonitoringActive: Boolean,
  notificationsGranted: Boolean,
  activeAlarmTitle: String?,
  activeAlarmCount: Int,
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
  val formattedAlarmTitle = if (activeAlarmTitle != null && activeAlarmCount > 1) {
    "$activeAlarmTitle (+${activeAlarmCount - 1})"
  } else {
    activeAlarmTitle
  }

  when (destination) {
    AppDestination.HOME -> {
      HomeScreen(
        viewModel = homeViewModel,
        warmThresholdC = warmThresholdC,
        hotThresholdC = hotThresholdC,
        designCapacityMah = designCapacityMah,
        estimatedCapacityMah = estimatedCapacityMah,
        topBanner = {
          if (formattedAlarmTitle != null) {
            ActiveAlarmBanner(
              title = formattedAlarmTitle,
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
        activeAlarmTitle = formattedAlarmTitle,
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

private fun hasRuntimeNotificationPermission(context: Context): Boolean {
  return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
    ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.POST_NOTIFICATIONS,
    ) == PackageManager.PERMISSION_GRANTED
}

private fun hasNotificationPermission(context: Context): Boolean {
  return hasRuntimeNotificationPermission(context) &&
    NotificationManagerCompat.from(context).areNotificationsEnabled()
}
