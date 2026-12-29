package com.batteryguard.app.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

interface BatteryDataSource {
  fun readCurrentSnapshot(): BatteryReading
  fun observeBatteryChanges(): Flow<BatteryReading>
}

class AndroidBatteryRepository(
  context: Context,
) : BatteryDataSource {

  private val appContext = context.applicationContext
  private val batteryManager = appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager

  override fun readCurrentSnapshot(): BatteryReading {
    val stickyIntent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    return parseIntent(stickyIntent)
  }

  override fun observeBatteryChanges(): Flow<BatteryReading> = callbackFlow {
    val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
    val receiver = object : BroadcastReceiver() {
      override fun onReceive(context: Context?, intent: Intent?) {
        trySend(parseIntent(intent))
      }
    }

    val stickyIntent = ContextCompat.registerReceiver(
      appContext,
      receiver,
      filter,
      ContextCompat.RECEIVER_NOT_EXPORTED,
    )
    trySend(parseIntent(stickyIntent))

    awaitClose {
      try {
        appContext.unregisterReceiver(receiver)
      } catch (_: IllegalArgumentException) {
        // Receiver was already unregistered.
      }
    }
  }

  private fun parseIntent(intent: Intent?): BatteryReading {
    val rawCurrentMicroAmps = readLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
    val chargeCounterMicroAh = readLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
      ?.takeIf { it > 0L }
    return BatterySnapshotParser.parse(
      intent = intent,
      currentNowMicroAmps = rawCurrentMicroAmps,
      timestampMillis = System.currentTimeMillis(),
    ).copy(chargeCounterMicroAh = chargeCounterMicroAh)
  }

  private fun readLongProperty(property: Int): Long? {
    val manager = batteryManager ?: return null
    return try {
      val value = manager.getLongProperty(property)
      if (value == Long.MIN_VALUE || value == Int.MIN_VALUE.toLong()) {
        null
      } else {
        value
      }
    } catch (_: Exception) {
      null
    }
  }
}
