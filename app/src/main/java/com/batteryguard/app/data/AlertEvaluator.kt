package com.batteryguard.app.data

sealed interface AlertEvent {
  data class WarmTemperature(val tempCelsius: Float, val limitC: Int) : AlertEvent
  data class HotTemperature(val tempCelsius: Float, val limitC: Int) : AlertEvent
  data class ChargeReached80(val levelPercent: Int) : AlertEvent
  data class ChargeReached100(val levelPercent: Int) : AlertEvent
}

/**
 * Evaluates live battery readings against user-configurable thresholds with hysteresis
 * so each alert fires once per episode rather than spamming on every broadcast.
 */
class AlertEvaluator {

  private var warmAlerted = false
  private var hotAlerted = false
  private var charge80Alerted = false
  private var charge100Alerted = false

  fun evaluate(reading: BatteryReading, settings: AlertSettings): List<AlertEvent> {
    val events = mutableListOf<AlertEvent>()

    val isChargingOrDischarging = reading.status == ChargeStatus.CHARGING ||
      reading.status == ChargeStatus.DISCHARGING ||
      reading.status == ChargeStatus.FULL ||
      reading.status == ChargeStatus.NOT_CHARGING

    // Temperature checks (only when device provides real temperature)
    val temp = reading.temperatureCelsius
    if (temp != null && isChargingOrDischarging) {
      val hotLimit = settings.hotTempLimitC.toFloat()
      val warmLimit = settings.warmTempLimitC.toFloat()

      if (temp <= hotLimit - TEMP_HYSTERESIS_C) {
        hotAlerted = false
      }
      if (temp <= warmLimit - TEMP_HYSTERESIS_C) {
        warmAlerted = false
      }

      if (settings.hotTempEnabled && temp >= hotLimit) {
        if (!hotAlerted) {
          hotAlerted = true
          warmAlerted = true // Suppress duplicate warm notification while overheating
          events.add(AlertEvent.HotTemperature(tempCelsius = temp, limitC = settings.hotTempLimitC))
        }
      } else if (settings.warmTempEnabled && temp >= warmLimit) {
        if (!warmAlerted && !hotAlerted) {
          warmAlerted = true
          events.add(AlertEvent.WarmTemperature(tempCelsius = temp, limitC = settings.warmTempLimitC))
        }
      }
    }

    // Charge-level alarms (only while charging / plugged in full)
    val isPluggedCharging = reading.status == ChargeStatus.CHARGING ||
      (reading.status == ChargeStatus.FULL && reading.powerSource != PowerSource.BATTERY)

    val level = reading.levelPercent
    if (!isPluggedCharging) {
      charge80Alerted = false
      charge100Alerted = false
    } else if (level != null) {
      if (level <= 77) charge80Alerted = false
      if (level <= 97) charge100Alerted = false

      if (settings.charge100Enabled && level >= 100) {
        if (!charge100Alerted) {
          charge100Alerted = true
          charge80Alerted = true
          events.add(AlertEvent.ChargeReached100(levelPercent = level))
        }
      } else if (settings.charge80Enabled && level >= 80) {
        if (!charge80Alerted && !charge100Alerted) {
          charge80Alerted = true
          events.add(AlertEvent.ChargeReached80(levelPercent = level))
        }
      }
    }

    return events
  }

  fun reset() {
    warmAlerted = false
    hotAlerted = false
    charge80Alerted = false
    charge100Alerted = false
  }

  companion object {
    const val TEMP_HYSTERESIS_C = 2.0f
  }
}
