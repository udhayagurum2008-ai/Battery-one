package com.batteryguard.app.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.BatteryUnknown
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.batteryguard.app.R
import com.batteryguard.app.data.BatteryReading
import com.batteryguard.app.data.BatteryTimeEstimator
import com.batteryguard.app.data.BatteryUiState
import com.batteryguard.app.data.ChargeStatus
import com.batteryguard.app.data.PowerSource
import com.batteryguard.app.ui.theme.BatteryGuardTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
  viewModel: HomeViewModel,
  modifier: Modifier = Modifier,
  warmThresholdC: Int = BatteryFormatters.WARM_THRESHOLD_CELSIUS.toInt(),
  hotThresholdC: Int = BatteryFormatters.HOT_THRESHOLD_CELSIUS.toInt(),
  designCapacityMah: Int? = null,
  estimatedCapacityMah: Int? = null,
  topBanner: @Composable () -> Unit = {},
  monitorCard: @Composable () -> Unit = {},
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val refreshRotation = remember { Animatable(0f) }
  val scope = rememberCoroutineScope()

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
          Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
              modifier = Modifier
                .size(36.dp)
                .background(
                  color = MaterialTheme.colorScheme.primaryContainer,
                  shape = RoundedCornerShape(10.dp),
                ),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
              )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
              Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
              )
              Text(
                text = stringResource(R.string.home_subtitle),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        },
        actions = {
          IconButton(
            onClick = {
              viewModel.refresh()
              scope.launch {
                refreshRotation.snapTo(0f)
                refreshRotation.animateTo(360f, animationSpec = tween(durationMillis = 380))
              }
            },
            modifier = Modifier.testTag("refresh_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Refresh,
              contentDescription = stringResource(R.string.refresh_content_description),
              tint = MaterialTheme.colorScheme.onBackground,
              modifier = Modifier
                .size(24.dp)
                .rotate(refreshRotation.value),
            )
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
      when (val state = uiState) {
        is BatteryUiState.Loading -> {
          LoadingStateView()
        }
        is BatteryUiState.Error -> {
          ErrorStateView(messageResId = state.messageResId)
        }
        is BatteryUiState.Ready -> {
          BatteryDashboardContent(
            reading = state.reading,
            warmThresholdC = warmThresholdC,
            hotThresholdC = hotThresholdC,
            designCapacityMah = designCapacityMah,
            estimatedCapacityMah = estimatedCapacityMah,
            topBanner = topBanner,
            monitorCard = monitorCard,
          )
        }
      }
    }
  }
}

