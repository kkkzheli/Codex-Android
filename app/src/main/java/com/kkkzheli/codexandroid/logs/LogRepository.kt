// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.logs

import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Loads persisted app logs and Codex app-server logs, grouped by local calendar day. */
object LogRepository {

    data class LogDaySummary(
        val date: String,
        val errors: Int,
        val warnings: Int,
    )

    fun availableDays(filesDir: File, cacheDir: File): List<LogDaySummary> {
        val appCounts = AppLog.dates().associateWith { AppLog.countLevels(it) }
        val codexCounts = codexDayCounts(filesDir, cacheDir)
        return (appCounts.keys + codexCounts.keys)
            .toSortedSet()
            .sortedDescending()
            .map { date ->
                val app = appCounts[date]
                val codex = codexCounts[date]
                LogDaySummary(
                    date = date,
                    errors = (app?.first ?: 0) + (codex?.first ?: 0),
                    warnings = (app?.second ?: 0) + (codex?.second ?: 0),
                )
            }
    }

    fun availableDates(filesDir: File, cacheDir: File): List<String> =
        availableDays(filesDir, cacheDir).map { it.date }

    fun readDay(filesDir: File, cacheDir: File, date: String): List<LogRecord> {
        val entries = ArrayList<LogRecord>()
        entries += AppLog.read(date)
        entries += readCodexDay(filesDir, cacheDir, date)
        return entries.sortedByDescending { it.timestampMs }
    }

    fun codexLogFile(filesDir: File): File? {
        val codexDir = File(filesDir, "runtime/rootfs/root/.codex")
        if (!codexDir.isDirectory) return null
        return codexDir.listFiles()
            ?.mapNotNull { file ->
                val match = Regex("^logs_(\\d+)\\.sqlite$").matchEntire(file.name) ?: return@mapNotNull null
                (match.groupValues[1].toIntOrNull() ?: return@mapNotNull null) to file
            }
            ?.maxByOrNull { it.first }
            ?.second
    }

    private fun codexDayCounts(filesDir: File, cacheDir: File): Map<String, Pair<Int, Int>> {
        val file = codexLogFile(filesDir) ?: return emptyMap()
        val db = openCodexDb(file, filesDir, cacheDir) ?: return emptyMap()
        return runCatching {
            db.rawQuery(
                "SELECT date(ts, 'unixepoch', 'localtime') AS d, " +
                    "SUM(CASE WHEN UPPER(level) IN ('ERROR','FATAL','SEVERE','ERR') THEN 1 ELSE 0 END), " +
                    "SUM(CASE WHEN UPPER(level) IN ('WARN','WARNING') THEN 1 ELSE 0 END) " +
                    "FROM logs GROUP BY d ORDER BY d DESC",
                null,
            ).use { cursor ->
                val counts = LinkedHashMap<String, Pair<Int, Int>>()
                while (cursor.moveToNext()) {
                    val date = cursor.getString(0)
                    if (date.isNullOrBlank()) continue
                    counts[date] = cursor.getInt(1) to cursor.getInt(2)
                }
                counts
            }
        }.getOrDefault(emptyMap()).also { runCatching { db.close() } }
    }

    private fun readCodexDay(filesDir: File, cacheDir: File, date: String): List<LogRecord> {
        val file = codexLogFile(filesDir) ?: return emptyList()
        val (startMs, endMs) = dayRange(date) ?: return emptyList()
        val db = openCodexDb(file, filesDir, cacheDir) ?: return emptyList()
        return runCatching {
            db.rawQuery(
                "SELECT ts, level, target, feedback_log_body FROM logs " +
                    "WHERE ts >= ? AND ts < ? ORDER BY ts DESC, id DESC",
                arrayOf((startMs / 1000).toString(), (endMs / 1000).toString()),
            ).use { cursor ->
                val out = ArrayList<LogRecord>(cursor.count)
                while (cursor.moveToNext()) {
                    val ts = cursor.getLong(0) * 1000L
                    val level = normalizeLevel(cursor.getString(1).orEmpty())
                    val target = cursor.getString(2).orEmpty()
                    val body = cursor.getString(3).orEmpty()
                    out += LogRecord(ts, level, "Codex", target, body)
                }
                out
            }
        }.getOrDefault(emptyList()).also { runCatching { db.close() } }
    }

    private fun openCodexDb(file: File, filesDir: File, cacheDir: File): SQLiteDatabase? {
        val direct = runCatching {
            SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        }.getOrNull()
        if (direct != null) return direct
        // WAL databases can refuse a read-only open if the shm file is missing; work on a copy.
        return runCatching {
            val dir = File(cacheDir, "logs-view")
            if (!dir.isDirectory) dir.mkdirs()
            val copy = File(dir, file.name)
            file.copyTo(copy, overwrite = true)
            for (suffix in listOf("-wal", "-shm")) {
                val side = File(file.parentFile, file.name + suffix)
                val sideCopy = File(dir, copy.name + suffix)
                if (side.isFile) side.copyTo(sideCopy, overwrite = true) else sideCopy.delete()
            }
            SQLiteDatabase.openDatabase(copy.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
        }.getOrNull()
    }

    internal fun dayRange(date: String): Pair<Long, Long>? = runCatching {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        val startCal = Calendar.getInstance().apply {
            time = parser.parse(date) ?: error("bad date")
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val endCal = (startCal.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
        startCal.timeInMillis to endCal.timeInMillis
    }.getOrNull()

    fun formatTime(timestampMs: Long): String =
        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(timestampMs))
}
