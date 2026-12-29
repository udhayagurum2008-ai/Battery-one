package com.batteryguard.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.batteryguard.app.data.AlertPreferences
import com.batteryguard.app.data.AppSettingsPreferences
import com.batteryguard.app.data.BatteryEstimateKind
import com.batteryguard.app.data.BatteryReading
import com.batteryguard.app.data.BatteryTimeEstimator
import com.batteryguard.app.data.ChargeStatus
import com.batteryguard.app.data.CycleCounterCalculator
import com.batteryguard.app.data.CycleCounterState
import com.batteryguard.app.data.HealthSampleBuffer
import com.batteryguard.app.data.PowerSource
import com.batteryguard.app.service.ActiveAlarmRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CycleAndHealthHardeningTest {

  private fun reading(
    level: Int?,
    status: ChargeStatus,
    source: PowerSource,
    currentMa: Float? = null,
    chargeCounterMicroAh: Long? = null,
  ) = BatteryReading(
    levelPercent = level,
    temperatureCelsius = 30f,
    voltageMv = 4000,
    currentMa = currentMa,
    status = status,
    powerSource = source,
    updatedAtMillis = 1000L,
    chargeCounterMicroAh = chargeCounterMicroAh,
  )

  @Test
  fun `cycle counter hysteresis prevents double-counting bounce between 79 and 80`() {
    var state = CycleCounterState()
    state = CycleCounterCalculator.applyReading(state, reading(79, ChargeStatus.DISCHARGING, PowerSource.BATTERY))
    state = CycleCounterCalculator.applyReading(state, reading(80, ChargeStatus.CHARGING, PowerSource.AC))
    assertEquals(1, state.totalPercentCharged)

    // Bounce down and back up while charging
    state = CycleCounterCalculator.applyReading(state, reading(79, ChargeStatus.CHARGING, PowerSource.AC))
    state = CycleCounterCalculator.applyReading(state, reading(80, ChargeStatus.CHARGING, PowerSource.AC))
    assertEquals(1, state.totalPercentCharged)

    // Brief unplug flicker within 1% keeps high-water-mark
    state = CycleCounterCalculator.applyReading(state, reading(79, ChargeStatus.DISCHARGING, PowerSource.BATTERY))
    state = CycleCounterCalculator.applyReading(state, reading(80, ChargeStatus.CHARGING, PowerSource.AC))
    assertEquals(1, state.totalPercentCharged)

    // Genuine drop >= 2% resets high-water-mark and next charge counts accurately
    state = CycleCounterCalculator.applyReading(state, reading(70, ChargeStatus.DISCHARGING, PowerSource.BATTERY))
    state = CycleCounterCalculator.applyReading(state, reading(80, ChargeStatus.CHARGING, PowerSource.AC))
    assertEquals(11, state.totalPercentCharged)
  }

  @Test
  fun `health sample buffer preserves exact rolling mean past 50 samples with zero truncation drift`() {
    var samples = emptyList<Double>()
    repeat(100) { idx ->
      val value = if (idx % 2 == 0) 4500.0 else 4501.0
      samples = HealthSampleBuffer.append(samples, value)
    }
    assertEquals(HealthSampleBuffer.MAX_ROLLING_SAMPLES, samples.size)
    // Exact mean is 4500.5 -> rounds to 4501 (not drifted downward by integer truncation)
    val serialized = HealthSampleBuffer.serialize(samples)
    val restored = HealthSampleBuffer.parse(serialized)
    assertEquals(4500.5, restored.average(), 0.0001)
    assertEquals(4501, HealthSampleBuffer.averageMah(restored))
  }

  @Test
  fun `updating designCapacityMah resets saved health samples automatically`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = AppSettingsPreferences(context)
    try {
      prefs.setDesignCapacityMah(5000)
      assertNotNull(prefs.recordHealthSample(4_000_000L, 80, timestampMillis = 1000L))
      assertEquals(1, prefs.readState().healthSampleCount)

      // Setting the exact same value keeps samples
      assertFalse(prefs.setDesignCapacityMah(5000))
      assertEquals(1, prefs.readState().healthSampleCount)

      // Changing design capacity resets samples cleanly
      assertTrue(prefs.setDesignCapacityMah(4500))
      assertEquals(0, prefs.readState().healthSampleCount)
      assertNull(prefs.readState().estimatedCapacityMah)
    } finally {
      prefs.release()
    }
  }

  @Test
  fun `dismissing one active alarm preserves other active alarms independently`() {
    val registry = ActiveAlarmRegistry()
    registry.markActive(2002, "Overheat alarm")
    registry.markActive(2003, "Charge limit 80%")
    assertEquals(2, registry.activeAlarmCount.value)
    assertEquals("Charge limit 80%", registry.activeAlarmTitle.value)

    // Dismiss newest -> older alarm remains active and visible!
    registry.dismiss(2003)
    assertEquals(1, registry.activeAlarmCount.value)
    assertEquals(2002, registry.activeAlarmId.value)
    assertEquals("Overheat alarm", registry.activeAlarmTitle.value)

    // Dismiss remaining -> cleared to null
    registry.dismiss(2002)
    assertEquals(0, registry.activeAlarmCount.value)
    assertNull(registry.activeAlarmTitle.value)
  }

  @Test
  fun `estimates time to full and time remaining accurately regardless of current sign`() {
    // 5000 mAh at 50% -> 2500 mAh remaining to full at 1250 mA = 2 hours
    val toFullPos = BatteryTimeEstimator.estimate(
      reading = reading(50, ChargeStatus.CHARGING, PowerSource.AC, currentMa = 1250f),
      designCapacityMah = 5000,
      estimatedCapacityMah = null,
    )
    assertNotNull(toFullPos)
    assertEquals(BatteryEstimateKind.TIME_TO_FULL, toFullPos!!.kind)
    assertEquals(2L * 3_600_000L, toFullPos.durationMillis)

    // Inverted negative charging current on OEM kernels yields same result
    val toFullNeg = BatteryTimeEstimator.estimate(
      reading = reading(50, ChargeStatus.CHARGING, PowerSource.AC, currentMa = -1250f),
      designCapacityMah = 5000,
      estimatedCapacityMah = null,
    )
    assertEquals(toFullPos.durationMillis, toFullNeg!!.durationMillis)

    // Discharging using real charge counter (3,000,000 uAh = 3000 mAh) at -500 mA = 6 hours
    val remaining = BatteryTimeEstimator.estimate(
      reading = reading(60, ChargeStatus.DISCHARGING, PowerSource.BATTERY, currentMa = -500f, chargeCounterMicroAh = 3_000_000L),
      designCapacityMah = null,
      estimatedCapacityMah = null,
    )
    assertNotNull(remaining)
    assertEquals(BatteryEstimateKind.TIME_REMAINING, remaining!!.kind)
    assertEquals(6L * 3_600_000L, remaining.durationMillis)

    // Missing current or missing capacity returns honest null
    assertNull(
      BatteryTimeEstimator.estimate(
        reading = reading(50, ChargeStatus.CHARGING, PowerSource.AC, currentMa = null),
        designCapacityMah = 5000,
        estimatedCapacityMah = null,
      ),
    )
    assertNull(
      BatteryTimeEstimator.estimate(
        reading = reading(50, ChargeStatus.DISCHARGING, PowerSource.BATTERY, currentMa = -400f),
        designCapacityMah = null,
        estimatedCapacityMah = null,
      ),
    )
  }

  @Test
  fun `alert preferences clamp custom charge slider to 60-100 and migrate legacy key`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    context.getSharedPreferences("battery_guard_alert_prefs", Context.MODE_PRIVATE)
      .edit()
      .clear()
      .putBoolean("charge_80_enabled", false)
      .commit()

    val prefs = AlertPreferences(context)
    try {
      assertFalse(prefs.readSettings().chargeLimitEnabled)
      assertEquals(80, prefs.readSettings().chargeLimitPercent)

      prefs.setChargeLimitPercent(40)
      assertEquals(60, prefs.readSettings().chargeLimitPercent)
      prefs.setChargeLimitPercent(120)
      assertEquals(100, prefs.readSettings().chargeLimitPercent)
    } finally {
      prefs.release()
    }
  }
}
