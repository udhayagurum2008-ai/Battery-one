package com.batteryguard.app

import com.batteryguard.app.data.RawUsageEvent
import com.batteryguard.app.data.RawUsageEventType
import com.batteryguard.app.data.UsageEventsAggregator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UsageEventsAggregatorTest {
  private val min = 60_000L
  private val dayStart = 1_000L * min

  @Test
  fun `closes unclosed app session on SCREEN_NON_INTERACTIVE instead of counting overnight hours`() {
    val events = listOf(
      RawUsageEvent(RawUsageEventType.SCREEN_INTERACTIVE, null, dayStart + 10 * min),
      RawUsageEvent(RawUsageEventType.ACTIVITY_RESUMED, "com.chat", dayStart + 10 * min),
      // Missed ACTIVITY_PAUSED — only screen turned off at +25 min
      RawUsageEvent(RawUsageEventType.SCREEN_NON_INTERACTIVE, null, dayStart + 25 * min),
    )

    val result = UsageEventsAggregator.aggregate(
      events = events,
      dayStartMillis = dayStart,
      nowMillis = dayStart + 480 * min, // 8 hours later
    )

    assertEquals(15 * min, result.appScreenTimesMs["com.chat"])
    assertEquals(15 * min, result.screenOnTimeMillis)
  }

  @Test
  fun `closes unclosed sessions on DEVICE_SHUTDOWN and drops downtime across DEVICE_STARTUP`() {
    val events = listOf(
      RawUsageEvent(RawUsageEventType.ACTIVITY_RESUMED, "com.reader", dayStart + 5 * min),
      RawUsageEvent(RawUsageEventType.DEVICE_SHUTDOWN, null, dayStart + 20 * min),
      RawUsageEvent(RawUsageEventType.DEVICE_STARTUP, null, dayStart + 180 * min),
      // Crash scenario: app resumed, never paused, sudden reboot
      RawUsageEvent(RawUsageEventType.ACTIVITY_RESUMED, "com.game", dayStart + 200 * min),
      RawUsageEvent(RawUsageEventType.DEVICE_STARTUP, null, dayStart + 400 * min),
    )

    val result = UsageEventsAggregator.aggregate(
      events = events,
      dayStartMillis = dayStart,
      nowMillis = dayStart + 450 * min,
    )

    assertEquals(15 * min, result.appScreenTimesMs["com.reader"])
    assertNull(result.appScreenTimesMs["com.game"])
  }

  @Test
  fun `caps unclosed session when no closing event ever arrives`() {
    val events = listOf(
      RawUsageEvent(RawUsageEventType.ACTIVITY_RESUMED, "com.browser", dayStart + 10 * min),
    )

    val result = UsageEventsAggregator.aggregate(
      events = events,
      dayStartMillis = dayStart,
      nowMillis = dayStart + 300 * min,
      maxUnclosedSessionMs = 30 * min,
    )

    assertEquals(30 * min, result.appScreenTimesMs["com.browser"])
    assertEquals(30 * min, result.screenOnTimeMillis)
  }

  @Test
  fun `merges overlapping split-screen intervals for screen-on time`() {
    val events = listOf(
      RawUsageEvent(RawUsageEventType.ACTIVITY_RESUMED, "com.video", dayStart + 0 * min),
      RawUsageEvent(RawUsageEventType.ACTIVITY_RESUMED, "com.notes", dayStart + 10 * min),
      RawUsageEvent(RawUsageEventType.ACTIVITY_PAUSED, "com.notes", dayStart + 25 * min),
      RawUsageEvent(RawUsageEventType.ACTIVITY_PAUSED, "com.video", dayStart + 30 * min),
    )

    val result = UsageEventsAggregator.aggregate(
      events = events,
      dayStartMillis = dayStart,
      nowMillis = dayStart + 60 * min,
    )

    assertEquals(30 * min, result.appScreenTimesMs["com.video"])
    assertEquals(15 * min, result.appScreenTimesMs["com.notes"])
    // Merged wall-clock screen-on time must be 30 min, not 45 min!
    assertEquals(30 * min, result.screenOnTimeMillis)
  }

  @Test
  fun `clamps sessions that started before midnight strictly to today`() {
    val events = listOf(
      RawUsageEvent(RawUsageEventType.SCREEN_INTERACTIVE, null, dayStart - 30 * min),
      RawUsageEvent(RawUsageEventType.ACTIVITY_RESUMED, "com.ebook", dayStart - 15 * min),
      RawUsageEvent(RawUsageEventType.ACTIVITY_PAUSED, "com.ebook", dayStart + 20 * min),
      RawUsageEvent(RawUsageEventType.SCREEN_NON_INTERACTIVE, null, dayStart + 25 * min),
    )

    val result = UsageEventsAggregator.aggregate(
      events = events,
      dayStartMillis = dayStart,
      nowMillis = dayStart + 60 * min,
    )

    assertEquals(20 * min, result.appScreenTimesMs["com.ebook"])
    assertEquals(25 * min, result.screenOnTimeMillis)
  }

  @Test
  fun `keeps earliest resume timestamp for duplicate activity resumes in same package`() {
    val events = listOf(
      RawUsageEvent(RawUsageEventType.ACTIVITY_RESUMED, "com.mail", dayStart + 10 * min),
      RawUsageEvent(RawUsageEventType.ACTIVITY_RESUMED, "com.mail", dayStart + 18 * min),
      RawUsageEvent(RawUsageEventType.ACTIVITY_PAUSED, "com.mail", dayStart + 25 * min),
    )

    val result = UsageEventsAggregator.aggregate(
      events = events,
      dayStartMillis = dayStart,
      nowMillis = dayStart + 60 * min,
    )

    assertEquals(15 * min, result.appScreenTimesMs["com.mail"])
  }
}
