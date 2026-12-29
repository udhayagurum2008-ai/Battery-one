package com.batteryguard.app

import android.content.Intent
import android.os.BatteryManager
import com.batteryguard.app.data.BatterySnapshotParser
import com.batteryguard.app.data.ChargeStatus
import com.batteryguard.app.data.PowerSource
import com.batteryguard.app.ui.home.BatteryFormatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BatterySnapshotParserTest {

  @Test
  fun `parses valid charging battery intent accurately`() {
    val intent = Intent(Intent.ACTION_BATTERY_CHANGED).apply {
      putExtra(BatteryManager.EXTRA_LEVEL, 76)
      putExtra(BatteryManager.EXTRA_SCALE, 100)
      putExtra(BatteryManager.EXTRA_TEMPERATURE, 342)
      putExtra(BatteryManager.EXTRA_VOLTAGE, 4185)
      putExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_CHARGING)
      putExtra(BatteryManager.EXTRA_PLUGGED, BatteryManager.BATTERY_PLUGGED_AC)
    }

    val reading = BatterySnapshotParser.parse(
      intent = intent,
      currentNowMicroAmps = 1_450_000L,
      timestampMillis = 12345L,
    )

    assertEquals(76, reading.levelPercent)
    assertEquals(34.2f, reading.temperatureCelsius!!, 0.01f)
    assertEquals(4185, reading.voltageMv)
    assertEquals(1450f, reading.currentMa!!, 0.01f)
    assertEquals(ChargeStatus.CHARGING, reading.status)
    assertEquals(PowerSource.AC, reading.powerSource)
  }

  @Test
  fun `returns nulls for missing or sentinel sensor values`() {
    val intent = Intent(Intent.ACTION_BATTERY_CHANGED)
    val reading = BatterySnapshotParser.parse(
      intent = intent,
      currentNowMicroAmps = Int.MIN_VALUE.toLong(),
      timestampMillis = 12345L,
    )

    assertNull(reading.levelPercent)
    assertNull(reading.temperatureCelsius)
    assertNull(reading.voltageMv)
    assertNull(reading.currentMa)
    assertEquals(ChargeStatus.UNKNOWN, reading.status)
    assertEquals(PowerSource.UNKNOWN, reading.powerSource)
  }

  @Test
  fun `treats zero current during active discharge as unavailable`() {
    val intent = Intent(Intent.ACTION_BATTERY_CHANGED).apply {
      putExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_DISCHARGING)
    }
    val reading = BatterySnapshotParser.parse(
      intent = intent,
      currentNowMicroAmps = 0L,
      timestampMillis = 12345L,
    )
    assertNull(reading.currentMa)
  }

  @Test
  fun `allows zero current when battery is full`() {
    val intent = Intent(Intent.ACTION_BATTERY_CHANGED).apply {
      putExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_FULL)
    }
    val reading = BatterySnapshotParser.parse(
      intent = intent,
      currentNowMicroAmps = 0L,
      timestampMillis = 12345L,
    )
    assertEquals(0f, reading.currentMa!!, 0.001f)
  }

  @Test
  fun `formats telemetry numbers with exact units`() {
    assertEquals("31.5 °C", BatteryFormatters.formatTemperature(31.5f))
    assertEquals("4.120 V", BatteryFormatters.formatVoltageVolts(4120))
    assertEquals("+1450 mA", BatteryFormatters.formatCurrentMa(1450f))
    assertEquals("-320 mA", BatteryFormatters.formatCurrentMa(-320f))
    assertEquals("0 mA", BatteryFormatters.formatCurrentMa(0f))
    assertNull(BatteryFormatters.formatTemperature(null))
    assertNull(BatteryFormatters.formatVoltageVolts(null))
    assertNull(BatteryFormatters.formatCurrentMa(null))
  }
}