@Composable
private fun LoadingStateView() {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .padding(24.dp),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    CircularProgressIndicator(
      color = MaterialTheme.colorScheme.primary,
      strokeWidth = 3.dp,
    )
    Spacer(modifier = Modifier.height(16.dp))
    Text(
      text = stringResource(R.string.last_updated_waiting),
      style = MaterialTheme.typography.bodyLarge,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun ErrorStateView(messageResId: Int) {
  Surface(
    modifier = Modifier
      .padding(20.dp)
      .widthIn(max = 520.dp)
      .fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.errorContainer,
  ) {
    Row(
      modifier = Modifier.padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = Icons.Outlined.Info,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onErrorContainer,
      )
      Spacer(modifier = Modifier.width(12.dp))
      Text(
        text = stringResource(messageResId),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onErrorContainer,
      )
    }
  }
}

@Composable
private fun BatteryDashboardContent(
  reading: BatteryReading,
  warmThresholdC: Int,
  hotThresholdC: Int,
  designCapacityMah: Int?,
  estimatedCapacityMah: Int?,
  topBanner: @Composable () -> Unit,
  monitorCard: @Composable () -> Unit,
) {
  val statusColors = BatteryGuardTheme.statusColors
  val notAvailable = stringResource(R.string.value_not_available)

  val timeEstimate = remember(reading, designCapacityMah, estimatedCapacityMah) {
    BatteryTimeEstimator.estimate(
      reading = reading,
      designCapacityMah = designCapacityMah,
      estimatedCapacityMah = estimatedCapacityMah,
    )
  }
  val needsCapacityForEta = designCapacityMah == null &&
    estimatedCapacityMah == null &&
    reading.chargeCounterMicroAh == null &&
    reading.currentMa != null

  val powerValue = BatteryFormatters.formatPowerWatts(reading.powerWatts)
  val powerUnavailable = powerValue == null
  val powerWatts = reading.powerWatts
  val powerAccent = when {
    powerWatts == null -> statusColors.muted
    reading.status == ChargeStatus.CHARGING || reading.status == ChargeStatus.FULL -> statusColors.charging
    else -> statusColors.discharging
  }
  val powerContainer = when {
    powerWatts == null -> statusColors.mutedContainer
    reading.status == ChargeStatus.CHARGING || reading.status == ChargeStatus.FULL -> statusColors.chargingContainer
    else -> statusColors.dischargingContainer
  }
  val powerSubtitle = when {
    powerWatts == null -> stringResource(R.string.power_note_unavailable)
    reading.status == ChargeStatus.CHARGING && powerWatts >= 15f -> stringResource(R.string.power_note_fast)
    reading.status == ChargeStatus.CHARGING && powerWatts >= 5f -> stringResource(R.string.power_note_standard)
    reading.status == ChargeStatus.CHARGING -> stringResource(R.string.power_note_slow)
    else -> stringResource(R.string.power_note_discharging)
  }

  // Temperature formatting and semantic tone
  val tempValue = BatteryFormatters.formatTemperature(reading.temperatureCelsius)
  val tempUnavailable = tempValue == null
  val tempCelsius = reading.temperatureCelsius
  val tempAccent = when {
    tempCelsius == null -> statusColors.muted
    tempCelsius >= hotThresholdC.toFloat() -> statusColors.hot
    tempCelsius >= warmThresholdC.toFloat() -> statusColors.warm
    else -> statusColors.charging
  }
  val tempContainer = when {
    tempCelsius == null -> statusColors.mutedContainer
    tempCelsius >= hotThresholdC.toFloat() -> statusColors.hotContainer
    tempCelsius >= warmThresholdC.toFloat() -> statusColors.warmContainer
    else -> statusColors.chargingContainer
  }
  val tempSubtitle = when {
    tempCelsius == null -> stringResource(R.string.temp_note_unavailable)
    tempCelsius >= hotThresholdC.toFloat() -> stringResource(R.string.temp_note_hot, hotThresholdC)
    tempCelsius >= warmThresholdC.toFloat() -> stringResource(R.string.temp_note_warm, warmThresholdC)
    else -> stringResource(R.string.temp_note_normal)
  }

  // Voltage formatting
  val voltageValue = BatteryFormatters.formatVoltageVolts(reading.voltageMv)
  val voltageUnavailable = voltageValue == null
  val voltageSubtitle = reading.voltageMv?.let {
    stringResource(R.string.voltage_sub_mv, it)
  } ?: stringResource(R.string.voltage_note_unavailable)

  // Current (mA) formatting
  val currentValue = BatteryFormatters.formatCurrentMa(reading.currentMa)
  val currentUnavailable = currentValue == null
  val currentMa = reading.currentMa
  val currentAccent = when {
    currentMa == null -> statusColors.muted
    currentMa == 0f -> statusColors.muted
    reading.status == ChargeStatus.CHARGING || reading.status == ChargeStatus.FULL -> statusColors.charging
    else -> statusColors.discharging
  }
  val currentContainer = when {
    currentMa == null -> statusColors.mutedContainer
    currentMa == 0f -> statusColors.mutedContainer
    reading.status == ChargeStatus.CHARGING || reading.status == ChargeStatus.FULL -> statusColors.chargingContainer
    else -> statusColors.dischargingContainer
  }
  val currentSubtitle = when {
    currentMa == null -> stringResource(R.string.current_note_unavailable)
    currentMa == 0f -> stringResource(R.string.current_note_idle)
    reading.status == ChargeStatus.CHARGING -> stringResource(R.string.current_note_charging)
    reading.status == ChargeStatus.DISCHARGING -> stringResource(R.string.current_note_discharging)
    else -> stringResource(R.string.current_hint_unit)
  }

  // Status card
  val statusUnavailable = reading.status == ChargeStatus.UNKNOWN
  val statusText = when (reading.status) {
    ChargeStatus.CHARGING -> stringResource(R.string.status_charging)
    ChargeStatus.DISCHARGING -> stringResource(R.string.status_discharging)
    ChargeStatus.FULL -> stringResource(R.string.status_full)
    ChargeStatus.NOT_CHARGING -> stringResource(R.string.status_not_charging)
    ChargeStatus.UNKNOWN -> notAvailable
  }
  val statusCardIcon = when (reading.status) {
    ChargeStatus.CHARGING -> Icons.Rounded.BatteryChargingFull
    ChargeStatus.FULL -> Icons.Rounded.BatteryFull
    ChargeStatus.DISCHARGING -> Icons.Rounded.BatteryStd
    ChargeStatus.NOT_CHARGING -> Icons.Rounded.PauseCircleOutline
    ChargeStatus.UNKNOWN -> Icons.Rounded.BatteryUnknown
  }
  val statusAccent = when (reading.status) {
    ChargeStatus.CHARGING, ChargeStatus.FULL -> statusColors.charging
    ChargeStatus.DISCHARGING -> statusColors.discharging
    ChargeStatus.NOT_CHARGING, ChargeStatus.UNKNOWN -> statusColors.muted
  }
  val statusContainer = when (reading.status) {
    ChargeStatus.CHARGING, ChargeStatus.FULL -> statusColors.chargingContainer
    ChargeStatus.DISCHARGING -> statusColors.dischargingContainer
    ChargeStatus.NOT_CHARGING, ChargeStatus.UNKNOWN -> statusColors.mutedContainer
  }
  val sourceSubtitle = when (reading.powerSource) {
    PowerSource.AC -> stringResource(R.string.source_ac)
    PowerSource.USB -> stringResource(R.string.source_usb)
    PowerSource.WIRELESS -> stringResource(R.string.source_wireless)
    PowerSource.DOCK -> stringResource(R.string.source_dock)
    PowerSource.BATTERY -> stringResource(R.string.source_battery)
    PowerSource.UNKNOWN -> stringResource(R.string.source_unknown)
  }

  BoxWithConstraints(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState()),
  ) {
    val isWideScreen = maxWidth >= 600.dp

    Column(
      modifier = Modifier
        .fillMaxWidth()
        .widthIn(max = if (isWideScreen) 760.dp else 600.dp)
        .align(Alignment.TopCenter)
        .padding(horizontal = 16.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      if (!reading.hasAnyData) {
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.surfaceVariant,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = stringResource(R.string.no_battery_reading),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(14.dp),
          )
        }
      }

      topBanner()

      BatteryGaugeCard(
        reading = reading,
        warmThresholdC = warmThresholdC,
        hotThresholdC = hotThresholdC,
        timeEstimate = timeEstimate,
        needsCapacityForEta = needsCapacityForEta,
      )

      monitorCard()

      Text(
        text = stringResource(R.string.status_section_title),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
      )

      if (isWideScreen) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          MetricCard(
            label = stringResource(R.string.label_temperature),
            valueText = tempValue ?: notAvailable,
            subtitle = tempSubtitle,
            icon = Icons.Rounded.Thermostat,
            accentColor = tempAccent,
            accentContainer = tempContainer,
            isUnavailable = tempUnavailable,
            testTag = "metric_card_temperature",
            modifier = Modifier.weight(1f),
          )
          MetricCard(
            label = stringResource(R.string.label_voltage),
            valueText = voltageValue ?: notAvailable,
            subtitle = voltageSubtitle,
            icon = Icons.Rounded.ElectricBolt,
            accentColor = if (voltageUnavailable) statusColors.muted else MaterialTheme.colorScheme.primary,
            accentContainer = if (voltageUnavailable) statusColors.mutedContainer else MaterialTheme.colorScheme.primaryContainer,
            isUnavailable = voltageUnavailable,
            testTag = "metric_card_voltage",
            modifier = Modifier.weight(1f),
          )
          MetricCard(
            label = stringResource(R.string.label_current),
            valueText = currentValue ?: notAvailable,
            subtitle = currentSubtitle,
            icon = Icons.Rounded.SwapVert,
            accentColor = currentAccent,
            accentContainer = currentContainer,
            isUnavailable = currentUnavailable,
            testTag = "metric_card_current",
            modifier = Modifier.weight(1f),
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          MetricCard(
            label = stringResource(R.string.label_power),
            valueText = powerValue ?: notAvailable,
            subtitle = powerSubtitle,
            icon = Icons.Rounded.Speed,
            accentColor = powerAccent,
            accentContainer = powerContainer,
            isUnavailable = powerUnavailable,
            testTag = "metric_card_power",
            modifier = Modifier.weight(1f),
          )
          MetricCard(
            label = stringResource(R.string.label_status),
            valueText = statusText,
            subtitle = sourceSubtitle,
            icon = statusCardIcon,
            accentColor = statusAccent,
            accentContainer = statusContainer,
            isUnavailable = statusUnavailable,
            testTag = "metric_card_status",
            modifier = Modifier.weight(1f),
          )
        }
      } else {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          MetricCard(
            label = stringResource(R.string.label_temperature),
            valueText = tempValue ?: notAvailable,
            subtitle = tempSubtitle,
            icon = Icons.Rounded.Thermostat,
            accentColor = tempAccent,
            accentContainer = tempContainer,
            isUnavailable = tempUnavailable,
            testTag = "metric_card_temperature",
            modifier = Modifier.weight(1f),
          )
          MetricCard(
            label = stringResource(R.string.label_voltage),
            valueText = voltageValue ?: notAvailable,
            subtitle = voltageSubtitle,
            icon = Icons.Rounded.ElectricBolt,
            accentColor = if (voltageUnavailable) statusColors.muted else MaterialTheme.colorScheme.primary,
            accentContainer = if (voltageUnavailable) statusColors.mutedContainer else MaterialTheme.colorScheme.primaryContainer,
            isUnavailable = voltageUnavailable,
            testTag = "metric_card_voltage",
            modifier = Modifier.weight(1f),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          MetricCard(
            label = stringResource(R.string.label_current),
            valueText = currentValue ?: notAvailable,
            subtitle = currentSubtitle,
            icon = Icons.Rounded.SwapVert,
            accentColor = currentAccent,
            accentContainer = currentContainer,
            isUnavailable = currentUnavailable,
            testTag = "metric_card_current",
            modifier = Modifier.weight(1f),
          )
          MetricCard(
            label = stringResource(R.string.label_power),
            valueText = powerValue ?: notAvailable,
            subtitle = powerSubtitle,
            icon = Icons.Rounded.Speed,
            accentColor = powerAccent,
            accentContainer = powerContainer,
            isUnavailable = powerUnavailable,
            testTag = "metric_card_power",
            modifier = Modifier.weight(1f),
          )
        }

        MetricCard(
          label = stringResource(R.string.label_status),
          valueText = statusText,
          subtitle = sourceSubtitle,
          icon = statusCardIcon,
          accentColor = statusAccent,
          accentContainer = statusContainer,
          isUnavailable = statusUnavailable,
          testTag = "metric_card_status",
        )
      }

      // Honest offline & zero-permissions note
      Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier
          .fillMaxWidth()
          .border(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
            shape = MaterialTheme.shapes.medium,
          )
          .testTag("offline_info_card"),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Outlined.VerifiedUser,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = stringResource(R.string.offline_badge),
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
          Text(
            text = stringResource(R.string.phase_footer_note),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = stringResource(R.string.info_no_fake_values),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))
    }
  }
}
