// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.logs

import java.io.File
import java.nio.file.Files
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
    fun day_range_covers_24_hour_window() {
        val range = LogRepository.dayRange("2026-12-26")
        assertTrue(range != null)
        val (start, end) = range!!
        assertTrue(end > start)
        assertTrue(end - start in 23L * 3600_000..25L * 3600_000)
    }
}
