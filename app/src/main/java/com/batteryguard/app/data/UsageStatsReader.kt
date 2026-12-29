package com.batteryguard.app.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process

data class TodayUsageSnapshot(
  val hasUsageAccess: Boolean,
  val screenOnTimeMillis: Long?, // null when permission missing or unavailable
  val appScreenTimesMs: Map<String, Long>,
  val appLabels: Map<String, String>,
)

enum class RawUsageEventType {
  ACTIVITY_RESUMED,
  ACTIVITY_PAUSED,
  ACTIVITY_STOPPED,
  SCREEN_INTERACTIVE,
  SCREEN_NON_INTERACTIVE,
  KEYGUARD_SHOWN,
  KEYGUARD_HIDDEN,
  DEVICE_SHUTDOWN,
  DEVICE_STARTUP,
}

data class RawUsageEvent(
  val eventType: RawUsageEventType,
  val packageName: String?,
  val timestampMillis: Long,
)

data class AggregatedUsageResult(
  val screenOnTimeMillis: Long?,
  val appScreenTimesMs: Map<String, Long>,
)

/**
 * Pure, testable aggregator for Android UsageEvents that:
 * - Closes lingering foreground/screen sessions on SCREEN_NON_INTERACTIVE, KEYGUARD_SHOWN, and DEVICE_SHUTDOWN.
 * - Drops unclosed intervals across DEVICE_STARTUP so reboot/crash downtime is never counted as screen time.
 * - Caps unclosed intervals at [maxUnclosedSessionMs] when events stop unexpectedly.
 * - Merges overlapping intervals (split-screen / multi-resume) for screen-on time and per-package activity stacks.
 * - Clamps all intervals cleanly to [dayStartMillis, nowMillis] so sessions starting before midnight work accurately.
 */
object UsageEventsAggregator {
  const val DEFAULT_MAX_UNCLOSED_SESSION_MS = 30L * 60_000L

