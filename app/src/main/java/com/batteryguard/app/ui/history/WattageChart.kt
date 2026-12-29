package com.batteryguard.app.ui.history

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.batteryguard.app.R
import com.batteryguard.app.data.local.BatteryEventEntity
import com.batteryguard.app.ui.home.BatteryFormatters
import com.batteryguard.app.ui.theme.BatteryGuardTheme
import com.batteryguard.app.ui.theme.JetBrainsMono

data class WattageSample(
  val timestampMillis: Long,
  val watts: Float,
)

@Composable
fun WattageChart(
  events: List<BatteryEventEntity>,
  modifier: Modifier = Modifier,
) {
  val samples = events.mapNotNull { event ->
    val w = event.powerWatts?.takeIf { it.isFinite() && it > 0f } ?: return@mapNotNull null
    WattageSample(event.timestampMillis, w)
  }

  val statusColors = BatteryGuardTheme.statusColors
  val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
  val chartDesc = stringResource(R.string.history_speed_chart_cd)

  if (samples.size < 2) {
    Text(
      text = stringResource(R.string.history_speed_chart_empty),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = modifier,
    )
    return
  }

  val maxWatts = samples.maxOf { it.watts }.coerceAtLeast(5f)
  val avgWatts = samples.map { it.watts }.average().toFloat()
  val peakText = BatteryFormatters.formatPowerWatts(maxWatts) ?: "—"
  val avgText = BatteryFormatters.formatPowerWatts(avgWatts) ?: "—"
  val minTime = samples.first().timestampMillis
  val timeSpan = (samples.last().timestampMillis - minTime).coerceAtLeast(1L)

  Column(
    modifier = modifier
      .fillMaxWidth()
      .semantics { contentDescription = chartDesc },
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = stringResource(R.string.history_speed_peak, peakText),
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
        color = statusColors.charging,
      )
      Text(
        text = stringResource(R.string.history_speed_avg, avgText),
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    Spacer(modifier = Modifier.height(8.dp))

    Canvas(
      modifier = Modifier
        .fillMaxWidth()
        .height(104.dp),
    ) {
      val topPad = 6.dp.toPx()
      val bottomPad = 6.dp.toPx()
      val chartHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
      val yMax = maxWatts * 1.15f

      listOf(0f, 0.5f, 1f).forEach { fraction ->
        val y = topPad + chartHeight * fraction
        drawLine(
          color = gridColor,
          start = Offset(0f, y),
          end = Offset(size.width, y),
          strokeWidth = 1.dp.toPx(),
        )
      }

      val linePath = Path()
      val fillPath = Path()

      samples.forEachIndexed { index, sample ->
        val x = ((sample.timestampMillis - minTime).toFloat() / timeSpan.toFloat()) * size.width
        val yRatio = (sample.watts / yMax).coerceIn(0f, 1f)
        val y = topPad + chartHeight * (1f - yRatio)

        if (index == 0) {
          linePath.moveTo(x, y)
          fillPath.moveTo(x, topPad + chartHeight)
          fillPath.lineTo(x, y)
        } else {
          linePath.lineTo(x, y)
          fillPath.lineTo(x, y)
        }
      }

      fillPath.lineTo(size.width, topPad + chartHeight)
      fillPath.close()

      drawPath(
        path = fillPath,
        brush = Brush.verticalGradient(
          colors = listOf(
            statusColors.charging.copy(alpha = 0.28f),
            statusColors.charging.copy(alpha = 0.02f),
          ),
          startY = topPad,
          endY = topPad + chartHeight,
        ),
      )

      drawPath(
        path = linePath,
        color = statusColors.charging,
        style = Stroke(
          width = 2.5.dp.toPx(),
          cap = StrokeCap.Round,
          join = StrokeJoin.Round,
        ),
      )

      // Draw subtle sample points for small datasets
      if (samples.size <= 24) {
        samples.forEach { sample ->
          val x = ((sample.timestampMillis - minTime).toFloat() / timeSpan.toFloat()) * size.width
          val yRatio = (sample.watts / yMax).coerceIn(0f, 1f)
          val y = topPad + chartHeight * (1f - yRatio)
          drawCircle(
            color = statusColors.charging,
            radius = 3.dp.toPx(),
            center = Offset(x, y),
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(4.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = BatteryFormatters.formatTimestamp(samples.first().timestampMillis),
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = BatteryFormatters.formatTimestamp(samples.last().timestampMillis),
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
