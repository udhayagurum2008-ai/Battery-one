package com.batteryguard.app.ui.usage

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.batteryguard.app.R
import com.batteryguard.app.data.AppUsageEstimate
import com.batteryguard.app.ui.home.BatteryFormatters
import com.batteryguard.app.ui.theme.BatteryGuardTheme
import com.batteryguard.app.ui.theme.JetBrainsMono
import com.batteryguard.app.ui.theme.TelemetryNumberMedium
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UsageScreen(
  viewModel: UsageViewModel,
  onOpenUsageAccessSettings: () -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onNavigateBack)

  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val statusColors = BatteryGuardTheme.statusColors
  var showUsagePermDialog by rememberSaveable { mutableStateOf(false) }
  val unavailable = stringResource(R.string.value_not_available)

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
              text = stringResource(R.string.usage_title),
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
              text = stringResource(R.string.usage_subtitle),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
        actions = {
          IconButton(
            onClick = viewModel::refreshUsageStats,
            modifier = Modifier.testTag("usage_refresh_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Refresh,
              contentDescription = stringResource(R.string.usage_refresh_cd),
              modifier = Modifier.size(22.dp),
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
          .widthIn(max = 720.dp)
          .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        // Cycle Count Card
        CycleCountCard(
          hardwareCycleCount = uiState.hardwareCycleCount,
          totalPercentCharged = uiState.totalPercentChargedSinceInstall,
          cyclesSinceInstall = uiState.cyclesSinceInstall,
        )

        Text(
          text = stringResource(R.string.usage_today_section_title),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onBackground,
          modifier = Modifier.padding(start = 4.dp),
        )

        // Today summary stats row
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          val usedText = uiState.batteryUsedTodayPercent?.let { "$it%" } ?: unavailable
          CompactStatCard(
            label = stringResource(R.string.usage_stat_used_today),
            value = usedText,
            subtitle = stringResource(R.string.usage_stat_used_sub),
            icon = Icons.Rounded.BatteryStd,
            accentColor = statusColors.discharging,
            isUnavailable = uiState.batteryUsedTodayPercent == null,
            testTag = "usage_stat_used",
            modifier = Modifier.weight(1f),
          )
          CompactStatCard(
            label = stringResource(R.string.usage_stat_times_charged),
            value = uiState.timesChargedToday.toString(),
            subtitle = stringResource(R.string.usage_stat_charged_sub),
            icon = Icons.Rounded.BatteryChargingFull,
            accentColor = statusColors.charging,
            isUnavailable = false,
            testTag = "usage_stat_charged",
            modifier = Modifier.weight(1f),
          )
        }

        val screenOnText = uiState.screenOnTimeMillis?.let { formatDurationReadable(it) } ?: unavailable
        CompactStatCard(
          label = stringResource(R.string.usage_stat_screen_on),
          value = screenOnText,
          subtitle = if (uiState.hasUsageAccess) {
            stringResource(R.string.usage_stat_screen_sub_usage)
          } else {
            stringResource(R.string.usage_stat_screen_sub_missing)
          },
          icon = Icons.Rounded.PhoneAndroid,
          accentColor = MaterialTheme.colorScheme.primary,
          isUnavailable = uiState.screenOnTimeMillis == null,
          testTag = "usage_stat_screen_on",
        )

        // 7-day chart card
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
            .testTag("usage_7day_chart_card"),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Box(
                modifier = Modifier
                  .size(34.dp)
                  .background(
                    MaterialTheme.colorScheme.primaryContainer,
                    RoundedCornerShape(10.dp),
                  ),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Rounded.BarChart,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp),
                )
              }
              Spacer(modifier = Modifier.width(10.dp))
              Column {
                Text(
                  text = stringResource(R.string.usage_chart_title),
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = stringResource(R.string.usage_chart_subtitle),
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Spacer(modifier = Modifier.height(6.dp))
            SevenDayUsageChart(points = uiState.sevenDayPoints)
          }
        }

        // Estimated App Battery Use Card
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
            .testTag("usage_apps_card"),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
              ) {
                Box(
                  modifier = Modifier
                    .size(34.dp)
                    .background(
                      MaterialTheme.colorScheme.secondaryContainer,
                      RoundedCornerShape(10.dp),
                    ),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Apps,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp),
                  )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                  Text(
                    text = stringResource(R.string.usage_apps_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = stringResource(R.string.usage_apps_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              Spacer(modifier = Modifier.width(8.dp))
              Surface(
                shape = CircleShape,
                color = statusColors.warmContainer,
              ) {
                Text(
                  text = stringResource(R.string.usage_estimate_badge),
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = statusColors.warm,
                  modifier = Modifier
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag("usage_estimate_badge"),
                )
              }
            }

            if (!uiState.hasUsageAccess) {
              Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier = Modifier.padding(14.dp),
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                      imageVector = Icons.Rounded.Security,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                      text = stringResource(R.string.usage_perm_title),
                      style = MaterialTheme.typography.titleSmall,
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                  }
                  Text(
                    text = stringResource(R.string.usage_perm_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Button(
                    onClick = { showUsagePermDialog = true },
                    modifier = Modifier
                      .align(Alignment.End)
                      .testTag("grant_usage_access_button"),
                  ) {
                    Text(text = stringResource(R.string.usage_perm_button))
                  }
                }
              }
            } else if (uiState.appEstimates.isEmpty()) {
              Text(
                text = stringResource(R.string.usage_apps_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            } else {
              if (uiState.batteryUsedTodayPercent == null || uiState.batteryUsedTodayPercent == 0) {
                Text(
                  text = stringResource(R.string.usage_apps_no_drain_note),
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              uiState.appEstimates.forEachIndexed { index, item ->
                if (index > 0) {
                  HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }
                AppUsageRow(item = item)
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(12.dp))
      }
    }
  }

  if (showUsagePermDialog) {
    AlertDialog(
      onDismissRequest = { showUsagePermDialog = false },
      icon = {
        Icon(
          imageVector = Icons.Rounded.Security,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
      },
      title = {
        Text(
          text = stringResource(R.string.usage_perm_dialog_title),
          style = MaterialTheme.typography.titleLarge,
        )
      },
      text = {
        Text(
          text = stringResource(R.string.usage_perm_dialog_body),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showUsagePermDialog = false
            onOpenUsageAccessSettings()
          },
          modifier = Modifier.testTag("usage_perm_confirm_button"),
        ) {
          Text(text = stringResource(R.string.usage_perm_dialog_open))
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showUsagePermDialog = false },
          modifier = Modifier.testTag("usage_perm_cancel_button"),
        ) {
          Text(text = stringResource(R.string.usage_perm_dialog_cancel))
        }
      },
    )
  }
}

@Composable
private fun CycleCountCard(
  hardwareCycleCount: Int?,
  totalPercentCharged: Int,
  cyclesSinceInstall: Float,
) {
  val isHardware = hardwareCycleCount != null
  val valueText = if (isHardware) {
    hardwareCycleCount.toString()
  } else {
    String.format(Locale.US, "%.2f", cyclesSinceInstall)
  }
  val unitText = if (hardwareCycleCount == 1) {
    stringResource(R.string.usage_cycle_unit_singular)
  } else {
    stringResource(R.string.usage_cycle_unit_plural)
  }

  Surface(
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 1.dp,
    modifier = Modifier
      .fillMaxWidth()
      .border(
        1.dp,
        MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
        MaterialTheme.shapes.large,
      )
      .testTag("usage_cycle_card"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(18.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier = Modifier
          .size(48.dp)
          .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.Autorenew,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(26.dp),
        )
      }
      Spacer(modifier = Modifier.width(14.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.usage_cycle_card_title),
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(verticalAlignment = Alignment.Bottom) {
          Text(
            text = valueText,
            style = TelemetryNumberMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag("usage_cycle_value"),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = unitText,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 3.dp),
          )
        }
        Text(
          text = if (isHardware) {
            stringResource(R.string.usage_cycle_source_system)
          } else {
            stringResource(R.string.usage_cycle_source_install)
          },
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!isHardware) {
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = stringResource(R.string.usage_cycle_install_progress, totalPercentCharged),
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }
    }
  }
}

