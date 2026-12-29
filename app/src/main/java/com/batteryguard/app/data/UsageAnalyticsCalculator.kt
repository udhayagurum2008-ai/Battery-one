package com.batteryguard.app.data

import com.batteryguard.app.data.local.BatteryEventEntity
import com.batteryguard.app.data.local.ChargingSessionEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class DailyUsagePoint(
  val dayStartMillis: Long,
  val dayLabel: String,
  val batteryPercentUsed: Int?, // null = no events logged that day (never fake 0%)
  val timesCharged: Int,
  val isToday: Boolean,
)

data class AppUsageEstimate(
  val packageName: String,
  val appLabel: String,
  val screenTimeMillis: Long,
  val estimatedPercentUsed: Float?, // null if today's total battery drain is unavailable
  val shareFraction: Float, // 0..1 share of total foreground screen time
)

object UsageAnalyticsCalculator {

  fun startOfDayMillis(timestampMillis: Long): Long {
    val calendar = Calendar.getInstance().apply {
      timeInMillis = timestampMillis
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }
    return calendar.timeInMillis
  }

  fun computeSevenDayUsage(
    events: List<BatteryEventEntity>,
    sessions: List<ChargingSessionEntity>,
    nowMillis: Long,
  ): List<DailyUsagePoint> {
    val todayStart = startOfDayMillis(nowMillis)
    val dayFormat = SimpleDateFormat("EEE", Locale.getDefault())

    val sortedEvents = events.sortedBy { it.timestampMillis }
    val usedByDay = mutableMapOf<Long, Int>()
    val hasEventsByDay = mutableSetOf<Long>()

    var prevEvent: BatteryEventEntity? = null
    for (event in sortedEvents) {
      val dayKey = startOfDayMillis(event.timestampMillis)
      if (event.levelPercent != null) {
        hasEventsByDay.add(dayKey)
      }
      val previous = prevEvent
      if (previous?.levelPercent != null && event.levelPercent != null) {
        val drop = previous.levelPercent - event.levelPercent
        val isSinglePercentChargingDip = drop == 1 && (
          previous.status == ChargeStatus.CHARGING.name ||
            event.status == ChargeStatus.CHARGING.name
          )
        if (drop > 0 && !isSinglePercentChargingDip) {
          usedByDay[dayKey] = (usedByDay[dayKey] ?: 0) + drop
        }
      }
      prevEvent = event
    }

    val chargeCountByDay = sessions.groupingBy { startOfDayMillis(it.startTimeMillis) }.eachCount()

    return (6 downTo 0).map { daysAgo ->
      val calendar = Calendar.getInstance().apply {
        timeInMillis = todayStart
        add(Calendar.DAY_OF_YEAR, -daysAgo)
      }
      val dayStart = calendar.timeInMillis
      val hasData = hasEventsByDay.contains(dayStart)
      DailyUsagePoint(
        dayStartMillis = dayStart,
        dayLabel = dayFormat.format(calendar.time),
        batteryPercentUsed = if (hasData) (usedByDay[dayStart] ?: 0) else null,
        timesCharged = chargeCountByDay[dayStart] ?: 0,
        isToday = daysAgo == 0,
      )
    }
  }

  fun computeAppEstimates(
    rawScreenTimesMs: Map<String, Long>,
    appLabels: Map<String, String>,
    batteryUsedTodayPercent: Int?,
    maxItems: Int = 8,
  ): List<AppUsageEstimate> {
    val meaningful = rawScreenTimesMs
      .filterValues { it >= MIN_APP_SCREEN_TIME_MS }
      .entries
      .sortedByDescending { it.value }

    val totalScreenMs = meaningful.sumOf { it.value }
    if (totalScreenMs <= 0L) return emptyList()

    return meaningful
      .take(maxItems)
      .map { (pkg, timeMs) ->
        val share = (timeMs.toDouble() / totalScreenMs.toDouble()).toFloat().coerceIn(0f, 1f)
        val estimatedPercent = if (batteryUsedTodayPercent != null && batteryUsedTodayPercent > 0) {
          share * batteryUsedTodayPercent.toFloat()
        } else {
          null
        }
        AppUsageEstimate(
          packageName = pkg,
          appLabel = appLabels[pkg] ?: pkg.substringAfterLast('.'),
          screenTimeMillis = timeMs,
          estimatedPercentUsed = estimatedPercent,
          shareFraction = share,
        )
      }
  }

  private const val MIN_APP_SCREEN_TIME_MS = 10_000L // Ignore < 10s transient launches
}
