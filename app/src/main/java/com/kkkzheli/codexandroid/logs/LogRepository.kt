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
    private const val MAX_ROWS_PER_DAY = 3000

    fun availableDates(filesDir: File, cacheDir: File): List<String> {
        val dates = sortedSetOf<String>()
        dates += AppLog.dates()
        dates += codexDates(filesDir, cacheDir)
        return dates.sortedDescending()
    }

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

    private fun codexDates(filesDir: File, cacheDir: File): List<String> {
        val file = codexLogFile(filesDir) ?: return emptyList()
        val db = openCodexDb(file, filesDir, cacheDir) ?: return emptyList()
        return runCatching {
            db.rawQuery(
                "SELECT DISTINCT date(ts, 'unixepoch', 'localtime') AS d FROM logs ORDER BY d DESC LIMIT 90",
                null,
            ).use { cursor ->
                val dates = ArrayList<String>()
                while (cursor.moveToNext()) {
                    val d = cursor.getString(0)
                    if (!d.isNullOrBlank()) dates += d
                }
                dates
            }
        }.getOrDefault(emptyList()).also { runCatching { db.close() } }
    }

    private fun readCodexDay(filesDir: File, cacheDir: File, date: String): List<LogRecord> {
        val file = codexLogFile(filesDir) ?: return emptyList()
        val (startMs, endMs) = dayRange(date) ?: return emptyList()
        val db = openCodexDb(file, filesDir, cacheDir) ?: return emptyList()
        return runCatching {
            db.rawQuery(
                "SELECT ts, level, target, feedback_log_body FROM logs " +
                    "WHERE ts >= ? AND ts < ? ORDER BY ts DESC, id DESC LIMIT $MAX_ROWS_PER_DAY",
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
