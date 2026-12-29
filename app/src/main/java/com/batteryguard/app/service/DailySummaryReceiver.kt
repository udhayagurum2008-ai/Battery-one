package com.batteryguard.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.batteryguard.app.data.AppSettingsPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class DailySummaryReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context?, intent: Intent?) {
    if (context == null || intent?.action != DailySummaryScheduler.ACTION_DAILY_SUMMARY) return
    val settings = AppSettingsPreferences(context).readState()
    if (!settings.dailySummaryEnabled) return

    val pendingResult = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
      try {
        DailySummaryScheduler.postSummaryNotification(context.applicationContext)
      } finally {
        pendingResult.finish()
      }
    }
  }
}
