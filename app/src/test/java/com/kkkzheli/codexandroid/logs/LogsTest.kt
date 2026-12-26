// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.logs

import java.io.File
import java.nio.file.Files
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LogsTest {

    @Test
    fun level_normalization_and_ranking() {
        assertEquals("WARN", normalizeLevel("warning"))
        assertEquals("ERROR", normalizeLevel("fatal"))
        assertEquals("INFO", normalizeLevel("weird"))
        assertTrue(levelRank("ERROR") > levelRank("WARN"))
        assertTrue(levelRank("WARN") > levelRank("INFO"))
        assertTrue(levelRank("INFO") > levelRank("DEBUG"))
        assertTrue(levelRank("DEBUG") > levelRank("TRACE"))
    }

    @Test
    fun app_log_persists_by_day_and_reads_back() {
        val dir = Files.createTempDirectory("kkkzheli-applog-test").toFile()
        try {
            AppLog.install(dir)
            AppLog.log("warning", "test", "line one\nline two")
            AppLog.log("ERROR", "engine", "boom")
            val dates = AppLog.dates()
            assertEquals(1, dates.size)
            val expectedDate = dates.single()
            val records = AppLog.read(expectedDate)
            assertEquals(2, records.size)
            assertEquals("WARN", records[0].level)
            assertEquals("line one line two", records[0].message)
            assertEquals("App", records[0].source)
            assertEquals("ERROR", records[1].level)
            assertEquals("boom", records[1].message)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun ansi_escape_sequences_are_stripped_from_logs() {
        val dir = Files.createTempDirectory("kkkzheli-applog-ansi-test").toFile()
        try {
            AppLog.install(dir)
            AppLog.log("ERROR", "engine", "\u001B[2m2026-12-26\u001B[0m \u001B[31mERROR\u001B[0m boom")
            val records = AppLog.read(AppLog.dates().single())
            assertEquals("2026-12-26 ERROR boom", records.single().message)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun all_dates_are_listed_with_error_and_warning_counts() {
        val dir = Files.createTempDirectory("kkkzheli-applog-dates-test").toFile()
        try {
            val logs = File(dir, "applogs").apply { mkdirs() }
            AppLog.install(dir)
            File(logs, "app-2024-01-01.log").writeText(
                "1704067200000\tERROR\tengine\tfirst\n" +
                    "1704067201000\tWARN\tengine\tsecond\n" +
                    "1704067202000\tINFO\tengine\tthird\n",
                Charsets.UTF_8,
            )
            File(logs, "app-2024-01-02.log").writeText(
                "1704153600000\tERROR\tengine\tboom\n" +
                    "1704153601000\twarning\tengine\tcareful\n",
                Charsets.UTF_8,
            )
            val days = LogRepository.availableDays(dir, dir)
            assertEquals(listOf("2024-01-02", "2024-01-01"), days.map { it.date })
            assertEquals(LogRepository.LogDaySummary("2024-01-02", errors = 1, warnings = 1), days[0])
            assertEquals(LogRepository.LogDaySummary("2024-01-01", errors = 1, warnings = 1), days[1])
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun severity_and_time_slot_filters_apply() {
        fun at(hour: Int, minute: Int = 0): Long = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 26, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val entries = listOf(
            LogRecord(at(1), "INFO", "App", "t", "night info"),
            LogRecord(at(7), "WARN", "App", "t", "morning warn"),
            LogRecord(at(9), "ERROR", "App", "t", "morning error"),
            LogRecord(at(19), "ERROR", "App", "t", "evening error"),
        )
        assertEquals(
            listOf("morning error", "evening error"),
            filterLogRecords(entries, LogSeverityFilter.ERRORS, LogTimeSlot.ALL).map { it.message },
        )
        assertEquals(
            listOf("morning warn", "morning error", "evening error"),
            filterLogRecords(entries, LogSeverityFilter.WARNINGS_AND_ERRORS, LogTimeSlot.ALL).map { it.message },
        )
        assertEquals(
            listOf("morning warn", "morning error"),
            filterLogRecords(entries, LogSeverityFilter.ALL, LogTimeSlot.MORNING).map { it.message },
        )
        assertEquals(
            listOf("evening error"),
            filterLogRecords(entries, LogSeverityFilter.ALL, LogTimeSlot.EVENING).map { it.message },
        )
        assertEquals(
            listOf("night info"),
            filterLogRecords(entries, LogSeverityFilter.ALL, LogTimeSlot.NIGHT).map { it.message },
        )
    }

    @Test
    fun day_range_covers_24_hour_window() {
        val range = LogRepository.dayRange("2026-12-26")
        assertTrue(range != null)
        val (start, end) = range!!
        assertTrue(end > start)
        assertTrue(end - start in 23L * 3600_000..25L * 3600_000)
    }
}
