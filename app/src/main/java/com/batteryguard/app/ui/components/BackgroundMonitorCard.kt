package com.batteryguard.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.batteryguard.app.R
import com.batteryguard.app.ui.theme.BatteryGuardTheme

@Composable
fun BackgroundMonitorCard(
  isMonitoringActive: Boolean,
  notificationsBlocked: Boolean,
  onStartClick: () -> Unit,
  onStopClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val statusColors = BatteryGuardTheme.statusColors
  val statusAccent = if (isMonitoringActive) statusColors.charging else statusColors.muted
  val statusContainer = if (isMonitoringActive) statusColors.chargingContainer else statusColors.mutedContainer

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .border(
        width = 1.dp,
        color = if (isMonitoringActive) {
          statusColors.charging.copy(alpha = 0.28f)
        } else {
          MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
        },
        shape = MaterialTheme.shapes.medium,
      )
      .testTag("background_monitor_card"),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 1.dp,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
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
              .size(36.dp)
              .background(statusContainer, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.VerifiedUser,
              contentDescription = null,
              tint = statusAccent,
              modifier = Modifier.size(18.dp),
            )
          }
          Spacer(modifier = Modifier.width(12.dp))
          Column {
            Text(
              text = stringResource(R.string.monitor_card_title),
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Surface(
              shape = CircleShape,
              color = statusContainer,
            ) {
              Text(
                text = if (isMonitoringActive) {
                  stringResource(R.string.monitor_status_active)
                } else {
                  stringResource(R.string.monitor_status_off)
                },
                style = MaterialTheme.typography.labelSmall,
                color = statusAccent,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                  .padding(horizontal = 8.dp, vertical = 2.dp)
                  .testTag("monitor_status_label"),
              )
            }
          }
        }

        Spacer(modifier = Modifier.width(8.dp))

        if (isMonitoringActive) {
          FilledTonalButton(
            onClick = onStopClick,
            colors = ButtonDefaults.filledTonalButtonColors(
              containerColor = MaterialTheme.colorScheme.surfaceVariant,
              contentColor = MaterialTheme.colorScheme.onSurface,
            ),
            modifier = Modifier.testTag("monitor_toggle_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Stop,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = stringResource(R.string.monitor_action_stop))
          }
        } else {
          Button(
            onClick = onStartClick,
            modifier = Modifier.testTag("monitor_toggle_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.PlayArrow,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = stringResource(R.string.monitor_action_start))
          }
        }
      }

      Text(
        text = if (isMonitoringActive) {
          stringResource(R.string.monitor_desc_active)
        } else {
          stringResource(R.string.monitor_desc_off)
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      if (notificationsBlocked && isMonitoringActive) {
        Spacer(modifier = Modifier.height(2.dp))
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .background(statusColors.warmContainer.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Rounded.NotificationsOff,
            contentDescription = null,
            tint = statusColors.warm,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = stringResource(R.string.monitor_notification_blocked),
            style = MaterialTheme.typography.bodyMedium,
            color = statusColors.warm,
          )
        }
      }
    }
  }
}
