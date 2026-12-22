package com.example.data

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
    val usageEvents = try {
      manager.queryEvents(dayStart, nowMillis)
    } catch (_: Exception) {
      return TodayUsageSnapshot(
        hasUsageAccess = true,
        screenOnTimeMillis = null,
        appScreenTimesMs = emptyMap(),
        appLabels = emptyMap(),
      )
    }

    val event = UsageEvents.Event()
    val appOpenTimestamps = mutableMapOf<String, Long>()
    val appDurations = mutableMapOf<String, Long>()
    var screenInteractiveStart: Long? = null
    var screenOnTotalMs = 0L
    var sawScreenEvent = false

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
      val pkg = event.packageName
      val ts = event.timeStamp

      when (event.eventType) {
        resumeEventType -> {
          if (!pkg.isNullOrBlank()) {
            appOpenTimestamps[pkg] = ts
          }
        }
        pauseEventType, UsageEvents.Event.ACTIVITY_STOPPED -> {
          if (!pkg.isNullOrBlank()) {
            val started = appOpenTimestamps.remove(pkg)
            if (started != null && ts > started) {
              appDurations[pkg] = (appDurations[pkg] ?: 0L) + (ts - started)
            }
          }
        }
        UsageEvents.Event.SCREEN_INTERACTIVE -> {
          sawScreenEvent = true
          if (screenInteractiveStart == null) {
            screenInteractiveStart = ts
          }
        }
        UsageEvents.Event.SCREEN_NON_INTERACTIVE -> {
          sawScreenEvent = true
          val started = screenInteractiveStart
          if (started != null && ts > started) {
            screenOnTotalMs += (ts - started)
          }
          screenInteractiveStart = null
        }
      }
    }

    // Close any app still in the foreground at `nowMillis`
    for ((pkg, started) in appOpenTimestamps) {
      if (nowMillis > started) {
        appDurations[pkg] = (appDurations[pkg] ?: 0L) + (nowMillis - started)
      }
    }
    // Close active screen-on interval at `nowMillis`
    screenInteractiveStart?.let { started ->
      if (nowMillis > started) {
        screenOnTotalMs += (nowMillis - started)
      }
    }

    // Fall back to sum of app foreground durations only if no explicit screen events were emitted
    val effectiveScreenOnMs: Long? = when {
      sawScreenEvent -> screenOnTotalMs
      appDurations.isNotEmpty() -> appDurations.values.sum()
      else -> null
    }

    val labels = mutableMapOf<String, String>()
    for (pkg in appDurations.keys) {
      labels[pkg] = resolveAppLabel(pkg)
    }

    return TodayUsageSnapshot(
      hasUsageAccess = true,
      screenOnTimeMillis = effectiveScreenOnMs,
      appScreenTimesMs = appDurations,
      appLabels = labels,
    )
  }

  private fun resolveAppLabel(packageName: String): String {
    return try {
      val info = packageManager.getApplicationInfo(packageName, 0)
      packageManager.getApplicationLabel(info).toString().ifBlank { packageName }
    } catch (_: PackageManager.NameNotFoundException) {
      packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
    } catch (_: Exception) {
      packageName
    }
  }
}
