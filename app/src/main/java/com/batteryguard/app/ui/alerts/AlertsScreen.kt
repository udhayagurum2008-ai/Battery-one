package com.batteryguard.app.ui.alerts

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.batteryguard.app.R
import com.batteryguard.app.data.AlertSettings
import com.batteryguard.app.ui.theme.BatteryGuardTheme
import com.batteryguard.app.ui.theme.JetBrainsMono
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertsScreen(
  viewModel: AlertsViewModel,
  isMonitoringActive: Boolean,
  notificationsGranted: Boolean,
  activeAlarmTitle: String?,
  onStartMonitoring: () -> Unit,
  onRequestNotifications: () -> Unit,
  onDismissAlarm: () -> Unit,
  onTestWarmAlert: () -> Unit,
  onTestLoudAlarm: () -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onNavigateBack)

  val settings by viewModel.settings.collectAsStateWithLifecycle()
  val statusColors = BatteryGuardTheme.statusColors

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.background,
          titleContentColor = MaterialTheme.colorScheme.onBackground,
        ),
        title = {
          Column {
            Text(
              text = stringResource(R.string.alerts_title),
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
              text = stringResource(R.string.alerts_subtitle),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .verticalScroll(rememberScrollState()),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .widthIn(max = 680.dp)
          .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        if (activeAlarmTitle != null) {
          ActiveAlarmBanner(
            title = activeAlarmTitle,
            onStopAlarm = onDismissAlarm,
          )
        }

        if (!notificationsGranted) {
          AlertNoticeBanner(
            title = stringResource(R.string.alerts_notif_off_title),
            body = stringResource(R.string.alerts_notif_off_body),
            actionLabel = stringResource(R.string.alerts_allow_notif_button),
            icon = Icons.Rounded.NotificationsOff,
            accentColor = statusColors.warm,
            containerColor = statusColors.warmContainer,
            onAction = onRequestNotifications,
            testTag = "alerts_allow_notif_banner",
          )
        } else if (!isMonitoringActive) {
          AlertNoticeBanner(
            title = stringResource(R.string.alerts_monitor_off_title),
            body = stringResource(R.string.alerts_monitor_off_body),
            actionLabel = stringResource(R.string.monitor_action_start),
            icon = Icons.Rounded.WarningAmber,
            accentColor = statusColors.discharging,
            containerColor = statusColors.dischargingContainer,
            onAction = onStartMonitoring,
            testTag = "alerts_start_monitor_banner",
          )
        }

        // Temperature protection card
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.surface,
          tonalElevation = 1.dp,
          modifier = Modifier
            .fillMaxWidth()
            .border(
              1.dp,
              MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
              MaterialTheme.shapes.medium,
            )
            .testTag("alerts_temp_card"),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Box(
                modifier = Modifier
                  .size(36.dp)
                  .background(statusColors.warmContainer, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Rounded.Thermostat,
                  contentDescription = null,
                  tint = statusColors.warm,
                  modifier = Modifier.size(20.dp),
                )
              }
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = stringResource(R.string.alerts_temp_section_title),
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = stringResource(R.string.alerts_temp_section_desc),
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            TemperatureLimitControl(
              label = stringResource(R.string.alerts_warm_label),
              description = stringResource(R.string.alerts_warm_desc),
              valueC = settings.warmTempLimitC,
              enabled = settings.warmTempEnabled,
              range = AlertSettings.MIN_WARM_TEMP_C..AlertSettings.MAX_WARM_TEMP_C,
              accentColor = statusColors.warm,
              onToggle = viewModel::setWarmEnabled,
              onValueChange = viewModel::setWarmLimitC,
              tagPrefix = "warm_limit",
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            TemperatureLimitControl(
              label = stringResource(R.string.alerts_hot_label),
              description = stringResource(R.string.alerts_hot_desc),
              valueC = settings.hotTempLimitC,
              enabled = settings.hotTempEnabled,
              range = AlertSettings.MIN_HOT_TEMP_C..AlertSettings.MAX_HOT_TEMP_C,
              accentColor = statusColors.hot,
              onToggle = viewModel::setHotEnabled,
              onValueChange = viewModel::setHotLimitC,
              tagPrefix = "hot_limit",
            )

            if (settings.warmTempLimitC != AlertSettings.DEFAULT_WARM_TEMP_C ||
              settings.hotTempLimitC != AlertSettings.DEFAULT_HOT_TEMP_C
            ) {
              TextButton(
                onClick = viewModel::resetTemperatureLimits,
                modifier = Modifier
                  .align(Alignment.End)
                  .testTag("reset_temp_limits_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.RestartAlt,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = stringResource(R.string.alerts_reset_defaults))
              }
            }
          }
        }

        // Charge level alarms card
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.surface,
          tonalElevation = 1.dp,
          modifier = Modifier
            .fillMaxWidth()
            .border(
              1.dp,
              MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
              MaterialTheme.shapes.medium,
            )
            .testTag("alerts_charge_card"),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Box(
                modifier = Modifier
                  .size(36.dp)
                  .background(statusColors.chargingContainer, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Rounded.BatteryChargingFull,
                  contentDescription = null,
                  tint = statusColors.charging,
                  modifier = Modifier.size(20.dp),
                )
              }
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = stringResource(R.string.alerts_charge_section_title),
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = stringResource(R.string.alerts_charge_section_desc),
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            ChargeLimitControl(
              label = stringResource(R.string.alerts_charge_limit_label),
              description = stringResource(R.string.alerts_charge_limit_desc),
              valuePercent = settings.chargeLimitPercent,
              enabled = settings.chargeLimitEnabled,
              accentColor = statusColors.charging,
              onToggle = viewModel::setChargeLimitEnabled,
              onValueChange = viewModel::setChargeLimitPercent,
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            ChargeAlarmRow(
              title = stringResource(R.string.alerts_100_label),
              description = stringResource(R.string.alerts_100_desc),
              checked = settings.charge100Enabled,
              onCheckedChange = viewModel::setCharge100Enabled,
              testTag = "switch_charge_100",
            )
          }
        }

        // Test notification preview card
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.surface,
          tonalElevation = 1.dp,
          modifier = Modifier
            .fillMaxWidth()
            .border(
              1.dp,
              MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
              MaterialTheme.shapes.medium,
            )
            .testTag("alerts_test_card"),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Rounded.VolumeUp,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = stringResource(R.string.alerts_test_section_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
            Text(
              text = stringResource(R.string.alerts_test_section_desc),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              FilledTonalButton(
                onClick = onTestWarmAlert,
                modifier = Modifier
                  .weight(1f)
                  .testTag("test_warm_alert_button"),
              ) {
                Text(text = stringResource(R.string.alerts_test_warm_button))
              }
              Button(
                onClick = onTestLoudAlarm,
                colors = ButtonDefaults.buttonColors(
                  containerColor = statusColors.hot,
                  contentColor = MaterialTheme.colorScheme.onError,
                ),
                modifier = Modifier
                  .weight(1f)
                  .testTag("test_loud_alarm_button"),
              ) {
                Text(text = stringResource(R.string.alerts_test_alarm_button))
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(12.dp))
      }
    }
  }
}

