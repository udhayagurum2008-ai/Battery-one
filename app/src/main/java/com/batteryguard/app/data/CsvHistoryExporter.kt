package com.batteryguard.app.data

import com.batteryguard.app.data.local.ChargingSessionEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object CsvHistoryExporter {
  private const val HEADER =
    "id,start_time,stop_time,duration_minutes,start_percent,end_percent,peak_temp_c,power_source,in_progress"

  fun toCsv(sessions: List<ChargingSessionEntity>): String {
    val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
      timeZone = TimeZone.getTimeZone("UTC")
    }
    val sb = StringBuilder()
    sb.appendLine(HEADER)

    for (session in sessions) {
      val startIso = isoFormat.format(Date(session.startTimeMillis))
      val stopIso = session.stopTimeMillis?.let { isoFormat.format(Date(it)) } ?: "Not available"
      val durationMin = session.durationMillis?.let {
        String.format(Locale.US, "%.1f", it / 60_000.0)
      } ?: "Not available"
      val startPct = session.startPercent?.toString() ?: "Not available"
      val endPct = session.endPercent?.toString() ?: "Not available"
      val peakTemp = session.maxTemperatureCelsius?.let {
        String.format(Locale.US, "%.1f", it)
      } ?: "Not available"
      val row = listOf(
        session.id.toString(),
        startIso,
        stopIso,
        durationMin,
        startPct,
        endPct,
        peakTemp,
        session.powerSource,
        session.isActive.toString(),
      ).joinToString(",") { escapeCsvCell(it) }
      sb.appendLine(row)
    }

    return sb.toString()
  }

  private fun escapeCsvCell(value: String): String {
    val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
    return if (needsQuotes) {
      "\"${value.replace("\"", "\"\"")}\""
    } else {
      value
    }
  }
}
