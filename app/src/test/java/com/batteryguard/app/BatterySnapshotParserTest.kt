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
  fun `parses valid charging battery intent accurately including wattage`() {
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
    assertEquals(6.068f, reading.powerWatts!!, 0.01f)
    assertEquals(ChargeStatus.CHARGING, reading.status)
    assertEquals(PowerSource.AC, reading.powerSource)
  }

  @Test
  fun `parses EXTRA_PLUGGED bitmasks cleanly`() {
    assertEquals(PowerSource.BATTERY, BatterySnapshotParser.parsePowerSourceFlag(0))
    assertEquals(PowerSource.UNKNOWN, BatterySnapshotParser.parsePowerSourceFlag(-1))
    assertEquals(PowerSource.AC, BatterySnapshotParser.parsePowerSourceFlag(BatteryManager.BATTERY_PLUGGED_AC))
    assertEquals(PowerSource.USB, BatterySnapshotParser.parsePowerSourceFlag(BatteryManager.BATTERY_PLUGGED_USB))
    assertEquals(PowerSource.WIRELESS, BatterySnapshotParser.parsePowerSourceFlag(BatteryManager.BATTERY_PLUGGED_WIRELESS))
    assertEquals(PowerSource.DOCK, BatterySnapshotParser.parsePowerSourceFlag(8))
    // Combined bitmask flag should still match AC rather than returning UNKNOWN
    val combinedAcUsb = BatteryManager.BATTERY_PLUGGED_AC or BatteryManager.BATTERY_PLUGGED_USB
    assertEquals(PowerSource.AC, BatterySnapshotParser.parsePowerSourceFlag(combinedAcUsb))
    val combinedUsbDock = BatteryManager.BATTERY_PLUGGED_USB or 8
    assertEquals(PowerSource.USB, BatterySnapshotParser.parsePowerSourceFlag(combinedUsbDock))
  }

  @Test
  fun `computes honest power watts and rejects missing zero or implausible inputs`() {
    assertEquals(18.0f, BatterySnapshotParser.computePowerWatts(9000, 2000f)!!, 0.001f)
    // Handles negative current sign convention cleanly
    assertEquals(10.0f, BatterySnapshotParser.computePowerWatts(4000, -2500f)!!, 0.001f)
    assertNull(BatterySnapshotParser.computePowerWatts(null, 1500f))
    assertNull(BatterySnapshotParser.computePowerWatts(4000, null))
    assertNull(BatterySnapshotParser.computePowerWatts(4000, 0f))
    assertNull(BatterySnapshotParser.computePowerWatts(0, 1500f))
    assertNull(BatterySnapshotParser.computePowerWatts(20000, 20000f)) // 400W implausible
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
    assertNull(reading.powerWatts)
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
    assertNull(reading.powerWatts)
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
    assertNull(reading.powerWatts)
  }

  @Test
  fun `formats telemetry numbers and ETA with exact units`() {
    assertEquals("31.5 °C", BatteryFormatters.formatTemperature(31.5f))
    assertEquals("4.120 V", BatteryFormatters.formatVoltageVolts(4120))
    assertEquals("+1450 mA", BatteryFormatters.formatCurrentMa(1450f))
    assertEquals("-320 mA", BatteryFormatters.formatCurrentMa(-320f))
    assertEquals("0 mA", BatteryFormatters.formatCurrentMa(0f))
    assertEquals("14.2 W", BatteryFormatters.formatPowerWatts(14.24f))
    assertEquals("4.35 W", BatteryFormatters.formatPowerWatts(4.35f))
    assertEquals("1 hr 25 min", BatteryFormatters.formatEtaCompact(85L * 60_000L))
    assertEquals("2 hr", BatteryFormatters.formatEtaCompact(120L * 60_000L))
    assertEquals("42 min", BatteryFormatters.formatEtaCompact(42L * 60_000L))
    assertNull(BatteryFormatters.formatTemperature(null))
    assertNull(BatteryFormatters.formatVoltageVolts(null))
    assertNull(BatteryFormatters.formatCurrentMa(null))
    assertNull(BatteryFormatters.formatPowerWatts(null))
    assertNull(BatteryFormatters.formatPowerWatts(0f))
  }
}
