package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.MonitorPreferences

class BootReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context?, intent: Intent?) {
    if (context == null || intent == null) return
    val action = intent.action
    if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
      return
    }
    if (MonitorPreferences(context).isMonitoringEnabled) {
      BatteryMonitorService.start(context)
    }
    DailySummaryScheduler.rescheduleIfEnabled(context)
  }
}
