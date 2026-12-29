package com.batteryguard.app.ui.health

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.batteryguard.app.R
import com.batteryguard.app.data.local.HealthSampleEntity
import com.batteryguard.app.ui.home.BatteryFormatters
import com.batteryguard.app.ui.theme.BatteryGuardTheme
import com.batteryguard.app.ui.theme.JetBrainsMono
import java.util.Locale

@Composable
fun HealthTrendCard(
  samples: List<HealthSampleEntity>,
  hasDesignCapacity: Boolean,
  modifier: Modifier = Modifier,
) {
  val statusColors = BatteryGuardTheme.statusColors
  val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
  val chartDesc = stringResource(R.string.health_trend_chart_cd)

  val plotPoints = if (hasDesignCapacity) {
    samples.mapNotNull { sample ->
      val pct = sample.healthPercent?.takeIf { it.isFinite() && it > 0f } ?: return@mapNotNull null
      sample.timestampMillis to pct
    }
  } else {
    samples.mapNotNull { sample ->
      val mah = sample.estimatedCapacityMah.takeIf { it > 0 } ?: return@mapNotNull null
      sample.timestampMillis to mah.toFloat()
    }
  }

  val accentColor = if (hasDesignCapacity && plotPoints.isNotEmpty()) {
    val latest = plotPoints.last().second
    when {
      latest >= 90f -> statusColors.charging
      latest >= 80f -> statusColors.discharging
      latest >= 70f -> statusColors.warm
      else -> statusColors.hot
    }
  } else {
    MaterialTheme.colorScheme.primary
  }

  androidx.compose.material3.Surface(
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
      .testTag("health_trend_card"),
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
              .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.ShowChart,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(18.dp),
            )
          }
          Spacer(modifier = Modifier.width(10.dp))
          Column {
            Text(
              text = stringResource(R.string.health_trend_title),
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = if (hasDesignCapacity) {
                stringResource(R.string.health_trend_subtitle_pct)
              } else {
                stringResource(R.string.health_trend_subtitle_mah)
              },
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        if (plotPoints.isNotEmpty()) {
          Text(
            text = stringResource(R.string.health_trend_samples, plotPoints.size),
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      if (plotPoints.size < 2) {
        Text(
          text = stringResource(R.string.health_trend_empty),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        val rawMin = plotPoints.minOf { it.second }
        val rawMax = plotPoints.maxOf { it.second }
        val yMin = if (hasDesignCapacity) {
          (rawMin - 5f).coerceIn(40f, 95f)
        } else {
          (rawMin * 0.94f).coerceAtLeast(0f)
        }
        val yMax = if (hasDesignCapacity) {
          (rawMax + 5f).coerceAtLeast(yMin + 10f).coerceAtMost(120f)
        } else {
          (rawMax * 1.06f).coerceAtLeast(yMin + 100f)
        }
        val ySpan = (yMax - yMin).coerceAtLeast(1f)
        val minTime = plotPoints.first().first
        val timeSpan = (plotPoints.last().first - minTime).coerceAtLeast(1L)

        val formatVal: (Float) -> String = { value ->
          if (hasDesignCapacity) {
            String.format(Locale.US, "%.0f%%", value)
          } else {
            String.format(Locale.US, "%.0f mAh", value)
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "Min ${formatVal(rawMin)}",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = "Latest ${formatVal(plotPoints.last().second)}",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
            color = accentColor,
          )
        }

        Canvas(
          modifier = Modifier
            .fillMaxWidth()
            .height(124.dp)
            .semantics { contentDescription = chartDesc },
        ) {
          val topPad = 6.dp.toPx()
          val bottomPad = 6.dp.toPx()
          val chartHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)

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
          plotPoints.forEachIndexed { index, (ts, value) ->
            val x = if (plotPoints.size == 1) {
              size.width / 2f
            } else if (plotPoints.last().first == minTime) {
              (index.toFloat() / (plotPoints.size - 1).toFloat()) * size.width
            } else {
              ((ts - minTime).toFloat() / timeSpan.toFloat()) * size.width
            }
            val yFraction = ((value - yMin) / ySpan).coerceIn(0f, 1f)
            val y = topPad + chartHeight * (1f - yFraction)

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
              colors = listOf(accentColor.copy(alpha = 0.26f), accentColor.copy(alpha = 0.02f)),
              startY = topPad,
              endY = topPad + chartHeight,
            ),
          )
          drawPath(
            path = linePath,
            color = accentColor,
            style = Stroke(
              width = 2.5.dp.toPx(),
              cap = StrokeCap.Round,
              join = StrokeJoin.Round,
            ),
          )

          if (plotPoints.size <= 30) {
            plotPoints.forEachIndexed { index, (ts, value) ->
              val x = if (plotPoints.last().first == minTime) {
                (index.toFloat() / (plotPoints.size - 1).toFloat()) * size.width
              } else {
                ((ts - minTime).toFloat() / timeSpan.toFloat()) * size.width
              }
              val yFraction = ((value - yMin) / ySpan).coerceIn(0f, 1f)
              val y = topPad + chartHeight * (1f - yFraction)
              drawCircle(
                color = accentColor,
                radius = 3.dp.toPx(),
                center = Offset(x, y),
              )
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = BatteryFormatters.formatShortDate(plotPoints.first().first),
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = BatteryFormatters.formatShortDate(plotPoints.last().first),
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}