@Composable
private fun CompactStatCard(
  label: String,
  value: String,
  subtitle: String,
  icon: ImageVector,
  accentColor: androidx.compose.ui.graphics.Color,
  isUnavailable: Boolean,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 1.dp,
    modifier = modifier
      .fillMaxWidth()
      .border(
        1.dp,
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
        MaterialTheme.shapes.medium,
      )
      .testTag(testTag),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = label,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = if (isUnavailable) MaterialTheme.colorScheme.onSurfaceVariant else accentColor,
          modifier = Modifier.size(18.dp),
        )
      }
      Text(
        text = value,
        style = if (isUnavailable) MaterialTheme.typography.titleMedium else TelemetryNumberMedium,
        color = if (isUnavailable) {
          MaterialTheme.colorScheme.onSurfaceVariant
        } else {
          MaterialTheme.colorScheme.onSurface
        },
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun AppUsageRow(item: AppUsageEstimate) {
  val unavailable = stringResource(R.string.value_not_available)
  val estText = item.estimatedPercentUsed?.let {
    stringResource(
      R.string.usage_app_est_percent,
      String.format(Locale.US, "%.1f", it),
    )
  } ?: unavailable

  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = item.appLabel,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = stringResource(
            R.string.usage_app_screen_time_format,
            formatDurationReadable(item.screenTimeMillis),
          ),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Spacer(modifier = Modifier.width(12.dp))
      Text(
        text = estText,
        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
        color = if (item.estimatedPercentUsed != null) {
          MaterialTheme.colorScheme.primary
        } else {
          MaterialTheme.colorScheme.onSurfaceVariant
        },
      )
    }
    LinearProgressIndicator(
      progress = { item.shareFraction.coerceIn(0f, 1f) },
      modifier = Modifier
        .fillMaxWidth()
        .height(6.dp)
        .clip(CircleShape),
      color = MaterialTheme.colorScheme.primary,
      trackColor = MaterialTheme.colorScheme.surfaceVariant,
      strokeCap = StrokeCap.Round,
    )
  }
}

@Composable
private fun formatDurationReadable(durationMillis: Long): String {
  val parts = BatteryFormatters.computeDurationParts(durationMillis)
  return when {
    parts.isUnderOneMinute -> stringResource(R.string.history_duration_under_minute)
    parts.hours > 0L -> stringResource(R.string.history_duration_hours_minutes, parts.hours, parts.minutes)
    else -> stringResource(R.string.history_duration_minutes, parts.minutes)
  }
}
