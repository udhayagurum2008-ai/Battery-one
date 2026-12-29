package com.batteryguard.app.ui.usage

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.batteryguard.app.R
import com.batteryguard.app.data.DailyUsagePoint
import com.batteryguard.app.ui.theme.JetBrainsMono

@Composable
fun SevenDayUsageChart(
  points: List<DailyUsagePoint>,
  modifier: Modifier = Modifier,
) {
  val chartDesc = stringResource(R.string.usage_chart_cd)
  val maxPercent = points.mapNotNull { it.batteryPercentUsed }.maxOrNull()?.coerceAtLeast(20) ?: 100
  val hasAnyData = points.any { it.batteryPercentUsed != null }

  val primaryColor = MaterialTheme.colorScheme.primary
  val secondaryBarColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
  val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
  val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
  val emptyDashColor = MaterialTheme.colorScheme.outline

  Column(
    modifier = modifier
      .fillMaxWidth()
      .semantics { contentDescription = chartDesc },
  ) {
    if (!hasAnyData) {
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = stringResource(R.string.usage_chart_empty),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(10.dp))
    }

    // Percentage value labels above each bar
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      points.forEach { point ->
        Text(
          text = point.batteryPercentUsed?.let { "$it%" } ?: "—",
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
          color = if (point.isToday && point.batteryPercentUsed != null) {
            primaryColor
          } else {
            MaterialTheme.colorScheme.onSurfaceVariant
          },
          fontWeight = if (point.isToday) FontWeight.Bold else FontWeight.Medium,
          textAlign = TextAlign.Center,
          modifier = Modifier.weight(1f),
        )
      }
    }

    Spacer(modifier = Modifier.height(6.dp))

    Canvas(
      modifier = Modifier
        .fillMaxWidth()
        .height(132.dp),
    ) {
      if (points.isEmpty()) return@Canvas
      val count = points.size
      val slotWidth = size.width / count
      val barWidth = (slotWidth * 0.52f).coerceAtMost(30.dp.toPx())
      val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())
      val baselineY = size.height - 2.dp.toPx()

      // Subtle reference horizontal lines (50% and 100%)
      drawLine(
        color = gridColor,
        start = Offset(0f, 0f),
        end = Offset(size.width, 0f),
        strokeWidth = 1.dp.toPx(),
      )
      drawLine(
        color = gridColor,
        start = Offset(0f, size.height * 0.5f),
        end = Offset(size.width, size.height * 0.5f),
        strokeWidth = 1.dp.toPx(),
      )
      drawLine(
        color = gridColor,
        start = Offset(0f, baselineY),
        end = Offset(size.width, baselineY),
        strokeWidth = 1.dp.toPx(),
      )

      points.forEachIndexed { index, point ->
        val centerX = slotWidth * index + slotWidth / 2f
        val barLeft = centerX - barWidth / 2f

        // Subtle background slot track
        drawRoundRect(
          color = trackColor,
          topLeft = Offset(barLeft, 2.dp.toPx()),
          size = Size(barWidth, (baselineY - 2.dp.toPx()).coerceAtLeast(0f)),
          cornerRadius = corner,
        )

        val used = point.batteryPercentUsed
        if (used != null && used > 0) {
          val fraction = (used.toFloat() / maxPercent.toFloat()).coerceIn(0.05f, 1f)
          val barHeight = (baselineY - 2.dp.toPx()) * fraction
          drawRoundRect(
            color = if (point.isToday) primaryColor else secondaryBarColor,
            topLeft = Offset(barLeft, baselineY - barHeight),
            size = Size(barWidth, barHeight),
            cornerRadius = corner,
          )
        } else if (used == null) {
          // Honest empty baseline indicator (no recorded data for that day)
          val dashHeight = 3.dp.toPx()
          drawRoundRect(
            color = emptyDashColor.copy(alpha = 0.45f),
            topLeft = Offset(barLeft + barWidth * 0.15f, baselineY - dashHeight - 2.dp.toPx()),
            size = Size(barWidth * 0.7f, dashHeight),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(6.dp))

    // Day-of-week labels
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      points.forEach { point ->
        Text(
          text = point.dayLabel,
          style = MaterialTheme.typography.labelSmall,
          fontWeight = if (point.isToday) FontWeight.Bold else FontWeight.Medium,
          color = if (point.isToday) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}
