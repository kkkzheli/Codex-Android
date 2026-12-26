// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.logs

import java.util.Calendar

enum class LogSeverityFilter {
    ALL,
    WARNINGS_AND_ERRORS,
    ERRORS,
}

enum class LogTimeSlot(val startHour: Int, val endHourExclusive: Int) {
    ALL(0, 24),
    NIGHT(0, 6),
    MORNING(6, 12),
    AFTERNOON(12, 18),
    EVENING(18, 24);

    fun contains(hour: Int): Boolean = hour in startHour until endHourExclusive
}

fun filterLogRecords(
    entries: List<LogRecord>,
    severity: LogSeverityFilter = LogSeverityFilter.ALL,
    timeSlot: LogTimeSlot = LogTimeSlot.ALL,
): List<LogRecord> = entries.filter { entry ->
    val rank = levelRank(entry.level)
    val severityOk = when (severity) {
        LogSeverityFilter.ALL -> true
        LogSeverityFilter.WARNINGS_AND_ERRORS -> rank >= levelRank("WARN")
        LogSeverityFilter.ERRORS -> rank >= levelRank("ERROR")
    }
    if (!severityOk) return@filter false
    if (timeSlot == LogTimeSlot.ALL) return@filter true
    val hour = Calendar.getInstance().apply { timeInMillis = entry.timestampMs }.get(Calendar.HOUR_OF_DAY)
    timeSlot.contains(hour)
}
