package com.batteryguard.app.data

import com.batteryguard.app.data.local.BatteryEventEntity
import com.batteryguard.app.data.local.BatteryHistoryDao
import com.batteryguard.app.data.local.ChargingSessionEntity
import com.batteryguard.app.data.local.HealthSampleEntity
import kotlin.math.abs
import kotlinx.coroutines.flow.Flow

interface HistoryPersistence {
  suspend fun getActiveSession(): ChargingSessionEntity?
  suspend fun insertSession(session: ChargingSessionEntity): Long
  suspend fun updateSession(session: ChargingSessionEntity)
  suspend fun getLatestEvent(): BatteryEventEntity?
  suspend fun insertEvent(event: BatteryEventEntity): Long
  suspend fun pruneEventsOlderThan(cutoffMillis: Long): Int = 0
}

class ChargingHistoryRepository(
  private val dao: BatteryHistoryDao,
) : HistoryPersistence {

  val sessions: Flow<List<ChargingSessionEntity>> = dao.observeAllSessions()
  val eventCount: Flow<Int> = dao.observeEventCount()
  val healthSamples: Flow<List<HealthSampleEntity>> = dao.observeHealthSamples()
  val sessionEvents: Flow<List<BatteryEventEntity>> = dao.observeAllSessionEvents()

  fun observeEventsSince(sinceMillis: Long): Flow<List<BatteryEventEntity>> =
    dao.observeEventsSince(sinceMillis)

  fun observeEventsForSession(sessionId: Long): Flow<List<BatteryEventEntity>> =
    dao.observeEventsForSession(sessionId)

  fun observeSessionsSince(sinceMillis: Long): Flow<List<ChargingSessionEntity>> =
    dao.observeSessionsSince(sinceMillis)

  suspend fun getLatestEventBefore(beforeMillis: Long): BatteryEventEntity? =
    dao.getLatestEventBefore(beforeMillis)

  suspend fun getAllSessions(): List<ChargingSessionEntity> = dao.getAllSessions()

  suspend fun getSessionCount(): Int = dao.getSessionCount()

  override suspend fun getActiveSession(): ChargingSessionEntity? = dao.getActiveSession()
  override suspend fun insertSession(session: ChargingSessionEntity): Long = dao.insertSession(session)
  override suspend fun updateSession(session: ChargingSessionEntity) = dao.updateSession(session)
  override suspend fun getLatestEvent(): BatteryEventEntity? = dao.getLatestEvent()
  override suspend fun insertEvent(event: BatteryEventEntity): Long = dao.insertEvent(event)
  override suspend fun pruneEventsOlderThan(cutoffMillis: Long): Int =
    dao.pruneEventsOlderThan(cutoffMillis)

  suspend fun insertHealthSample(sample: HealthSampleEntity): Long = dao.insertHealthSample(sample)

  suspend fun pruneHealthSamplesOlderThan(cutoffMillis: Long): Int =
    dao.pruneHealthSamplesOlderThan(cutoffMillis)

  suspend fun clearHealthSamples() = dao.clearHealthSamples()

  suspend fun clearAllHistory() {
    dao.clearAllSessions()
    dao.clearAllEvents()
  }
}

/**
 * Pure event-driven tracker that:
 * 1. Opens, updates (end % / peak temp / source), and closes charging sessions accurately.
 * 2. Saves a battery event ONLY when a meaningful value changed from the last saved reading,
 *    attaching the active charging sessionId and real current/wattage readings.
 * 3. Periodically prunes battery_events older than [retentionDays] to bound database growth.
 */
