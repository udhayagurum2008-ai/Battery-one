package com.batteryguard.app.service

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.batteryguard.app.MainActivity
import com.batteryguard.app.R
import com.batteryguard.app.data.AppSettingsPreferences
import com.batteryguard.app.data.UsageAnalyticsCalculator
import com.batteryguard.app.data.local.BatteryGuardDatabase
import com.batteryguard.app.ui.home.BatteryFormatters
import java.util.Calendar
import kotlinx.coroutines.flow.first

object DailySummaryScheduler {
  const val CHANNEL_ID = "daily_summary_channel"
  const val NOTIFICATION_ID = 3001
  const val ACTION_DAILY_SUMMARY = "com.batteryguard.app.service.ACTION_DAILY_SUMMARY"

  fun schedule(context: Context, hourOfDay: Int) {
    val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
    val pendingIntent = buildBroadcastIntent(context)

    val triggerCalendar = Calendar.getInstance().apply {
      set(Calendar.HOUR_OF_DAY, hourOfDay.coerceIn(0, 23))
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
      if (timeInMillis <= System.currentTimeMillis()) {
        add(Calendar.DAY_OF_YEAR, 1)
      }
    }

    try {
      alarmManager.setInexactRepeating(
        AlarmManager.RTC_WAKEUP,
        triggerCalendar.timeInMillis,
        AlarmManager.INTERVAL_DAY,
        pendingIntent,
      )
    } catch (_: Exception) {
      // Safe fallback if system restricts alarm scheduling.
    }
  }

  fun cancel(context: Context) {
    val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
    alarmManager.cancel(buildBroadcastIntent(context))
  }

  fun rescheduleIfEnabled(context: Context) {
    val settings = AppSettingsPreferences(context).readState()
    if (settings.dailySummaryEnabled) {
      schedule(context, settings.dailySummaryHour)
    }
  }

  suspend fun postSummaryNotification(context: Context) {
    if (!BatteryAlertNotifier.canPostNotifications(context)) return
    ensureChannel(context)
    val manager = context.getSystemService(NotificationManager::class.java) ?: return

    val db = BatteryGuardDatabase.getInstance(context)
    val dao = db.batteryHistoryDao()
    val now = System.currentTimeMillis()
    val todayStart = UsageAnalyticsCalculator.startOfDayMillis(now)

    val priorEvent = dao.getLatestEventBefore(todayStart)
    val todayEvents = dao.observeEventsSince(todayStart).first()
    val eventsForSummary = if (priorEvent != null) listOf(priorEvent) + todayEvents else todayEvents
    val todaySessions = dao.observeSessionsSince(todayStart).first()

    val sevenDay = UsageAnalyticsCalculator.computeSevenDayUsage(eventsForSummary, todaySessions, now)
    val todayPoint = sevenDay.lastOrNull()
    val usedText = todayPoint?.batteryPercentUsed?.let { "$it%" }
      ?: context.getString(R.string.value_not_available)
    val chargedCount = todayPoint?.timesCharged ?: 0
    val timesWord = if (chargedCount == 1) {
      context.getString(R.string.summary_time_singular)
    } else {
      context.getString(R.string.summary_time_plural)
    }

    val peakTemp = listOfNotNull(
      todayEvents.mapNotNull { it.temperatureCelsius }.maxOrNull(),
      todaySessions.mapNotNull { it.maxTemperatureCelsius }.maxOrNull(),
    ).maxOrNull()
    val peakTempText = BatteryFormatters.formatTemperature(peakTemp)
      ?: context.getString(R.string.value_not_available)

    val body = context.getString(
      R.string.summary_notif_body,
      usedText,
      chargedCount,
      timesWord,
      peakTempText,
    )

    val openAppIntent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val openPendingIntent = PendingIntent.getActivity(
      context,
      NOTIFICATION_ID,
      openAppIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val notification = NotificationCompat.Builder(context, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_stat_battery_guard)
      .setContentTitle(context.getString(R.string.summary_notif_title))
      .setContentText(body)
      .setStyle(NotificationCompat.BigTextStyle().bigText(body))
      .setPriority(NotificationCompat.PRIORITY_DEFAULT)
      .setAutoCancel(true)
      .setContentIntent(openPendingIntent)
      .build()

    try {
      manager.notify(NOTIFICATION_ID, notification)
    } catch (_: SecurityException) {
      // Notification permission revoked between check and post.
    }
  }

  private fun ensureChannel(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    val channel = NotificationChannel(
      CHANNEL_ID,
      context.getString(R.string.channel_summary_name),
      NotificationManager.IMPORTANCE_DEFAULT,
    ).apply {
      description = context.getString(R.string.channel_summary_desc)
    }
    manager.createNotificationChannel(channel)
  }

  private fun buildBroadcastIntent(context: Context): PendingIntent {
    val intent = Intent(context, DailySummaryReceiver::class.java).apply {
      action = ACTION_DAILY_SUMMARY
    }
    return PendingIntent.getBroadcast(
      context,
      NOTIFICATION_ID,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }
}
