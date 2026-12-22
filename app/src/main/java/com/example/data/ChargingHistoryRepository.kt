package com.example.data

import com.example.data.local.BatteryEventEntity
import com.example.data.local.BatteryHistoryDao
import com.example.data.local.ChargingSessionEntity
import kotlinx.coroutines.flow.Flow

interface HistoryPersistence {
  suspend fun getActiveSession(): ChargingSessionEntity?
  suspend fun insertSession(session: ChargingSessionEntity): Long
  suspend fun updateSession(session: ChargingSessionEntity)
  suspend fun getLatestEvent(): BatteryEventEntity?
  suspend fun insertEvent(event: BatteryEventEntity): Long
}

class ChargingHistoryRepository(
  private val dao: BatteryHistoryDao,
) : HistoryPersistence {

  val sessions: Flow<List<ChargingSessionEntity>> = dao.observeAllSessions()
  val eventCount: Flow<Int> = dao.observeEventCount()

  fun observeEventsSince(sinceMillis: Long): Flow<List<BatteryEventEntity>> =
    dao.observeEventsSince(sinceMillis)

  fun observeSessionsSince(sinceMillis: Long): Flow<List<ChargingSessionEntity>> =
    dao.observeSessionsSince(sinceMillis)

  override suspend fun getActiveSession(): ChargingSessionEntity? = dao.getActiveSession()
  override suspend fun insertSession(session: ChargingSessionEntity): Long = dao.insertSession(session)
  override suspend fun updateSession(session: ChargingSessionEntity) = dao.updateSession(session)
  override suspend fun getLatestEvent(): BatteryEventEntity? = dao.getLatestEvent()
  override suspend fun insertEvent(event: BatteryEventEntity): Long = dao.insertEvent(event)

  suspend fun clearAllHistory() {
    dao.clearAllSessions()
    dao.clearAllEvents()
  }
}

/**
 * Pure event-driven tracker that:
 * 1. Saves a battery event ONLY when a meaningful value changed from the last saved reading.
 * 2. Opens, updates (end % / peak temp / source), and closes charging sessions accurately.
 */
class BatteryEventTracker(
  private val store: HistoryPersistence,
) {

  suspend fun processReading(reading: BatteryReading): Boolean {
    val eventSaved = saveEventIfChanged(reading)
    val sessionChanged = updateChargingSession(reading)
    return eventSaved || sessionChanged
  }

  private suspend fun saveEventIfChanged(reading: BatteryReading): Boolean {
    if (!reading.hasAnyData) return false

    val latest = store.getLatestEvent()
    val hasChanged = latest == null ||
      latest.levelPercent != reading.levelPercent ||
      latest.temperatureCelsius != reading.temperatureCelsius ||
      latest.voltageMv != reading.voltageMv ||
      latest.status != reading.status.name ||
      latest.powerSource != reading.powerSource.name

    if (!hasChanged) return false

    store.insertEvent(
      BatteryEventEntity(
        timestampMillis = reading.updatedAtMillis,
        levelPercent = reading.levelPercent,
        temperatureCelsius = reading.temperatureCelsius,
        voltageMv = reading.voltageMv,
        status = reading.status.name,
        powerSource = reading.powerSource.name,
      ),
    )
    return true
  }

  private suspend fun updateChargingSession(reading: BatteryReading): Boolean {
    val active = store.getActiveSession()
    val isActivelyCharging = reading.status == ChargeStatus.CHARGING
    val isStillPluggedFull = active != null &&
      reading.status == ChargeStatus.FULL &&
      reading.powerSource != PowerSource.BATTERY

    return when {
      active == null && isActivelyCharging -> {
        store.insertSession(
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
        true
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
        changed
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
        true
      }
      else -> false
    }
  }

  private fun maxNullable(a: Float?, b: Float?): Float? {
    return when {
      a == null -> b
      b == null -> a
      else -> maxOf(a, b)
    }
  }
}
