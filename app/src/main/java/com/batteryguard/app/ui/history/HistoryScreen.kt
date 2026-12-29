package com.batteryguard.app.ui.history

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.batteryguard.app.R
import com.batteryguard.app.data.PowerSource
import com.batteryguard.app.data.local.BatteryEventEntity
import com.batteryguard.app.data.local.ChargingSessionEntity
import com.batteryguard.app.ui.home.BatteryFormatters
import com.batteryguard.app.ui.theme.BatteryGuardTheme
import com.batteryguard.app.ui.theme.JetBrainsMono

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
  viewModel: HistoryViewModel,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onNavigateBack)

  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  var showClearDialog by rememberSaveable { mutableStateOf(false) }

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
              text = stringResource(R.string.history_title),
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
              text = stringResource(R.string.history_subtitle),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
        actions = {
          if (uiState.sessions.isNotEmpty() || uiState.savedEventCount > 0) {
            IconButton(
              onClick = { showClearDialog = true },
              modifier = Modifier.testTag("clear_history_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = stringResource(R.string.history_clear_cd),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
              )
            }
          }
        },
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      when {
        uiState.isLoading -> {
          Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
          }
        }
        uiState.sessions.isEmpty() -> {
          EmptyHistoryView(savedEventCount = uiState.savedEventCount)
        }
        else -> {
          LazyColumn(
            modifier = Modifier
              .fillMaxSize()
              .widthIn(max = 720.dp)
              .testTag("charging_history_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            item(key = "summary_strip") {
              HistorySummaryStrip(
                sessionCount = uiState.sessions.size,
                eventCount = uiState.savedEventCount,
              )
            }

            items(
              items = uiState.sessions,
              key = { it.id },
            ) { session ->
              ChargingSessionCard(
                session = session,
                sessionEvents = uiState.sessionEventsById[session.id].orEmpty(),
              )
            }

            item(key = "bottom_spacer") {
              Spacer(modifier = Modifier.height(12.dp))
            }
          }
        }
      }
    }
  }

  if (showClearDialog) {
    AlertDialog(
      onDismissRequest = { showClearDialog = false },
      title = { Text(text = stringResource(R.string.history_clear_dialog_title)) },
      text = { Text(text = stringResource(R.string.history_clear_dialog_body)) },
      confirmButton = {
        TextButton(
          onClick = {
            viewModel.clearHistory()
            showClearDialog = false
          },
          colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.testTag("confirm_clear_history_button"),
        ) {
          Text(text = stringResource(R.string.history_clear_confirm))
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showClearDialog = false },
          modifier = Modifier.testTag("cancel_clear_history_button"),
        ) {
          Text(text = stringResource(R.string.history_clear_cancel))
        }
      },
    )
  }
}

@Composable
private fun HistorySummaryStrip(
  sessionCount: Int,
  eventCount: Int,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(bottom = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Surface(
      shape = CircleShape,
      color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
    ) {
      Text(
        text = stringResource(R.string.history_summary_sessions, sessionCount),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
      )
    }
    Surface(
      shape = CircleShape,
      color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
      Text(
        text = stringResource(R.string.history_summary_events, eventCount),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
      )
    }
  }
}

@Composable
private fun EmptyHistoryView(savedEventCount: Int) {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .widthIn(max = 420.dp)
      .padding(horizontal = 32.dp),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Box(
      modifier = Modifier
        .size(64.dp)
        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(20.dp)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Outlined.History,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(32.dp),
      )
    }
    Spacer(modifier = Modifier.height(16.dp))
    Text(
      text = stringResource(R.string.history_empty_title),
      style = MaterialTheme.typography.titleLarge,
      color = MaterialTheme.colorScheme.onBackground,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
      text = stringResource(R.string.history_empty_body),
      style = MaterialTheme.typography.bodyLarge,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
    if (savedEventCount > 0) {
      Spacer(modifier = Modifier.height(16.dp))
      Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
      ) {
        Text(
          text = stringResource(R.string.history_summary_events, savedEventCount),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
      }
    }
  }
}