@Composable
fun ActiveAlarmBanner(
  title: String,
  onStopAlarm: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val statusColors = BatteryGuardTheme.statusColors
  Surface(
    shape = MaterialTheme.shapes.medium,
    color = statusColors.hotContainer,
    modifier = modifier
      .fillMaxWidth()
      .border(1.dp, statusColors.hot.copy(alpha = 0.5f), MaterialTheme.shapes.medium)
      .testTag("active_alarm_banner"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f),
      ) {
        Icon(
          imageVector = Icons.Rounded.NotificationsActive,
          contentDescription = null,
          tint = statusColors.hot,
          modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = statusColors.hot,
        )
      }
      Spacer(modifier = Modifier.width(8.dp))
      Button(
        onClick = onStopAlarm,
        colors = ButtonDefaults.buttonColors(
          containerColor = statusColors.hot,
          contentColor = Color.White,
        ),
        modifier = Modifier.testTag("stop_alarm_button"),
      ) {
        Text(text = stringResource(R.string.alerts_active_alarm_stop))
      }
    }
  }
}

@Composable
private fun AlertNoticeBanner(
  title: String,
  body: String,
  actionLabel: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  accentColor: Color,
  containerColor: Color,
  onAction: () -> Unit,
  testTag: String,
) {
  Surface(
    shape = MaterialTheme.shapes.medium,
    color = containerColor.copy(alpha = 0.72f),
    modifier = Modifier
      .fillMaxWidth()
      .border(1.dp, accentColor.copy(alpha = 0.3f), MaterialTheme.shapes.medium)
      .testTag(testTag),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          color = accentColor,
        )
      }
      Text(
        text = body,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
      FilledTonalButton(
        onClick = onAction,
        modifier = Modifier.align(Alignment.End),
      ) {
        Text(text = actionLabel)
      }
    }
  }
}

