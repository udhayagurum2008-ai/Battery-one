package com.batteryguard.app

import com.batteryguard.app.data.UsageAnalyticsCalculator
import com.batteryguard.app.data.local.BatteryEventEntity
import com.batteryguard.app.data.local.ChargingSessionEntity
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageAnalyticsCalculatorTest {

  @Test
  fun `computes 7 day usage accurately and keeps unrecorded days null`() {
    val now = Calendar.getInstance().apply {
      set(2026, Calendar.MAY, 10, 18, 0, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val todayStart = UsageAnalyticsCalculator.startOfDayMillis(now)
    val yesterdayStart = todayStart - 24L * 60L * 60L * 1000L

    val events = listOf(
      BatteryEventEntity(1, yesterdayStart + 1000L, 90, 30f, 4100, "DISCHARGING", "BATTERY"),
      BatteryEventEntity(2, yesterdayStart + 2000L, 70, 31f, 3950, "DISCHARGING", "BATTERY"),
      BatteryEventEntity(3, todayStart + 1000L, 80, 30f, 4050, "DISCHARGING", "BATTERY"),
      BatteryEventEntity(4, todayStart + 2000L, 95, 34f, 4250, "CHARGING", "AC"),
      BatteryEventEntity(5, todayStart + 3000L, 65, 31f, 3900, "DISCHARGING", "BATTERY"),
    )

    val sessions = listOf(
      ChargingSessionEntity(1, todayStart + 1500L, todayStart + 2500L, 1000L, 80, 95, 34f, "AC", false),
    )

    val points = UsageAnalyticsCalculator.computeSevenDayUsage(events, sessions, now)
    assertEquals(7, points.size)
    assertTrue(points.last().isToday)
    // Yesterday ended at 70%, today began at 80% (charge up), 80 -> 95 (charge), 95 -> 65 = 30%
    assertEquals(30, points.last().batteryPercentUsed)
    assertEquals(1, points.last().timesCharged)
    // Yesterday drop: 90 -> 70 = 20%
    assertEquals(20, points[5].batteryPercentUsed)
    assertEquals(0, points[5].timesCharged)
    // Earlier unrecorded days must stay null (never fake 0%)
    assertNull(points[0].batteryPercentUsed)
    assertNull(points[4].batteryPercentUsed)
  }

  @Test
  fun `ignores 1 percent dip while charging and captures midnight-spanning drop`() {
    val now = Calendar.getInstance().apply {
      set(2026, Calendar.MAY, 10, 12, 0, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val todayStart = UsageAnalyticsCalculator.startOfDayMillis(now)

    val events = listOf(
      // Pre-midnight 85%
      BatteryEventEntity(1, todayStart - 60_000L, 85, 30f, 4100, "DISCHARGING", "BATTERY"),
      // Post-midnight 81% -> 4% drop spans midnight and counts for today
      BatteryEventEntity(2, todayStart + 60_000L, 81, 30f, 4050, "DISCHARGING", "BATTERY"),
      // Plug in and bounce 81 -> 80 -> 81 while CHARGING (1% dip must be ignored!)
      BatteryEventEntity(3, todayStart + 120_000L, 81, 32f, 4150, "CHARGING", "AC"),
      BatteryEventEntity(4, todayStart + 180_000L, 80, 32f, 4140, "CHARGING", "AC"),
      BatteryEventEntity(5, todayStart + 240_000L, 81, 32f, 4160, "CHARGING", "AC"),
    )

    val points = UsageAnalyticsCalculator.computeSevenDayUsage(events, emptyList(), now)
    assertEquals(4, points.last().batteryPercentUsed)
  }

  @Test
  fun `computes proportional estimated battery percent per app`() {
    val times = mapOf(
      "com.example.video" to 60L * 60_000L,
      "com.example.chat" to 30L * 60_000L,
      "com.example.tiny" to 3_000L, // ignored (< 10s)
    )
    val labels = mapOf(
      "com.example.video" to "Video",
      "com.example.chat" to "Chat",
    )

    val estimates = UsageAnalyticsCalculator.computeAppEstimates(
      rawScreenTimesMs = times,
      appLabels = labels,
      batteryUsedTodayPercent = 30,
    )

    assertEquals(2, estimates.size)
    assertEquals("Video", estimates[0].appLabel)
    assertEquals(20f, estimates[0].estimatedPercentUsed!!, 0.05f)
    assertEquals("Chat", estimates[1].appLabel)
    assertEquals(10f, estimates[1].estimatedPercentUsed!!, 0.05f)
  }

  @Test
  fun `returns null estimated percent when today battery drain is unavailable`() {
    val estimates = UsageAnalyticsCalculator.computeAppEstimates(
      rawScreenTimesMs = mapOf("com.example.app" to 60_000L),
      appLabels = mapOf("com.example.app" to "App"),
      batteryUsedTodayPercent = null,
    )

    assertEquals(1, estimates.size)
    assertNull(estimates.single().estimatedPercentUsed)
  }
}
