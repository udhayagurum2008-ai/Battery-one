package com.batteryguard.app

import com.batteryguard.app.data.BatteryHealthCalculator
import com.batteryguard.app.data.CsvHistoryExporter
import com.batteryguard.app.data.HealthRating
import com.batteryguard.app.data.local.ChargingSessionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryHealthAndExportTest {

  @Test
  fun `estimates full capacity accurately from charge counter and level`() {
    // 3,600,000 uAh at 80% = 4,500 mAh full capacity
    val estimated = BatteryHealthCalculator.estimateFullCapacityMah(
      chargeCounterMicroAh = 3_600_000L,
      levelPercent = 80,
      designCapacityMah = 5000,
    )
    assertEquals(4500, estimated)
  }

  @Test
  fun `rejects missing sentinel low-level and implausible charge counter values`() {
    assertNull(BatteryHealthCalculator.estimateFullCapacityMah(null, 80, 5000))
    assertNull(BatteryHealthCalculator.estimateFullCapacityMah(0L, 80, 5000))
    assertNull(BatteryHealthCalculator.estimateFullCapacityMah(Int.MIN_VALUE.toLong(), 80, 5000))
    // Below 50% rejected to avoid rounding noise
    assertNull(BatteryHealthCalculator.estimateFullCapacityMah(1_000_000L, 25, 5000))
    // Wrong unit glitch (e.g. reported in mAh instead of uAh)
    assertNull(BatteryHealthCalculator.estimateFullCapacityMah(4_000L, 80, 5000))
  }

  @Test
  fun `returns collecting data until design capacity and enough samples exist`() {
    val noDesign = BatteryHealthCalculator.evaluateHealth(null, 4600, 5, true)
    assertEquals(HealthRating.COLLECTING_DATA, noDesign.rating)
    assertNull(noDesign.healthPercent)

    val fewSamples = BatteryHealthCalculator.evaluateHealth(5000, 4600, 2, true)
    assertEquals(HealthRating.COLLECTING_DATA, fewSamples.rating)
    assertNull(fewSamples.healthPercent)
  }

  @Test
  fun `classifies battery health thresholds accurately`() {
    assertEquals(
      HealthRating.EXCELLENT,
      BatteryHealthCalculator.evaluateHealth(5000, 4500, 3, true).rating,
    ) // 90%
    assertEquals(
      HealthRating.GOOD,
      BatteryHealthCalculator.evaluateHealth(5000, 4490, 3, true).rating,
    ) // 89.8%
    assertEquals(
      HealthRating.GOOD,
      BatteryHealthCalculator.evaluateHealth(5000, 4000, 3, true).rating,
    ) // 80%
    assertEquals(
      HealthRating.FAIR,
      BatteryHealthCalculator.evaluateHealth(5000, 3500, 3, true).rating,
    ) // 70%
    assertEquals(
      HealthRating.POOR,
      BatteryHealthCalculator.evaluateHealth(5000, 3400, 3, true).rating,
    ) // 68%
  }

  @Test
  fun `exports charging sessions as valid CSV with Not available for missing fields`() {
    val sessions = listOf(
      ChargingSessionEntity(
        id = 1L,
        startTimeMillis = 1_700_000_000_000L,
        stopTimeMillis = 1_700_003_600_000L,
        durationMillis = 3_600_000L,
        startPercent = 25,
        endPercent = 85,
        maxTemperatureCelsius = 37.4f,
        powerSource = "AC",
        isActive = false,
      ),
      ChargingSessionEntity(
        id = 2L,
        startTimeMillis = 1_700_010_000_000L,
        stopTimeMillis = null,
        durationMillis = null,
        startPercent = null,
        endPercent = 60,
        maxTemperatureCelsius = null,
        powerSource = "USB",
        isActive = true,
      ),
    )

    val csv = CsvHistoryExporter.toCsv(sessions)
    val lines = csv.trim().lines()
    assertEquals(3, lines.size)
    assertTrue(lines[0].startsWith("id,start_time,stop_time,duration_minutes"))
    assertTrue(lines[1].contains(",60.0,25,85,37.4,AC,false"))
    assertTrue(lines[2].contains(",Not available,Not available,Not available,60,Not available,USB,true"))
  }
}
