// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.logs

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LogRecord(
    val timestampMs: Long,
    val level: String,
    val source: String,
    val tag: String,
    val message: String,
) {
    val normalizedLevel: String get() = normalizeLevel(level)
}

fun normalizeLevel(raw: String): String = when (raw.trim().uppercase(Locale.US)) {
    "WARNING" -> "WARN"
    "ERR", "SEVERE", "FATAL" -> "ERROR"
    "TRACE", "DEBUG", "INFO", "WARN", "ERROR" -> raw.trim().uppercase(Locale.US)
    else -> "INFO"
}

fun levelRank(level: String): Int = when (normalizeLevel(level)) {
    "TRACE" -> 0
    "DEBUG" -> 1
    "INFO" -> 2
    "WARN" -> 3
    "ERROR" -> 4
    else -> 2
}

private val ansiEscape = Regex("\u001B\\[[0-9;?]*[ -/]*[@-~]")

fun stripAnsi(text: String): String = text.replace(ansiEscape, "")

/** Persistent per-day application log files under filesDir/applogs. */
object AppLog {
    private val lock = Any()
    private var dir: File? = null
    private val dayFormat = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd", Locale.US) }

    fun install(filesDir: File) {
        synchronized(lock) {
            val target = File(filesDir, "applogs")
            if (!target.isDirectory) target.mkdirs()
            dir = target
        }
    }

    fun log(level: String, tag: String, message: String) {
        val directory = synchronized(lock) { dir } ?: return
        val now = System.currentTimeMillis()
        val normalized = normalizeLevel(level)
        val date = dayFormat.get()!!.format(Date(now))
        val cleanTag = tag.replace(Regex("[\\t\\r\\n]+"), " ").take(64)
        val cleanMessage = stripAnsi(message).replace(Regex("[\\r\\n]+"), " ").take(8000)
        val line = "$now\t$normalized\t$cleanTag\t$cleanMessage\n"
        synchronized(lock) {
            runCatching {
                if (!directory.isDirectory) directory.mkdirs()
                File(directory, "app-$date.log").appendText(line, Charsets.UTF_8)
            }
        }
    }

    fun dates(): List<String> {
        val directory = synchronized(lock) { dir } ?: return emptyList()
        return directory.listFiles()
            ?.mapNotNull { file ->
                val match = Regex("^app-(\\d{4}-\\d{2}-\\d{2})\\.log$").matchEntire(file.name)
                match?.groupValues?.get(1)
            }
            ?.sortedDescending()
            .orEmpty()
    }

    /** (errors, warnings) recorded in the app log file for [date]. */
    fun countLevels(date: String): Pair<Int, Int> {
        val directory = synchronized(lock) { dir } ?: return 0 to 0
        val file = File(directory, "app-$date.log")
        if (!file.isFile) return 0 to 0
        var errors = 0
        var warnings = 0
        runCatching {
            file.forEachLine { line ->
                val parts = line.split('\t', limit = 4)
                if (parts.size < 2) return@forEachLine
                when (normalizeLevel(parts[1])) {
                    "ERROR" -> errors++
                    "WARN" -> warnings++
                }
            }
        }
        return errors to warnings
    }

    fun read(date: String): List<LogRecord> {
        val directory = synchronized(lock) { dir } ?: return emptyList()
        val file = File(directory, "app-$date.log")
        if (!file.isFile) return emptyList()
        return runCatching {
            file.readLines(Charsets.UTF_8).mapNotNull { line ->
                val parts = line.split('\t', limit = 4)
                if (parts.size < 4) return@mapNotNull null
                val ts = parts[0].toLongOrNull() ?: return@mapNotNull null
                LogRecord(
                    timestampMs = ts,
                    level = normalizeLevel(parts[1]),
                    source = "App",
                    tag = parts[2],
                    message = stripAnsi(parts[3]),
                )
            }
        }.getOrDefault(emptyList())
    }
}
