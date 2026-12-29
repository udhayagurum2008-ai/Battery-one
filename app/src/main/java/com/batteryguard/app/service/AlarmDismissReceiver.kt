package com.batteryguard.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmDismissReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context?, intent: Intent?) {
    if (context == null || intent?.action != BatteryAlertNotifier.ACTION_DISMISS_ALARM) return
    val id = if (intent.hasExtra(BatteryAlertNotifier.EXTRA_NOTIFICATION_ID)) {
      intent.getIntExtra(BatteryAlertNotifier.EXTRA_NOTIFICATION_ID, -1).takeIf { it > 0 }
    } else {
      null
    }
    BatteryAlertNotifier.dismissAlarm(context, id)
  }
}
