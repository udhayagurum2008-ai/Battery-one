package com.batteryguard.app.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.batteryguard.app.MainActivity
import com.batteryguard.app.R
import com.batteryguard.app.data.AlertEvent
import com.batteryguard.app.ui.home.BatteryFormatters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Pure registry tracking active loud alarms independently by notification ID so dismissing
 * one alarm never clears the banner while another insistent alarm is still active.
 */
class ActiveAlarmRegistry {
  private val lock = Any()
  private val entries = linkedMapOf<Int, String>()

  private val _activeAlarmTitle = MutableStateFlow<String?>(null)
  val activeAlarmTitle: StateFlow<String?> = _activeAlarmTitle.asStateFlow()

  private val _activeAlarmId = MutableStateFlow<Int?>(null)
  val activeAlarmId: StateFlow<Int?> = _activeAlarmId.asStateFlow()

  private val _activeAlarmCount = MutableStateFlow(0)
  val activeAlarmCount: StateFlow<Int> = _activeAlarmCount.asStateFlow()

  fun markActive(notificationId: Int, title: String) {
    synchronized(lock) {
      // Re-insert so the newest alarm is surfaced first.
      entries.remove(notificationId)
      entries[notificationId] = title
      publishLocked()
    }
  }

  fun dismiss(notificationId: Int? = null): Set<Int> {
    synchronized(lock) {
      val dismissedIds = if (notificationId != null) {
        if (entries.remove(notificationId) != null) setOf(notificationId) else setOf(notificationId)
      } else {
        val all = entries.keys.toSet()
        entries.clear()
        all
      }
      publishLocked()
      return dismissedIds
    }
  }

  fun clear() {
    synchronized(lock) {
      entries.clear()
      publishLocked()
    }
  }

  private fun publishLocked() {
    val latest = entries.entries.lastOrNull()
    _activeAlarmId.value = latest?.key
    _activeAlarmTitle.value = latest?.value
    _activeAlarmCount.value = entries.size
  }
}

object BatteryAlertNotifier {
  const val WARM_CHANNEL_ID = "battery_warm_channel"
  const val ALARM_CHANNEL_ID = "battery_alarm_channel"

  const val WARM_NOTIFICATION_ID = 2001
  const val HOT_ALARM_NOTIFICATION_ID = 2002
  const val CHARGE_LIMIT_NOTIFICATION_ID = 2003
  const val CHARGE_100_NOTIFICATION_ID = 2004

  const val ACTION_DISMISS_ALARM = "com.batteryguard.app.service.ACTION_DISMISS_ALARM"
  const val EXTRA_NOTIFICATION_ID = "extra_notification_id"

  private val registry = ActiveAlarmRegistry()

  val activeAlarmTitle: StateFlow<String?> = registry.activeAlarmTitle
  val activeAlarmId: StateFlow<Int?> = registry.activeAlarmId
  val activeAlarmCount: StateFlow<Int> = registry.activeAlarmCount

  fun canPostNotifications(context: Context): Boolean {
    val hasRuntimePermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
    return hasRuntimePermission && NotificationManagerCompat.from(context).areNotificationsEnabled()
  }

  fun ensureChannels(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(NotificationManager::class.java) ?: return

    val warmChannel = NotificationChannel(
      WARM_CHANNEL_ID,
      context.getString(R.string.channel_warm_name),
      NotificationManager.IMPORTANCE_HIGH,
    ).apply {
      description = context.getString(R.string.channel_warm_desc)
      enableVibration(true)
      vibrationPattern = longArrayOf(0, 220, 120, 220)
    }

    val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
      ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
    val alarmAudioAttributes = AudioAttributes.Builder()
      .setUsage(AudioAttributes.USAGE_ALARM)
      .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
      .build()

    val alarmChannel = NotificationChannel(
      ALARM_CHANNEL_ID,
      context.getString(R.string.channel_alarm_name),
      NotificationManager.IMPORTANCE_HIGH,
    ).apply {
      description = context.getString(R.string.channel_alarm_desc)
      enableVibration(true)
      vibrationPattern = longArrayOf(0, 500, 250, 500, 250, 500)
      setSound(alarmSound, alarmAudioAttributes)
    }

    manager.createNotificationChannel(warmChannel)
    manager.createNotificationChannel(alarmChannel)
  }

