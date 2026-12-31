// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.app

/** Result of parsing `/loop <arg>`: start a recurring prompt, stop, show status, or invalid. */
sealed interface LoopAction {
    data class Start(val intervalMs: Long, val prompt: String) : LoopAction
    data object Stop : LoopAction
    data object Status : LoopAction
    data object Invalid : LoopAction
}

/**
 * Parses `/loop` — repeats a prompt (or a slash command) on a fixed interval, similar to the
 * desktop CLI loop helpers. Accepted forms: `/loop 5m <prompt>`, `/loop 30s <prompt>`,
 * `/loop every 10 minutes <prompt>`, `/loop 每2分钟 <prompt>`, `/loop <prompt>` (default 10m),
 * `/loop stop`, `/loop status`.
 */
object LoopParser {
    const val DEFAULT_INTERVAL_MS = 10 * 60 * 1000L
    const val MIN_INTERVAL_MS = 5_000L
    const val MAX_INTERVAL_MS = 24 * 60 * 60 * 1000L

    private val STOP_WORDS = setOf("stop", "off", "停止", "停", "停止循环", "取消", "end")
    private val STATUS_WORDS = setOf("status", "状态", "狀態")

    private val INTERVAL_PATTERN = Regex(
        "^(\\d+(?:\\.\\d+)?)\\s*(毫秒|秒钟|秒|分钟|分|个小时|小时|时|天|ms|seconds?|secs?|s|minutes?|mins?|m|hours?|hrs?|h|days?|d)(?=[\\s,，]|$|[^A-Za-z0-9])",
        RegexOption.IGNORE_CASE,
    )

    fun parse(raw: String): LoopAction {
        val text = raw.trim()
        if (text.isEmpty()) return LoopAction.Status
        val firstToken = text.takeWhile { !it.isWhitespace() }.lowercase()
        if (firstToken in STOP_WORDS) return LoopAction.Stop
        if (firstToken in STATUS_WORDS) return LoopAction.Status

        var intervalMs: Long? = null
        var rest = text
        val everyPrefix = Regex("^(?:every\\s+|每(?:隔)?\\s*)", RegexOption.IGNORE_CASE).find(text)
        if (everyPrefix != null) {
            val after = text.substring(everyPrefix.range.last + 1)
            consumeInterval(after)?.let { (ms, remainder) ->
                intervalMs = ms
                rest = remainder
            }
        }
        if (intervalMs == null) {
            consumeInterval(text)?.let { (ms, remainder) ->
                intervalMs = ms
                rest = remainder
            }
        }
        val resolved = intervalMs ?: return LoopAction.Start(DEFAULT_INTERVAL_MS, text)
        val prompt = rest.trim().trimStart(',', '，').trim()
        if (prompt.isEmpty()) return LoopAction.Invalid
        return LoopAction.Start(resolved.coerceIn(MIN_INTERVAL_MS, MAX_INTERVAL_MS), prompt)
    }

    private fun consumeInterval(input: String): Pair<Long, String>? {
        val match = INTERVAL_PATTERN.find(input) ?: return null
        val value = match.groupValues[1].toDoubleOrNull() ?: return null
        val unit = match.groupValues[2].lowercase()
        val factor = when {
            unit == "ms" || unit == "毫秒" -> 1.0
            unit == "s" || unit == "sec" || unit == "secs" || unit.startsWith("second") ||
                unit == "秒" || unit == "秒钟" -> 1_000.0
            unit == "m" || unit == "min" || unit == "mins" || unit.startsWith("minute") ||
                unit == "分" || unit == "分钟" -> 60_000.0
            unit == "h" || unit == "hr" || unit == "hrs" || unit.startsWith("hour") ||
                unit == "小时" || unit == "个小时" || unit == "时" -> 3_600_000.0
            unit == "d" || unit.startsWith("day") || unit == "天" -> 86_400_000.0
            else -> return null
        }
        val ms = (value * factor).toLong().coerceAtLeast(0L)
        return ms to input.substring(match.range.last + 1)
    }

    fun formatInterval(ms: Long): String = when {
        ms > 0 && ms % 3_600_000L == 0L -> "${ms / 3_600_000L}h"
        ms > 0 && ms % 60_000L == 0L -> "${ms / 60_000L}m"
        ms > 0 && ms % 1_000L == 0L -> "${ms / 1_000L}s"
        else -> "${ms}ms"
    }
}
