package com.batteryguard.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.batteryguard.app.MainActivity
import com.batteryguard.app.R
import com.batteryguard.app.data.AlertEvaluator
import com.batteryguard.app.data.AlertPreferences
import com.batteryguard.app.data.AppSettingsPreferences
import com.batteryguard.app.data.BatteryEventTracker
import com.batteryguard.app.data.BatteryReading
import com.batteryguard.app.data.BatterySnapshotParser
import com.batteryguard.app.data.ChargeStatus
import com.batteryguard.app.data.ChargingHistoryRepository
import com.batteryguard.app.data.CyclePreferences
import com.batteryguard.app.data.MonitorPreferences
import com.batteryguard.app.data.local.BatteryGuardDatabase
import com.batteryguard.app.ui.home.BatteryFormatters
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class BatteryMonitorService : Service() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val processMutex = Mutex()

  private lateinit var repository: ChargingHistoryRepository
  private lateinit var tracker: BatteryEventTracker
  private lateinit var prefs: MonitorPreferences
  private lateinit var alertPreferences: AlertPreferences
  private lateinit var cyclePreferences: CyclePreferences
  private lateinit var appSettingsPreferences: AppSettingsPreferences
  private val alertEvaluator = AlertEvaluator()
  private lateinit var notificationManager: NotificationManager

  private var lastNotifLevel: Int? = null
  private var lastNotifStatus: ChargeStatus? = null
  private var lastNotifTemp: Float? = null
  private var lastNotifTimestampMs: Long = 0L
  private var lastHealthPruneMs: Long = 0L
  private var isReceiverRegistered = false

  private val batteryReceiver = object : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
      if (intent?.action != Intent.ACTION_BATTERY_CHANGED) return
      handleBatteryIntent(intent)
    }
  }

  override fun onCreate() {
    super.onCreate()
    val db = BatteryGuardDatabase.getInstance(applicationContext)
    repository = ChargingHistoryRepository(db.batteryHistoryDao())
    tracker = BatteryEventTracker(repository)
    prefs = MonitorPreferences(applicationContext)
    alertPreferences = AlertPreferences(applicationContext)
    cyclePreferences = CyclePreferences(applicationContext)
    appSettingsPreferences = AppSettingsPreferences(applicationContext)
    notificationManager = getSystemService(NotificationManager::class.java)

    ensureNotificationChannel()
    BatteryAlertNotifier.ensureChannels(applicationContext)
    val startedForeground = try {
      startInForeground(initialNotification())
      true
    } catch (_: Exception) {
      prefs.isMonitoringEnabled = false
      _isRunning.value = false
      stopSelf()
      false
    }
    if (!startedForeground) return

    val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
    val stickyIntent = ContextCompat.registerReceiver(
      this,
      batteryReceiver,
      filter,
      ContextCompat.RECEIVER_NOT_EXPORTED,
    )
    isReceiverRegistered = true
    _isRunning.value = true

    if (stickyIntent != null) {
      handleBatteryIntent(stickyIntent)
    }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP) {
      prefs.isMonitoringEnabled = false
      stopMonitoring()
      return START_NOT_STICKY
    }
    if (!isReceiverRegistered) {
      return START_NOT_STICKY
    }
    prefs.isMonitoringEnabled = true
    _isRunning.value = true
    return START_STICKY
  }

  override fun onDestroy() {
    if (isReceiverRegistered) {
      try {
        unregisterReceiver(batteryReceiver)
      } catch (_: IllegalArgumentException) {
        // Already unregistered.
      }
      isReceiverRegistered = false
    }
    alertPreferences.release()
    cyclePreferences.release()
    appSettingsPreferences.release()
    _isRunning.value = false
    serviceScope.cancel()
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  private fun startInForeground(notification: Notification) {
    val foregroundServiceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
    } else {
      0
    }
    ServiceCompat.startForeground(
      this,
      NOTIFICATION_ID,
      notification,
      foregroundServiceType,
    )
  }

  private fun stopMonitoring() {
    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  private fun handleBatteryIntent(intent: Intent) {
    val manager = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    val currentMicroAmps = try {
      val value = manager?.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
      if (value == null || value == Long.MIN_VALUE || value == Int.MIN_VALUE.toLong()) null else value
    } catch (_: Exception) {
      null
    }

    val now = System.currentTimeMillis()
    val reading = BatterySnapshotParser.parse(
      intent = intent,
      currentNowMicroAmps = currentMicroAmps,
      timestampMillis = now,
    )

    val chargeCounterMicroAh = try {
      val value = manager?.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
      if (value == null || value == Long.MIN_VALUE || value == Int.MIN_VALUE.toLong()) null else value
    } catch (_: Exception) {
      null
    }

    updateNotificationIfChanged(reading)
    cyclePreferences.recordReading(reading)

    val settings = alertPreferences.readSettings()
    val triggeredAlerts = alertEvaluator.evaluate(reading, settings)
    triggeredAlerts.forEach { event ->
      BatteryAlertNotifier.dispatch(applicationContext, event)
    }

    serviceScope.launch {
      processMutex.withLock {
        val sampleEntity = appSettingsPreferences.recordHealthSample(
          chargeCounterMicroAh = chargeCounterMicroAh,
          levelPercent = reading.levelPercent,
          timestampMillis = now,
        )
        if (sampleEntity != null) {
          repository.insertHealthSample(sampleEntity)
        }
        if (now - lastHealthPruneMs >= HEALTH_PRUNE_INTERVAL_MS) {
          val cutoff = now - HEALTH_RETENTION_MS
          if (cutoff > 0L) {
            repository.pruneHealthSamplesOlderThan(cutoff)
          }
          lastHealthPruneMs = now
        }
        tracker.processReading(reading)
      }
    }
  }

  private fun updateNotificationIfChanged(reading: BatteryReading) {
    val now = reading.updatedAtMillis
    val levelOrStatusChanged = reading.levelPercent != lastNotifLevel || reading.status != lastNotifStatus
    val tempChanged = reading.temperatureCelsius != lastNotifTemp
    val tempDeltaSignificant = when {
      reading.temperatureCelsius == null && lastNotifTemp == null -> false
      reading.temperatureCelsius == null || lastNotifTemp == null -> true
      else -> abs(reading.temperatureCelsius - lastNotifTemp!!) >= MIN_NOTIF_TEMP_DELTA_C
    }
    val throttleElapsed = (now - lastNotifTimestampMs) >= MIN_NOTIF_UPDATE_INTERVAL_MS
    val shouldNotify = lastNotifTimestampMs == 0L ||
      levelOrStatusChanged ||
      tempDeltaSignificant ||
      (tempChanged && throttleElapsed)

    if (!shouldNotify) return
    if (!BatteryAlertNotifier.canPostNotifications(this)) return

    val levelText = reading.levelPercent?.let { "$it%" } ?: getString(R.string.value_not_available)
    val statusText = when (reading.status) {
      ChargeStatus.CHARGING -> getString(R.string.status_charging)
      ChargeStatus.DISCHARGING -> getString(R.string.status_discharging)
      ChargeStatus.FULL -> getString(R.string.status_full)
      ChargeStatus.NOT_CHARGING -> getString(R.string.status_not_charging)
      ChargeStatus.UNKNOWN -> getString(R.string.status_unknown)
    }
    val tempText = BatteryFormatters.formatTemperature(reading.temperatureCelsius)
    val contentText = if (tempText != null) {
      getString(R.string.monitor_notif_text_full, levelText, statusText, tempText)
    } else {
      getString(R.string.monitor_notif_text_no_temp, levelText, statusText)
    }

    try {
      notificationManager.notify(NOTIFICATION_ID, buildNotification(contentText))
      lastNotifLevel = reading.levelPercent
      lastNotifStatus = reading.status
      lastNotifTemp = reading.temperatureCelsius
      lastNotifTimestampMs = now
    } catch (_: SecurityException) {
      // Notifications disabled or revoked concurrently.
    }
  }

  private fun initialNotification(): Notification {
    return buildNotification(getString(R.string.monitor_notif_waiting))
  }

  private fun buildNotification(contentText: String): Notification {
    val openIntent = Intent(this, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val pendingIntent = PendingIntent.getActivity(
      this,
      0,
      openIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_stat_battery_guard)
      .setContentTitle(getString(R.string.monitor_notif_title))
      .setContentText(contentText)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setSilent(true)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .setCategory(NotificationCompat.CATEGORY_SERVICE)
      .setContentIntent(pendingIntent)
      .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
      .build()
  }

  private fun ensureNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel = NotificationChannel(
        CHANNEL_ID,
        getString(R.string.monitor_channel_name),
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        description = getString(R.string.monitor_channel_description)
        setShowBadge(false)
        enableVibration(false)
        enableLights(false)
      }
      notificationManager.createNotificationChannel(channel)
    }
  }

  companion object {
    const val ACTION_START = "com.batteryguard.app.service.ACTION_START_MONITOR"
    const val ACTION_STOP = "com.batteryguard.app.service.ACTION_STOP_MONITOR"
    private const val CHANNEL_ID = "battery_monitor_channel"
    private const val NOTIFICATION_ID = 1001
    private const val MIN_NOTIF_TEMP_DELTA_C = 1.0f
    private const val MIN_NOTIF_UPDATE_INTERVAL_MS = 30_000L
    private const val HEALTH_PRUNE_INTERVAL_MS = 24L * 60L * 60L * 1000L
    private const val HEALTH_RETENTION_MS = 365L * 24L * 60L * 60L * 1000L

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    fun start(context: Context): Boolean {
      val monitorPrefs = MonitorPreferences(context)
      val intent = Intent(context, BatteryMonitorService::class.java).apply {
        action = ACTION_START
      }
      return try {
        ContextCompat.startForegroundService(context, intent)
        monitorPrefs.isMonitoringEnabled = true
        true
      } catch (_: Exception) {
        monitorPrefs.isMonitoringEnabled = false
        _isRunning.value = false
        false
      }
    }

    fun stop(context: Context) {
      MonitorPreferences(context).isMonitoringEnabled = false
      val intent = Intent(context, BatteryMonitorService::class.java).apply {
        action = ACTION_STOP
      }
      try {
        context.stopService(intent)
      } catch (_: Exception) {
        // Service not running.
      }
      _isRunning.value = false
    }
  }
}
