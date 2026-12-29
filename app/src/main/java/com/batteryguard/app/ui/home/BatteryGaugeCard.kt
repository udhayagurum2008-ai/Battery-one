package com.batteryguard.app.ui.home

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.BatteryUnknown
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.batteryguard.app.R
import com.batteryguard.app.data.BatteryEstimateKind
import com.batteryguard.app.data.BatteryReading
import com.batteryguard.app.data.BatteryTimeEstimate
import com.batteryguard.app.data.ChargeStatus
import com.batteryguard.app.data.PowerSource
import com.batteryguard.app.ui.theme.BatteryGuardTheme
import com.batteryguard.app.ui.theme.JetBrainsMono
import com.batteryguard.app.ui.theme.TelemetryNumberLarge
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun BatteryGaugeCard(
  reading: BatteryReading,
  modifier: Modifier = Modifier,
  warmThresholdC: Int = BatteryFormatters.WARM_THRESHOLD_CELSIUS.toInt(),
  hotThresholdC: Int = BatteryFormatters.HOT_THRESHOLD_CELSIUS.toInt(),
  timeEstimate: BatteryTimeEstimate? = null,
  needsCapacityForEta: Boolean = false,
) {
  val statusColors = BatteryGuardTheme.statusColors
  val accentColor: Color
  val accentContainer: Color
  val statusLabel: String
  val statusIcon: ImageVector

  val isHot = (reading.temperatureCelsius ?: 0f) >= hotThresholdC.toFloat()
  val isWarm = (reading.temperatureCelsius ?: 0f) >= warmThresholdC.toFloat()

  when (reading.status) {
    ChargeStatus.CHARGING -> {
      accentColor = if (isHot) statusColors.hot else if (isWarm) statusColors.warm else statusColors.charging
      accentContainer = if (isHot) statusColors.hotContainer else if (isWarm) statusColors.warmContainer else statusColors.chargingContainer
      statusLabel = stringResource(R.string.status_charging)
      statusIcon = Icons.Rounded.BatteryChargingFull
    }
    ChargeStatus.FULL -> {
      accentColor = if (isHot) statusColors.hot else if (isWarm) statusColors.warm else statusColors.charging
      accentContainer = if (isHot) statusColors.hotContainer else if (isWarm) statusColors.warmContainer else statusColors.chargingContainer
      statusLabel = stringResource(R.string.status_full)
      statusIcon = Icons.Rounded.BatteryFull
    }
    ChargeStatus.DISCHARGING -> {
      accentColor = if (isHot) statusColors.hot else if (isWarm) statusColors.warm else statusColors.discharging
      accentContainer = if (isHot) statusColors.hotContainer else if (isWarm) statusColors.warmContainer else statusColors.dischargingContainer
      statusLabel = stringResource(R.string.status_discharging)
      statusIcon = Icons.Rounded.BatteryStd
    }
    ChargeStatus.NOT_CHARGING -> {
      accentColor = if (isHot) statusColors.hot else if (isWarm) statusColors.warm else statusColors.muted
      accentContainer = if (isHot) statusColors.hotContainer else if (isWarm) statusColors.warmContainer else statusColors.mutedContainer
      statusLabel = stringResource(R.string.status_not_charging)
      statusIcon = Icons.Rounded.PauseCircleOutline
    }
    ChargeStatus.UNKNOWN -> {
      accentColor = statusColors.muted
      accentContainer = statusColors.mutedContainer
      statusLabel = stringResource(R.string.status_unknown)
      statusIcon = Icons.Rounded.BatteryUnknown
    }
  }

  val powerSourceLabel = when (reading.powerSource) {
    PowerSource.AC -> stringResource(R.string.source_ac)
    PowerSource.USB -> stringResource(R.string.source_usb)
    PowerSource.WIRELESS -> stringResource(R.string.source_wireless)
    PowerSource.DOCK -> stringResource(R.string.source_dock)
    PowerSource.BATTERY -> stringResource(R.string.source_battery)
    PowerSource.UNKNOWN -> stringResource(R.string.source_unknown)
  }

  val targetFraction = (reading.levelPercent?.coerceIn(0, 100) ?: 0) / 100f
  val animatedFraction by animateFloatAsState(
    targetValue = targetFraction,
    animationSpec = spring(
      dampingRatio = Spring.DampingRatioNoBouncy,
      stiffness = Spring.StiffnessLow,
    ),
    label = "battery_arc_fraction",
  )

  val levelDisplay = reading.levelPercent?.let { "$it%" } ?: stringResource(R.string.value_not_available)
  val gaugeContentDesc = stringResource(R.string.battery_gauge_cd, levelDisplay)
  val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
  val tickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
  val cardBorderColor = accentColor.copy(alpha = 0.18f)

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .border(1.dp, cardBorderColor, MaterialTheme.shapes.large)
      .testTag("battery_gauge_card"),
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 1.dp,
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .background(
          Brush.verticalGradient(
            colors = listOf(
              accentContainer.copy(alpha = 0.36f),
              MaterialTheme.colorScheme.surface,
            ),
          ),
        )
        .padding(horizontal = 20.dp, vertical = 24.dp),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = stringResource(R.string.label_battery_level).uppercase(),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          fontWeight = FontWeight.SemiBold,
        )

        Spacer(modifier = Modifier.height(12.dp))

        Box(
          modifier = Modifier
            .widthIn(max = 248.dp)
            .fillMaxWidth(0.76f)
            .aspectRatio(1f)
            .semantics { contentDescription = gaugeContentDesc },
          contentAlignment = Alignment.Center,
        ) {
          Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = size.minDimension * 0.082f
            val inset = strokeWidth * 0.85f
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)
            val startAngle = 140f
            val totalSweep = 260f

            // Background dial track
            drawArc(
              color = trackColor,
              startAngle = startAngle,
              sweepAngle = totalSweep,
              useCenter = false,
              topLeft = topLeft,
              size = arcSize,
              style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )

            // Subtle precision ticks at 0, 25, 50, 75, 100%
            val center = Offset(size.width / 2f, size.height / 2f)
            val tickRadiusOuter = (size.minDimension / 2f) - inset - strokeWidth * 0.8f
            val tickRadiusInner = tickRadiusOuter - 5.dp.toPx()
            for (i in 0..4) {
              val angleDeg = startAngle + (totalSweep * i / 4f)
              val angleRad = angleDeg * (PI / 180.0)
              val start = Offset(
                x = center.x + (tickRadiusInner * cos(angleRad)).toFloat(),
                y = center.y + (tickRadiusInner * sin(angleRad)).toFloat(),
              )
              val end = Offset(
                x = center.x + (tickRadiusOuter * cos(angleRad)).toFloat(),
                y = center.y + (tickRadiusOuter * sin(angleRad)).toFloat(),
              )
              drawLine(
                color = tickColor,
                start = start,
                end = end,
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
              )
            }

            // Active progress arc (only drawn when a real percentage exists)
            if (reading.levelPercent != null && animatedFraction > 0f) {
              drawArc(
                color = accentColor,
                startAngle = startAngle,
                sweepAngle = totalSweep * animatedFraction,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
              )
            }
          }

          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 24.dp),
          ) {
            if (reading.levelPercent != null) {
              Row(verticalAlignment = Alignment.Bottom) {
                Text(
                  text = reading.levelPercent.toString(),
                  style = TelemetryNumberLarge,
                  color = MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier.testTag("battery_level_value"),
                )
                Text(
                  text = stringResource(R.string.unit_percent),
                  style = MaterialTheme.typography.titleLarge,
                  color = accentColor,
                  modifier = Modifier.padding(start = 2.dp, bottom = 10.dp),
                )
              }
            } else {
              Text(
                text = stringResource(R.string.value_not_available),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("battery_level_value"),
              )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Compact Status Pill inside the dial
            Surface(
              shape = CircleShape,
              color = accentContainer,
              modifier = Modifier.testTag("battery_status_badge"),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
              ) {
                Icon(
                  imageVector = statusIcon,
                  contentDescription = null,
                  tint = accentColor,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = statusLabel,
                  style = MaterialTheme.typography.labelLarge,
                  color = accentColor,
                )
              }
            }
          }
        }

        // Power source row
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.Center,
          modifier = Modifier
            .background(
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
              shape = RoundedCornerShape(12.dp),
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Bolt,
            contentDescription = null,
            tint = if (reading.status == ChargeStatus.CHARGING) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = powerSourceLabel,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (timeEstimate != null) {
          val etaCompact = BatteryFormatters.formatEtaCompact(timeEstimate.durationMillis)
          val etaLabel = when (timeEstimate.kind) {
            BatteryEstimateKind.TIME_TO_FULL -> stringResource(R.string.eta_to_full, etaCompact)
            BatteryEstimateKind.TIME_REMAINING -> stringResource(R.string.eta_remaining, etaCompact)
          }
          Surface(
            shape = CircleShape,
            color = accentContainer.copy(alpha = 0.72f),
            modifier = Modifier.testTag("battery_eta_badge"),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Schedule,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(14.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = etaLabel,
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                color = accentColor,
              )
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
        } else if (needsCapacityForEta &&
          (reading.status == ChargeStatus.CHARGING || reading.status == ChargeStatus.DISCHARGING)
        ) {
          Text(
            text = stringResource(R.string.eta_set_capacity_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("battery_eta_hint"),
          )
          Spacer(modifier = Modifier.height(8.dp))
        }

        // Updated timestamp
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.Schedule,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp),
          )
          Spacer(modifier = Modifier.width(5.dp))
          Text(
            text = stringResource(
              R.string.last_updated_prefix,
              BatteryFormatters.formatTimestamp(reading.updatedAtMillis),
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("last_updated_text"),
          )
        }
      }
    }
  }
}
