package com.batteryguard.app.data

sealed interface AlertEvent {
  data class WarmTemperature(val tempCelsius: Float, val limitC: Int) : AlertEvent
  data class HotTemperature(val tempCelsius: Float, val limitC: Int) : AlertEvent
  data class ChargeLimitReached(val levelPercent: Int, val targetPercent: Int) : AlertEvent
  data class ChargeReached100(val levelPercent: Int) : AlertEvent
}

/**
 * Evaluates live battery readings against user-configurable thresholds with hysteresis
 * so each alert fires once per episode rather than spamming on every broadcast.
 */
class AlertEvaluator {

  private var warmAlerted = false
  private var hotAlerted = false
  private var chargeLimitAlerted = false
  private var charge100Alerted = false
  private var lastChargeTargetPercent: Int? = null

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

    val targetPercent = settings.chargeLimitPercent.coerceIn(
      AlertSettings.MIN_CHARGE_LIMIT_PERCENT,
      AlertSettings.MAX_CHARGE_LIMIT_PERCENT,
    )
    if (lastChargeTargetPercent != null && lastChargeTargetPercent != targetPercent) {
      chargeLimitAlerted = false
    }
    lastChargeTargetPercent = targetPercent

    // Charge-level alarms (only while charging / plugged in full)
    val isPluggedCharging = reading.status == ChargeStatus.CHARGING ||
      (reading.status == ChargeStatus.FULL && reading.powerSource != PowerSource.BATTERY)

    val level = reading.levelPercent
    if (!isPluggedCharging) {
      chargeLimitAlerted = false
      charge100Alerted = false
    } else if (level != null) {
      if (level <= targetPercent - CHARGE_HYSTERESIS_PERCENT) {
        chargeLimitAlerted = false
      }
      if (level <= 100 - CHARGE_HYSTERESIS_PERCENT) {
        charge100Alerted = false
      }

      when {
        settings.chargeLimitEnabled && targetPercent == 100 && level >= 100 -> {
          if (!chargeLimitAlerted && !charge100Alerted) {
            chargeLimitAlerted = true
            charge100Alerted = true
            events.add(AlertEvent.ChargeLimitReached(levelPercent = level, targetPercent = 100))
          }
        }
        settings.charge100Enabled && level >= 100 -> {
          if (!charge100Alerted) {
            charge100Alerted = true
            chargeLimitAlerted = true
            events.add(AlertEvent.ChargeReached100(levelPercent = level))
          }
        }
        settings.chargeLimitEnabled && level >= targetPercent -> {
          if (!chargeLimitAlerted && !charge100Alerted) {
            chargeLimitAlerted = true
            events.add(AlertEvent.ChargeLimitReached(levelPercent = level, targetPercent = targetPercent))
          }
        }
      }
    }

    return events
  }

  fun reset() {
    warmAlerted = false
    hotAlerted = false
    chargeLimitAlerted = false
    charge100Alerted = false
    lastChargeTargetPercent = null
  }

  companion object {
    const val TEMP_HYSTERESIS_C = 2.0f
    const val CHARGE_HYSTERESIS_PERCENT = 3
  }
}