class BatteryEventTracker(
  private val store: HistoryPersistence,
  private val retentionDays: Int = DEFAULT_RETENTION_DAYS,
) {
  private var lastPruneTimestampMillis: Long = Long.MIN_VALUE

  suspend fun processReading(reading: BatteryReading): Boolean {
    val (sessionChanged, activeSessionId) = updateChargingSession(reading)
    val eventSaved = saveEventIfChanged(reading, activeSessionId)
    pruneIfDue(reading.updatedAtMillis)
    return eventSaved || sessionChanged
  }

  private suspend fun pruneIfDue(nowMillis: Long) {
    if (retentionDays <= 0 || nowMillis <= 0L) return
    val shouldPrune = lastPruneTimestampMillis == Long.MIN_VALUE ||
      (nowMillis - lastPruneTimestampMillis) >= PRUNE_INTERVAL_MS
    if (!shouldPrune) return

    val cutoffMillis = nowMillis - (retentionDays.toLong() * MILLIS_PER_DAY)
    if (cutoffMillis > 0L) {
      store.pruneEventsOlderThan(cutoffMillis)
    }
    lastPruneTimestampMillis = nowMillis
  }

  private suspend fun saveEventIfChanged(
    reading: BatteryReading,
    activeSessionId: Long?,
  ): Boolean {
    if (!reading.hasAnyData) return false

    val latest = store.getLatestEvent()
    val wattageChanged = reading.status == ChargeStatus.CHARGING && when {
      latest == null -> false
      latest.powerWatts == null && reading.powerWatts != null -> true
      latest.powerWatts != null && reading.powerWatts != null ->
        abs(latest.powerWatts - reading.powerWatts) >= WATTAGE_CHANGE_THRESHOLD_W
      else -> false
    }
    val hasChanged = latest == null ||
      latest.levelPercent != reading.levelPercent ||
      latest.temperatureCelsius != reading.temperatureCelsius ||
      latest.voltageMv != reading.voltageMv ||
      latest.status != reading.status.name ||
      latest.powerSource != reading.powerSource.name ||
      latest.sessionId != activeSessionId ||
      wattageChanged

    if (!hasChanged) return false

    store.insertEvent(
      BatteryEventEntity(
        timestampMillis = reading.updatedAtMillis,
        levelPercent = reading.levelPercent,
        temperatureCelsius = reading.temperatureCelsius,
        voltageMv = reading.voltageMv,
        status = reading.status.name,
        powerSource = reading.powerSource.name,
        currentMa = reading.currentMa,
        powerWatts = reading.powerWatts,
        sessionId = activeSessionId,
      ),
    )
    return true
  }

  private suspend fun updateChargingSession(reading: BatteryReading): Pair<Boolean, Long?> {
    val active = store.getActiveSession()
    val isActivelyCharging = reading.status == ChargeStatus.CHARGING
    val isStillPluggedFull = active != null &&
      reading.status == ChargeStatus.FULL &&
      reading.powerSource != PowerSource.BATTERY

    return when {
      active == null && isActivelyCharging -> {
        val insertedId = store.insertSession(
          ChargingSessionEntity(
            startTimeMillis = reading.updatedAtMillis,
            stopTimeMillis = null,
            durationMillis = null,
            startPercent = reading.levelPercent,
            endPercent = reading.levelPercent,
            maxTemperatureCelsius = reading.temperatureCelsius,
            powerSource = reading.powerSource.name,
            isActive = true,
          ),
        )
        true to insertedId
      }
      active != null && (isActivelyCharging || isStillPluggedFull) -> {
        val nextEndPercent = reading.levelPercent ?: active.endPercent
        val nextMaxTemp = maxNullable(active.maxTemperatureCelsius, reading.temperatureCelsius)
        val nextSource = if (active.powerSource == PowerSource.UNKNOWN.name && reading.powerSource != PowerSource.UNKNOWN) {
          reading.powerSource.name
        } else {
          active.powerSource
        }

        val changed = nextEndPercent != active.endPercent ||
          nextMaxTemp != active.maxTemperatureCelsius ||
          nextSource != active.powerSource

        if (changed) {
          store.updateSession(
            active.copy(
              endPercent = nextEndPercent,
              maxTemperatureCelsius = nextMaxTemp,
              powerSource = nextSource,
            ),
          )
        }
        changed to active.id
      }
      active != null -> {
        val stopTime = reading.updatedAtMillis.coerceAtLeast(active.startTimeMillis)
        val duration = (stopTime - active.startTimeMillis).coerceAtLeast(0L)
        store.updateSession(
          active.copy(
            stopTimeMillis = stopTime,
            durationMillis = duration,
            endPercent = reading.levelPercent ?: active.endPercent,
            maxTemperatureCelsius = maxNullable(active.maxTemperatureCelsius, reading.temperatureCelsius),
            isActive = false,
          ),
        )
        true to active.id
      }
      else -> false to null
    }
  }

  private fun maxNullable(a: Float?, b: Float?): Float? {
    return when {
      a == null -> b
      b == null -> a
      else -> maxOf(a, b)
    }
  }

  companion object {
    const val DEFAULT_RETENTION_DAYS = 90
    private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L
    private const val PRUNE_INTERVAL_MS = 6L * 60L * 60L * 1000L
    private const val WATTAGE_CHANGE_THRESHOLD_W = 0.5f
  }
}