@Composable
private fun ChargingSessionCard(
  session: ChargingSessionEntity,
  sessionEvents: List<BatteryEventEntity>,
) {
  val statusColors = BatteryGuardTheme.statusColors
  val unavailable = stringResource(R.string.value_not_available)
  val validWattSamplesCount = sessionEvents.count {
    it.powerWatts != null && it.powerWatts.isFinite() && it.powerWatts > 0f
  }
  val peakWatts = sessionEvents.mapNotNull { it.powerWatts }
    .filter { it.isFinite() && it > 0f }
    .maxOrNull()
  var chartExpanded by rememberSaveable(session.id) {
    mutableStateOf(session.isActive && validWattSamplesCount >= 2)
  }

  val sourceEnum = rememberPowerSource(session.powerSource)
  val sourceLabel = when (sourceEnum) {
    PowerSource.AC -> stringResource(R.string.source_ac)
    PowerSource.USB -> stringResource(R.string.source_usb)
    PowerSource.WIRELESS -> stringResource(R.string.source_wireless)
    PowerSource.DOCK -> stringResource(R.string.source_dock)
    PowerSource.BATTERY -> stringResource(R.string.source_battery)
    PowerSource.UNKNOWN -> stringResource(R.string.source_unknown)
  }

  val startTimeText = BatteryFormatters.formatDateTime(session.startTimeMillis)
  val stopTimeText = if (session.isActive || session.stopTimeMillis == null) {
    stringResource(R.string.history_in_progress)
  } else {
    BatteryFormatters.formatDateTime(session.stopTimeMillis)
  }

  val durationText = if (session.isActive || session.durationMillis == null) {
    stringResource(R.string.history_in_progress)
  } else {
    val parts = BatteryFormatters.computeDurationParts(session.durationMillis)
    when {
      parts.isUnderOneMinute -> stringResource(R.string.history_duration_under_minute)
      parts.hours > 0L -> stringResource(R.string.history_duration_hours_minutes, parts.hours, parts.minutes)
      else -> stringResource(R.string.history_duration_minutes, parts.minutes)
    }
  }

  val chargeRangeText = BatteryFormatters.formatChargeRange(
    startPercent = session.startPercent,
    endPercent = session.endPercent,
    unavailableText = unavailable,
  )

  val maxTempText = BatteryFormatters.formatTemperature(session.maxTemperatureCelsius) ?: unavailable
  val maxTempColor = when {
    session.maxTemperatureCelsius == null -> statusColors.muted
    session.maxTemperatureCelsius >= BatteryFormatters.HOT_THRESHOLD_CELSIUS -> statusColors.hot
    session.maxTemperatureCelsius >= BatteryFormatters.WARM_THRESHOLD_CELSIUS -> statusColors.warm
    else -> statusColors.charging
  }

  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .border(
        width = 1.dp,
        color = if (session.isActive) {
          statusColors.charging.copy(alpha = 0.35f)
        } else {
          MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
        },
        shape = MaterialTheme.shapes.medium,
      )
      .testTag("charging_session_card_${session.id}"),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 1.dp,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(
            modifier = Modifier
              .size(34.dp)
              .background(statusColors.chargingContainer, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.BatteryChargingFull,
              contentDescription = null,
              tint = statusColors.charging,
              modifier = Modifier.size(18.dp),
            )
          }
          Spacer(modifier = Modifier.width(10.dp))
          Column {
            Text(
              text = chargeRangeText,
              style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = sourceLabel,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        if (session.isActive) {
          Surface(
            shape = CircleShape,
            color = statusColors.chargingContainer,
          ) {
            Text(
              text = stringResource(R.string.history_active_badge),
              style = MaterialTheme.typography.labelSmall,
              color = statusColors.charging,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
        } else if (peakWatts != null) {
          BatteryFormatters.formatPowerWatts(peakWatts)?.let { peakText ->
            Surface(
              shape = CircleShape,
              color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
              Text(
                text = stringResource(R.string.history_speed_peak, peakText),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              )
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        SessionDetailItem(
          label = stringResource(R.string.history_label_start),
          value = startTimeText,
          icon = Icons.Rounded.Bolt,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.weight(1f),
        )
        SessionDetailItem(
          label = stringResource(R.string.history_label_stop),
          value = stopTimeText,
          icon = Icons.Rounded.Bolt,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.weight(1f),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        SessionDetailItem(
          label = stringResource(R.string.history_label_duration),
          value = durationText,
          icon = Icons.Rounded.Schedule,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.weight(1f),
        )
        SessionDetailItem(
          label = stringResource(R.string.history_label_max_temp),
          value = maxTempText,
          icon = Icons.Rounded.Thermostat,
          tint = maxTempColor,
          modifier = Modifier.weight(1f),
        )
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.Speed,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = stringResource(R.string.history_speed_chart_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
        TextButton(
          onClick = { chartExpanded = !chartExpanded },
          modifier = Modifier.testTag("toggle_speed_chart_${session.id}"),
        ) {
          Text(
            text = if (chartExpanded) {
              stringResource(R.string.history_speed_chart_toggle_hide)
            } else {
              stringResource(R.string.history_speed_chart_toggle_show)
            },
          )
          Spacer(modifier = Modifier.width(4.dp))
          Icon(
            imageVector = if (chartExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
        }
      }

      AnimatedVisibility(visible = chartExpanded) {
        WattageChart(events = sessionEvents)
      }
    }
  }
}

@Composable
private fun SessionDetailItem(
  label: String,
  value: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  tint: androidx.compose.ui.graphics.Color,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier
      .background(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(10.dp),
      )
      .padding(horizontal = 10.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = tint,
      modifier = Modifier.size(16.dp),
    )
    Spacer(modifier = Modifier.width(6.dp))
    Column {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}

private fun rememberPowerSource(raw: String): PowerSource {
  return try {
    PowerSource.valueOf(raw)
  } catch (_: IllegalArgumentException) {
    PowerSource.UNKNOWN
  }
}
