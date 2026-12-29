package com.batteryguard.app

import com.batteryguard.app.data.BatteryEventTracker
import com.batteryguard.app.data.BatteryReading
import com.batteryguard.app.data.ChargeStatus
import com.batteryguard.app.data.HistoryPersistence
import com.batteryguard.app.data.PowerSource
import com.batteryguard.app.data.local.BatteryEventEntity
import com.batteryguard.app.data.local.ChargingSessionEntity
import com.batteryguard.app.ui.home.BatteryFormatters
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryEventTrackerTest {

  private class FakeHistoryStore : HistoryPersistence {
    val sessions = mutableListOf<ChargingSessionEntity>()
    val events = mutableListOf<BatteryEventEntity>()
    val pruneCutoffs = mutableListOf<Long>()
    private var nextSessionId = 1L
    private var nextEventId = 1L

    override suspend fun getActiveSession(): ChargingSessionEntity? =
      sessions.lastOrNull { it.isActive }

    override suspend fun insertSession(session: ChargingSessionEntity): Long {
      val id = nextSessionId++
      sessions.add(session.copy(id = id))
      return id
    }

    override suspend fun updateSession(session: ChargingSessionEntity) {
      val index = sessions.indexOfFirst { it.id == session.id }
      if (index >= 0) sessions[index] = session
    }

    override suspend fun getLatestEvent(): BatteryEventEntity? = events.lastOrNull()

    override suspend fun insertEvent(event: BatteryEventEntity): Long {
      val id = nextEventId++
      events.add(event.copy(id = id))
      return id
    }

    override suspend fun pruneEventsOlderThan(cutoffMillis: Long): Int {
      pruneCutoffs.add(cutoffMillis)
      val before = events.size
      events.removeAll { it.timestampMillis < cutoffMillis }
      return before - events.size
    }
  }

  @Test
  fun `saves event only when values change`() = runTest {
    val store = FakeHistoryStore()
    val tracker = BatteryEventTracker(store)

    val first = BatteryReading(50, 30.0f, 3800, -300f, ChargeStatus.DISCHARGING, PowerSource.BATTERY, 1000L)
    val duplicate = first.copy(updatedAtMillis = 2000L)
    val changed = first.copy(levelPercent = 49, updatedAtMillis = 3000L)

    assertTrue(tracker.processReading(first))
    assertFalse(tracker.processReading(duplicate))
    assertTrue(tracker.processReading(changed))

    assertEquals(2, store.events.size)
    assertEquals(50, store.events[0].levelPercent)
    assertEquals(49, store.events[1].levelPercent)
  }

  @Test
  fun `tracks complete charging session with peak temp duration wattage and sessionId`() = runTest {
    val store = FakeHistoryStore()
    val tracker = BatteryEventTracker(store)

    tracker.processReading(
      BatteryReading(20, 31.0f, 3900, 1500f, ChargeStatus.CHARGING, PowerSource.AC, 10_000L, powerWatts = 5.85f),
    )
    assertEquals(1, store.sessions.size)
    val sessionId = store.sessions[0].id
    assertTrue(store.sessions[0].isActive)
    assertEquals(sessionId, store.events.last().sessionId)
    assertEquals(5.85f, store.events.last().powerWatts!!, 0.01f)

    // Significant wattage shift (>0.5W) while charging records a new speed point even at same level/temp
    tracker.processReading(
      BatteryReading(20, 31.0f, 3900, 2500f, ChargeStatus.CHARGING, PowerSource.AC, 20_000L, powerWatts = 9.75f),
    )
    assertEquals(2, store.events.size)
    assertEquals(9.75f, store.events.last().powerWatts!!, 0.01f)

    tracker.processReading(
      BatteryReading(55, 38.6f, 4100, 1400f, ChargeStatus.CHARGING, PowerSource.AC, 610_000L, powerWatts = 5.74f),
    )
    tracker.processReading(
      BatteryReading(85, 34.2f, 4220, 900f, ChargeStatus.CHARGING, PowerSource.AC, 1_810_000L, powerWatts = 3.80f),
    )
    tracker.processReading(
      BatteryReading(85, 33.8f, 4180, -250f, ChargeStatus.DISCHARGING, PowerSource.BATTERY, 1_870_000L, powerWatts = 1.04f),
    )

    val closed = store.sessions.single()
    assertFalse(closed.isActive)
    assertEquals(10_000L, closed.startTimeMillis)
    assertEquals(1_870_000L, closed.stopTimeMillis)
    assertEquals(1_860_000L, closed.durationMillis)
    assertEquals(20, closed.startPercent)
    assertEquals(85, closed.endPercent)
    assertEquals(38.6f, closed.maxTemperatureCelsius!!, 0.01f)
    assertEquals("AC", closed.powerSource)
  }

  @Test
  fun `prunes battery events older than retention window`() = runTest {
    val store = FakeHistoryStore()
    val tracker = BatteryEventTracker(store, retentionDays = 90)
    val dayMs = 24L * 60L * 60L * 1000L
    val now = 200L * dayMs

    // Seed old event beyond 90 days
    store.events.add(
      BatteryEventEntity(
        id = 1L,
        timestampMillis = now - 100L * dayMs,
        levelPercent = 50,
        temperatureCelsius = 30f,
        voltageMv = 3900,
        status = "DISCHARGING",
        powerSource = "BATTERY",
      ),
    )

    tracker.processReading(
      BatteryReading(49, 30f, 3890, -200f, ChargeStatus.DISCHARGING, PowerSource.BATTERY, now),
    )

    assertEquals(1, store.pruneCutoffs.size)
    assertEquals(now - 90L * dayMs, store.pruneCutoffs.single())
    assertEquals(1, store.events.size)
    assertEquals(now, store.events.single().timestampMillis)
  }

  @Test
  fun `keeps null sensor values honest in charging session`() = runTest {
    val store = FakeHistoryStore()
    val tracker = BatteryEventTracker(store)

    tracker.processReading(
      BatteryReading(null, null, null, null, ChargeStatus.CHARGING, PowerSource.UNKNOWN, 5_000L),
    )
    tracker.processReading(
      BatteryReading(null, null, null, null, ChargeStatus.DISCHARGING, PowerSource.BATTERY, 65_000L),
    )

    val closed = store.sessions.single()
    assertNull(closed.startPercent)
    assertNull(closed.endPercent)
    assertNull(closed.maxTemperatureCelsius)
    assertEquals(60_000L, closed.durationMillis)
  }

  @Test
  fun `formats duration and charge range cleanly`() {
    assertEquals("20% → 85% (+65%)", BatteryFormatters.formatChargeRange(20, 85, "Not available"))
    assertEquals("Not available", BatteryFormatters.formatChargeRange(null, null, "Not available"))
    val parts = BatteryFormatters.computeDurationParts(4_500_000L) // 75 min
    assertEquals(1L, parts.hours)
    assertEquals(15L, parts.minutes)
    assertFalse(parts.isUnderOneMinute)
    assertTrue(BatteryFormatters.computeDurationParts(15_000L).isUnderOneMinute)
  }
}
