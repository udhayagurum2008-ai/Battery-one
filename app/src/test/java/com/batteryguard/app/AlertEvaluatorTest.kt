package com.batteryguard.app

import com.batteryguard.app.data.AlertEvaluator
import com.batteryguard.app.data.AlertEvent
import com.batteryguard.app.data.AlertSettings
import com.batteryguard.app.data.BatteryReading
import com.batteryguard.app.data.ChargeStatus
import com.batteryguard.app.data.PowerSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertEvaluatorTest {

  private fun reading(
    level: Int? = 50,
    temp: Float? = 32f,
    status: ChargeStatus = ChargeStatus.DISCHARGING,
    source: PowerSource = PowerSource.BATTERY,
  ) = BatteryReading(
    levelPercent = level,
    temperatureCelsius = temp,
    voltageMv = 3900,
    currentMa = null,
    status = status,
    powerSource = source,
    updatedAtMillis = 1000L,
  )

  @Test
  fun `triggers warm alert at 40C once and resets after cooling by hysteresis`() {
    val evaluator = AlertEvaluator()
    val settings = AlertSettings()

    assertTrue(evaluator.evaluate(reading(temp = 39.9f), settings).isEmpty())

    val warm = evaluator.evaluate(reading(temp = 40.0f), settings)
    assertEquals(1, warm.size)
    assertTrue(warm.single() is AlertEvent.WarmTemperature)

    // Still warm -> no duplicate spam
    assertTrue(evaluator.evaluate(reading(temp = 40.5f), settings).isEmpty())
    assertTrue(evaluator.evaluate(reading(temp = 39.0f), settings).isEmpty())

    // Cooled below 38.0°C -> resets and fires again when crossing 40°C
    assertTrue(evaluator.evaluate(reading(temp = 37.9f), settings).isEmpty())
    val warmAgain = evaluator.evaluate(reading(temp = 40.1f), settings)
    assertEquals(1, warmAgain.size)
    assertTrue(warmAgain.single() is AlertEvent.WarmTemperature)
  }

  @Test
  fun `triggers hot alarm at 45C and suppresses duplicate warm alert`() {
    val evaluator = AlertEvaluator()
    val settings = AlertSettings()

    val events = evaluator.evaluate(reading(temp = 45.2f, status = ChargeStatus.CHARGING, source = PowerSource.AC), settings)
    assertEquals(1, events.size)
    assertTrue(events.single() is AlertEvent.HotTemperature)

    // Cooling slightly to 44°C should NOT fire warm right after hot alarm
    assertTrue(evaluator.evaluate(reading(temp = 44.0f, status = ChargeStatus.CHARGING, source = PowerSource.AC), settings).isEmpty())
  }

  @Test
  fun `respects custom user temperature limits`() {
    val evaluator = AlertEvaluator()
    val custom = AlertSettings(warmTempLimitC = 37, hotTempLimitC = 42)

    val warm = evaluator.evaluate(reading(temp = 37.0f), custom)
    assertEquals(AlertEvent.WarmTemperature(37.0f, 37), warm.single())

    val hot = evaluator.evaluate(reading(temp = 42.0f), custom)
    assertEquals(AlertEvent.HotTemperature(42.0f, 42), hot.single())
  }

  @Test
  fun `triggers customizable charge target and 100 alarms once per session and resets on unplug`() {
    val evaluator = AlertEvaluator()
    val settings = AlertSettings(chargeLimitEnabled = true, chargeLimitPercent = 80, charge100Enabled = true)

    assertTrue(evaluator.evaluate(reading(level = 79, status = ChargeStatus.CHARGING, source = PowerSource.AC), settings).isEmpty())

    val at80 = evaluator.evaluate(reading(level = 80, status = ChargeStatus.CHARGING, source = PowerSource.AC), settings)
    assertEquals(AlertEvent.ChargeLimitReached(80, 80), at80.single())

    // Bounce 79 -> 80 suppressed by hysteresis (must drop <= 77 to re-arm)
    assertTrue(evaluator.evaluate(reading(level = 79, status = ChargeStatus.CHARGING, source = PowerSource.AC), settings).isEmpty())
    assertTrue(evaluator.evaluate(reading(level = 80, status = ChargeStatus.CHARGING, source = PowerSource.AC), settings).isEmpty())

    // Duplicate at 82% suppressed
    assertTrue(evaluator.evaluate(reading(level = 82, status = ChargeStatus.CHARGING, source = PowerSource.AC), settings).isEmpty())

    val at100 = evaluator.evaluate(reading(level = 100, status = ChargeStatus.FULL, source = PowerSource.AC), settings)
    assertEquals(AlertEvent.ChargeReached100(100), at100.single())

    // Unplug resets session gating
    assertTrue(evaluator.evaluate(reading(level = 100, status = ChargeStatus.DISCHARGING, source = PowerSource.BATTERY), settings).isEmpty())
    val replugAt100 = evaluator.evaluate(reading(level = 100, status = ChargeStatus.CHARGING, source = PowerSource.AC), settings)
    assertEquals(AlertEvent.ChargeReached100(100), replugAt100.single())
  }

  @Test
  fun `supports custom 65 percent target and suppresses duplicate alert when slider is 100`() {
    val evaluator = AlertEvaluator()
    val at65Settings = AlertSettings(chargeLimitEnabled = true, chargeLimitPercent = 65, charge100Enabled = false)

    assertTrue(evaluator.evaluate(reading(level = 64, status = ChargeStatus.CHARGING, source = PowerSource.USB), at65Settings).isEmpty())
    assertEquals(
      AlertEvent.ChargeLimitReached(65, 65),
      evaluator.evaluate(reading(level = 65, status = ChargeStatus.CHARGING, source = PowerSource.USB), at65Settings).single(),
    )

    // Lowering/raising target re-arms evaluation for the new target
    val at100Settings = AlertSettings(chargeLimitEnabled = true, chargeLimitPercent = 100, charge100Enabled = true)
    assertTrue(evaluator.evaluate(reading(level = 99, status = ChargeStatus.CHARGING, source = PowerSource.AC), at100Settings).isEmpty())
    val events = evaluator.evaluate(reading(level = 100, status = ChargeStatus.FULL, source = PowerSource.AC), at100Settings)
    assertEquals(1, events.size)
    assertEquals(AlertEvent.ChargeLimitReached(100, 100), events.single())
  }

  @Test
  fun `never fires alerts when temperature or level is unavailable`() {
    val evaluator = AlertEvaluator()
    val settings = AlertSettings()
    val events = evaluator.evaluate(reading(level = null, temp = null, status = ChargeStatus.CHARGING, source = PowerSource.USB), settings)
    assertTrue(events.isEmpty())
  }
}