  fun aggregate(
    events: List<RawUsageEvent>,
    dayStartMillis: Long,
    nowMillis: Long,
    maxUnclosedSessionMs: Long = DEFAULT_MAX_UNCLOSED_SESSION_MS,
  ): AggregatedUsageResult {
    if (nowMillis <= dayStartMillis || events.isEmpty()) {
      return AggregatedUsageResult(screenOnTimeMillis = null, appScreenTimesMs = emptyMap())
    }

    val sortedEvents = events.sortedBy { it.timestampMillis }
    val appOpenTimestamps = mutableMapOf<String, Long>()
    val appIntervals = mutableMapOf<String, MutableList<Pair<Long, Long>>>()
    val screenIntervals = mutableListOf<Pair<Long, Long>>()
    var screenInteractiveStart: Long? = null
    var sawScreenEvent = false
    var screenKnownOff = false

    fun addClampedInterval(
      target: MutableList<Pair<Long, Long>>,
      rawStart: Long,
      rawEnd: Long,
    ) {
      val clampedStart = maxOf(rawStart, dayStartMillis)
      val clampedEnd = minOf(rawEnd, nowMillis)
      if (clampedEnd > clampedStart) {
        target.add(clampedStart to clampedEnd)
      }
    }

    fun closeApp(pkg: String, endTs: Long) {
      val started = appOpenTimestamps.remove(pkg) ?: return
      if (endTs > started) {
        addClampedInterval(appIntervals.getOrPut(pkg) { mutableListOf() }, started, endTs)
      }
    }

    fun closeAllApps(endTs: Long) {
      val openPackages = appOpenTimestamps.keys.toList()
      for (pkg in openPackages) {
        closeApp(pkg, endTs)
      }
    }

    fun closeScreen(endTs: Long) {
      val started = screenInteractiveStart ?: return
      if (endTs > started) {
        addClampedInterval(screenIntervals, started, endTs)
      }
      screenInteractiveStart = null
    }

    for (event in sortedEvents) {
      val ts = event.timestampMillis
      if (ts > nowMillis) continue
      val pkg = event.packageName

      when (event.eventType) {
        RawUsageEventType.ACTIVITY_RESUMED -> {
          if (!pkg.isNullOrBlank() && !(sawScreenEvent && screenKnownOff)) {
            // Keep the earliest active resume timestamp so overlapping activities in the same package aren't lost.
            if (!appOpenTimestamps.containsKey(pkg)) {
              appOpenTimestamps[pkg] = ts
            }
          }
        }
        RawUsageEventType.ACTIVITY_PAUSED, RawUsageEventType.ACTIVITY_STOPPED -> {
          if (!pkg.isNullOrBlank()) {
            closeApp(pkg, ts)
          }
        }
        RawUsageEventType.SCREEN_INTERACTIVE -> {
          sawScreenEvent = true
          screenKnownOff = false
          if (screenInteractiveStart == null) {
            screenInteractiveStart = ts
          }
        }
        RawUsageEventType.KEYGUARD_HIDDEN -> {
          screenKnownOff = false
        }
        RawUsageEventType.SCREEN_NON_INTERACTIVE -> {
          sawScreenEvent = true
          screenKnownOff = true
          closeAllApps(ts)
          closeScreen(ts)
        }
        RawUsageEventType.KEYGUARD_SHOWN -> {
          sawScreenEvent = true
          screenKnownOff = true
          closeAllApps(ts)
          closeScreen(ts)
        }
        RawUsageEventType.DEVICE_SHUTDOWN -> {
          sawScreenEvent = true
          screenKnownOff = true
          closeAllApps(ts)
          closeScreen(ts)
        }
        RawUsageEventType.DEVICE_STARTUP -> {
          // A reboot happened; any still-open intervals missed shutdown/pause and must not span powered-off time.
          appOpenTimestamps.clear()
          screenInteractiveStart = null
          screenKnownOff = false
        }
      }
    }

    // Close any remaining active intervals cautiously, never blindly spanning idle/missed-pause hours to nowMillis.
    if (!(sawScreenEvent && screenKnownOff)) {
      for ((pkg, started) in appOpenTimestamps.toMap()) {
        val boundedEnd = minOf(nowMillis, started + maxUnclosedSessionMs)
        if (boundedEnd > started) {
          addClampedInterval(appIntervals.getOrPut(pkg) { mutableListOf() }, started, boundedEnd)
        }
      }
      screenInteractiveStart?.let { started ->
        val boundedEnd = minOf(nowMillis, started + maxUnclosedSessionMs)
        if (boundedEnd > started) {
          addClampedInterval(screenIntervals, started, boundedEnd)
        }
      }
    }

    val mergedPerApp = appIntervals
      .mapValues { (_, intervals) -> mergedDurationMillis(intervals) }
      .filterValues { it > 0L }

    val allAppIntervals = appIntervals.values.flatten()
    val mergedScreenOnFromApps = mergedDurationMillis(allAppIntervals)
    val mergedScreenOnEvents = mergedDurationMillis(screenIntervals)

    val effectiveScreenOnMs: Long? = when {
      sawScreenEvent && (mergedScreenOnEvents > 0L || screenIntervals.isNotEmpty()) -> mergedScreenOnEvents
      mergedScreenOnFromApps > 0L -> mergedScreenOnFromApps
      sawScreenEvent -> 0L
      else -> null
    }

    return AggregatedUsageResult(
      screenOnTimeMillis = effectiveScreenOnMs,
      appScreenTimesMs = mergedPerApp,
    )
  }

  internal fun mergedDurationMillis(intervals: List<Pair<Long, Long>>): Long {
    if (intervals.isEmpty()) return 0L
    val sorted = intervals
      .filter { it.second > it.first }
      .sortedWith(compareBy({ it.first }, { it.second }))
    if (sorted.isEmpty()) return 0L

    var total = 0L
    var currentStart = sorted[0].first
    var currentEnd = sorted[0].second

    for (i in 1 until sorted.size) {
      val (nextStart, nextEnd) = sorted[i]
      if (nextStart <= currentEnd) {
        if (nextEnd > currentEnd) currentEnd = nextEnd
      } else {
        total += currentEnd - currentStart
        currentStart = nextStart
        currentEnd = nextEnd
      }
    }
    total += currentEnd - currentStart
    return total
  }
}

