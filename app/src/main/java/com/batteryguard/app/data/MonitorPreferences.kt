package com.batteryguard.app.data

import android.content.Context

class MonitorPreferences(context: Context) {
  private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  var isMonitoringEnabled: Boolean
    get() = prefs.getBoolean(KEY_MONITORING_ENABLED, false)
    set(value) {
      prefs.edit().putBoolean(KEY_MONITORING_ENABLED, value).apply()
    }

  companion object {
    private const val PREFS_NAME = "battery_guard_prefs"
    private const val KEY_MONITORING_ENABLED = "monitoring_enabled"
  }
}