@Composable
private fun TemperatureLimitControl(
  label: String,
  description: String,
  valueC: Int,
  enabled: Boolean,
  range: IntRange,
  accentColor: Color,
  onToggle: (Boolean) -> Unit,
  onValueChange: (Int) -> Unit,
  tagPrefix: String,
) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = label,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = description,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Spacer(modifier = Modifier.width(12.dp))
      Switch(
        checked = enabled,
        onCheckedChange = onToggle,
        modifier = Modifier.testTag("${tagPrefix}_switch"),
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(
        onClick = { onValueChange((valueC - 1).coerceIn(range)) },
        enabled = enabled && valueC > range.first,
        modifier = Modifier.testTag("${tagPrefix}_decrease"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Remove,
          contentDescription = stringResource(R.string.alerts_decrease_cd, label),
          modifier = Modifier.size(20.dp),
        )
      }

      Slider(
        value = valueC.toFloat(),
        onValueChange = { onValueChange(it.roundToInt()) },
        valueRange = range.first.toFloat()..range.last.toFloat(),
        enabled = enabled,
        colors = SliderDefaults.colors(
          thumbColor = accentColor,
          activeTrackColor = accentColor,
        ),
        modifier = Modifier
          .weight(1f)
          .testTag("${tagPrefix}_slider"),
      )

      IconButton(
        onClick = { onValueChange((valueC + 1).coerceIn(range)) },
        enabled = enabled && valueC < range.last,
        modifier = Modifier.testTag("${tagPrefix}_increase"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Add,
          contentDescription = stringResource(R.string.alerts_increase_cd, label),
          modifier = Modifier.size(20.dp),
        )
      }

      Text(
        text = stringResource(R.string.alerts_limit_value_c, valueC),
        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
        color = if (enabled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
          .padding(start = 4.dp)
          .testTag("${tagPrefix}_value"),
      )
    }
  }
}

@Composable
private fun ChargeAlarmRow(
  title: String,
  description: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = description,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Spacer(modifier = Modifier.width(12.dp))
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(testTag),
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChargeLimitControl(
  label: String,
  description: String,
  valuePercent: Int,
  enabled: Boolean,
  accentColor: Color,
  onToggle: (Boolean) -> Unit,
  onValueChange: (Int) -> Unit,
) {
  val range = AlertSettings.MIN_CHARGE_LIMIT_PERCENT..AlertSettings.MAX_CHARGE_LIMIT_PERCENT
  val presets = listOf(70, 80, 85, 90)

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = label,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = description,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Spacer(modifier = Modifier.width(12.dp))
      Switch(
        checked = enabled,
        onCheckedChange = onToggle,
        modifier = Modifier.testTag("switch_charge_limit"),
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(
        onClick = { onValueChange((valuePercent - 5).coerceIn(range)) },
        enabled = enabled && valuePercent > range.first,
        modifier = Modifier.testTag("charge_limit_decrease"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Remove,
          contentDescription = stringResource(R.string.alerts_decrease_cd, label),
          modifier = Modifier.size(20.dp),
        )
      }

      Slider(
        value = valuePercent.toFloat(),
        onValueChange = { onValueChange(it.roundToInt()) },
        valueRange = range.first.toFloat()..range.last.toFloat(),
        enabled = enabled,
        colors = SliderDefaults.colors(
          thumbColor = accentColor,
          activeTrackColor = accentColor,
        ),
        modifier = Modifier
          .weight(1f)
          .testTag("charge_limit_slider"),
      )

      IconButton(
        onClick = { onValueChange((valuePercent + 5).coerceIn(range)) },
        enabled = enabled && valuePercent < range.last,
        modifier = Modifier.testTag("charge_limit_increase"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Add,
          contentDescription = stringResource(R.string.alerts_increase_cd, label),
          modifier = Modifier.size(20.dp),
        )
      }

      Text(
        text = stringResource(R.string.alerts_charge_limit_value, valuePercent),
        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
        color = if (enabled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
          .padding(start = 4.dp)
          .testTag("charge_limit_value"),
      )
    }

    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      presets.forEach { preset ->
        FilterChip(
          selected = valuePercent == preset,
          enabled = enabled,
          onClick = { onValueChange(preset) },
          label = { Text(text = "$preset%") },
          modifier = Modifier.testTag("charge_limit_preset_$preset"),
        )
      }
    }
  }
}