  fun dispatch(context: Context, event: AlertEvent) {
    ensureChannels(context)
    when (event) {
      is AlertEvent.WarmTemperature -> {
        val tempText = BatteryFormatters.formatTemperature(event.tempCelsius) ?: "${event.tempCelsius} °C"
        showWarmNotification(
          context = context,
          body = context.getString(R.string.notif_warm_body, tempText, event.limitC),
        )
      }
      is AlertEvent.HotTemperature -> {
        val tempText = BatteryFormatters.formatTemperature(event.tempCelsius) ?: "${event.tempCelsius} °C"
        showLoudAlarm(
          context = context,
          notificationId = HOT_ALARM_NOTIFICATION_ID,
          title = context.getString(R.string.notif_hot_title),
          body = context.getString(R.string.notif_hot_body, tempText, event.limitC),
        )
      }
      is AlertEvent.ChargeLimitReached -> {
        showLoudAlarm(
          context = context,
          notificationId = CHARGE_LIMIT_NOTIFICATION_ID,
          title = context.getString(R.string.notif_charge_limit_title, event.targetPercent),
          body = context.getString(
            R.string.notif_charge_limit_body,
            event.levelPercent,
            event.targetPercent,
          ),
        )
      }
      is AlertEvent.ChargeReached100 -> {
        showLoudAlarm(
          context = context,
          notificationId = CHARGE_100_NOTIFICATION_ID,
          title = context.getString(R.string.notif_charge_100_title),
          body = context.getString(R.string.notif_charge_100_body),
        )
      }
    }
  }

  fun showTestWarm(context: Context) {
    ensureChannels(context)
    showWarmNotification(
      context = context,
      body = context.getString(R.string.notif_warm_test_body),
    )
  }

  fun showTestAlarm(context: Context) {
    ensureChannels(context)
    showLoudAlarm(
      context = context,
      notificationId = HOT_ALARM_NOTIFICATION_ID,
      title = context.getString(R.string.notif_hot_title),
      body = context.getString(R.string.notif_hot_test_body),
    )
  }

  fun dismissAlarm(context: Context, notificationId: Int? = null) {
    val manager = context.getSystemService(NotificationManager::class.java)
    if (notificationId != null) {
      manager?.cancel(notificationId)
      registry.dismiss(notificationId)
    } else {
      val activeIds = registry.dismiss(null)
      (activeIds + setOf(HOT_ALARM_NOTIFICATION_ID, CHARGE_LIMIT_NOTIFICATION_ID, CHARGE_100_NOTIFICATION_ID))
        .forEach { id -> manager?.cancel(id) }
    }
  }

  private fun showWarmNotification(context: Context, body: String): Boolean {
    if (!canPostNotifications(context)) return false
    val manager = context.getSystemService(NotificationManager::class.java) ?: return false
    val openIntent = buildOpenAppPendingIntent(context, WARM_NOTIFICATION_ID)

    val notification = NotificationCompat.Builder(context, WARM_CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_stat_battery_guard)
      .setContentTitle(context.getString(R.string.notif_warm_title))
      .setContentText(body)
      .setStyle(NotificationCompat.BigTextStyle().bigText(body))
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setCategory(NotificationCompat.CATEGORY_STATUS)
      .setAutoCancel(true)
      .setContentIntent(openIntent)
      .build()

    return try {
      manager.notify(WARM_NOTIFICATION_ID, notification)
      true
    } catch (_: SecurityException) {
      false
    }
  }

  private fun showLoudAlarm(
    context: Context,
    notificationId: Int,
    title: String,
    body: String,
  ): Boolean {
    if (!canPostNotifications(context)) return false
    val manager = context.getSystemService(NotificationManager::class.java) ?: return false
    val openIntent = buildOpenAppPendingIntent(context, notificationId)
    val dismissIntent = buildDismissPendingIntent(context, notificationId)
    val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
      ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)

    val notification = NotificationCompat.Builder(context, ALARM_CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_stat_battery_guard)
      .setContentTitle(title)
      .setContentText(body)
      .setStyle(NotificationCompat.BigTextStyle().bigText(body))
      .setPriority(NotificationCompat.PRIORITY_MAX)
      .setCategory(NotificationCompat.CATEGORY_ALARM)
      .setSound(alarmSound)
      .setVibrate(longArrayOf(0, 500, 250, 500, 250, 500))
      .setAutoCancel(true)
      .setContentIntent(openIntent)
      .setDeleteIntent(dismissIntent)
      .addAction(0, context.getString(R.string.notif_action_dismiss), dismissIntent)
      .build()

    // Loop the alarm ringtone until the user dismisses or taps the notification
    notification.flags = notification.flags or Notification.FLAG_INSISTENT

    return try {
      manager.notify(notificationId, notification)
      registry.markActive(notificationId, title)
      true
    } catch (_: SecurityException) {
      false
    }
  }

  private fun buildOpenAppPendingIntent(context: Context, requestCode: Int): PendingIntent {
    val intent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    return PendingIntent.getActivity(
      context,
      requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  private fun buildDismissPendingIntent(context: Context, notificationId: Int): PendingIntent {
    val intent = Intent(context, AlarmDismissReceiver::class.java).apply {
      action = ACTION_DISMISS_ALARM
      putExtra(EXTRA_NOTIFICATION_ID, notificationId)
    }
    return PendingIntent.getBroadcast(
      context,
      notificationId,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }
}