class UsageStatsReader(
  context: Context,
) {
  private val appContext = context.applicationContext
  private val usageStatsManager =
    appContext.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
  private val packageManager = appContext.packageManager

  fun hasUsageAccess(): Boolean {
    val appOps = appContext.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
    val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      appOps.unsafeCheckOpNoThrow(
        AppOpsManager.OPSTR_GET_USAGE_STATS,
        Process.myUid(),
        appContext.packageName,
      )
    } else {
      @Suppress("DEPRECATION")
      appOps.checkOpNoThrow(
        AppOpsManager.OPSTR_GET_USAGE_STATS,
        Process.myUid(),
        appContext.packageName,
      )
    }
    return mode == AppOpsManager.MODE_ALLOWED
  }

  fun readTodayUsage(nowMillis: Long = System.currentTimeMillis()): TodayUsageSnapshot {
    if (!hasUsageAccess()) {
      return TodayUsageSnapshot(
        hasUsageAccess = false,
        screenOnTimeMillis = null,
        appScreenTimesMs = emptyMap(),
        appLabels = emptyMap(),
      )
    }

    val manager = usageStatsManager ?: return TodayUsageSnapshot(
      hasUsageAccess = true,
      screenOnTimeMillis = null,
      appScreenTimesMs = emptyMap(),
      appLabels = emptyMap(),
    )

    val dayStart = UsageAnalyticsCalculator.startOfDayMillis(nowMillis)
    // Look back 24 hours so sessions that began before midnight are carried in and clamped at dayStart.
    val lookbackStart = (dayStart - PRE_MIDNIGHT_LOOKBACK_MS).coerceAtLeast(0L)
    val usageEvents = try {
      manager.queryEvents(lookbackStart, nowMillis)
    } catch (_: Exception) {
      return TodayUsageSnapshot(
        hasUsageAccess = true,
        screenOnTimeMillis = null,
        appScreenTimesMs = emptyMap(),
        appLabels = emptyMap(),
      )
    }

    val event = UsageEvents.Event()
    val rawEvents = mutableListOf<RawUsageEvent>()
    val resumeEventType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      UsageEvents.Event.ACTIVITY_RESUMED
    } else {
      @Suppress("DEPRECATION")
      UsageEvents.Event.MOVE_TO_FOREGROUND
    }
    val pauseEventType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      UsageEvents.Event.ACTIVITY_PAUSED
    } else {
      @Suppress("DEPRECATION")
      UsageEvents.Event.MOVE_TO_BACKGROUND
    }

    while (usageEvents.hasNextEvent()) {
      usageEvents.getNextEvent(event)
      val mappedType = when (event.eventType) {
        resumeEventType -> RawUsageEventType.ACTIVITY_RESUMED
        pauseEventType -> RawUsageEventType.ACTIVITY_PAUSED
        UsageEvents.Event.ACTIVITY_STOPPED -> RawUsageEventType.ACTIVITY_STOPPED
        UsageEvents.Event.SCREEN_INTERACTIVE -> RawUsageEventType.SCREEN_INTERACTIVE
        UsageEvents.Event.SCREEN_NON_INTERACTIVE -> RawUsageEventType.SCREEN_NON_INTERACTIVE
        else -> mapOptionalLifecycleEvent(event.eventType)
      } ?: continue

      rawEvents.add(
        RawUsageEvent(
          eventType = mappedType,
          packageName = event.packageName,
          timestampMillis = event.timeStamp,
        ),
      )
    }

    val aggregated = UsageEventsAggregator.aggregate(
      events = rawEvents,
      dayStartMillis = dayStart,
      nowMillis = nowMillis,
    )

    val labels = mutableMapOf<String, String>()
    for (pkg in aggregated.appScreenTimesMs.keys) {
      labels[pkg] = resolveAppLabel(pkg)
    }

    return TodayUsageSnapshot(
      hasUsageAccess = true,
      screenOnTimeMillis = aggregated.screenOnTimeMillis,
      appScreenTimesMs = aggregated.appScreenTimesMs,
      appLabels = labels,
    )
  }

  private fun mapOptionalLifecycleEvent(eventType: Int): RawUsageEventType? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      when (eventType) {
        UsageEvents.Event.KEYGUARD_SHOWN -> return RawUsageEventType.KEYGUARD_SHOWN
        UsageEvents.Event.KEYGUARD_HIDDEN -> return RawUsageEventType.KEYGUARD_HIDDEN
      }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      if (eventType == UsageEvents.Event.DEVICE_SHUTDOWN) {
        return RawUsageEventType.DEVICE_SHUTDOWN
      }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
      if (eventType == UsageEvents.Event.DEVICE_STARTUP) {
        return RawUsageEventType.DEVICE_STARTUP
      }
    }
    return null
  }

  private fun resolveAppLabel(packageName: String): String {
    return try {
      val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        packageManager.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
      } else {
        @Suppress("DEPRECATION")
        packageManager.getApplicationInfo(packageName, 0)
      }
      packageManager.getApplicationLabel(info).toString().ifBlank { packageName }
    } catch (_: PackageManager.NameNotFoundException) {
      packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
    } catch (_: Exception) {
      packageName
    }
  }

  companion object {
    private const val PRE_MIDNIGHT_LOOKBACK_MS = 24L * 60L * 60L * 1000L
  }
}
