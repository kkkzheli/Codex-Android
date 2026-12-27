// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import com.kkkzheli.codexandroid.app.L10n
import com.kkkzheli.codexandroid.protocol.ThreadSummary
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

fun threadTitle(thread: ThreadSummary): String {
    thread.name?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
    val firstLine = thread.preview.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }
    if (firstLine.isNullOrEmpty()) return L10n.t("未命名线程", "未命名執行緒", "Untitled thread")
    return if (firstLine.length > 60) firstLine.take(59) + "…" else firstLine
}

fun relativeTime(epochSeconds: Long, nowSeconds: Long = System.currentTimeMillis() / 1000, lang: L10n.Lang = L10n.current()): String {
    val diff = nowSeconds - epochSeconds
    return when {
        diff < 60 -> L10n.pick(lang, "刚刚", "剛剛", "Just now")
        diff < 3600 -> L10n.pick(lang, "${diff / 60} 分钟前", "${diff / 60} 分鐘前", "${diff / 60} min ago")
        diff < 86400 -> L10n.pick(lang, "${diff / 3600} 小时前", "${diff / 3600} 小時前", "${diff / 3600} hr ago")
        diff < 2 * 86400 -> L10n.pick(lang, "昨天", "昨天", "Yesterday")
        diff < 7 * 86400 -> L10n.pick(lang, "${diff / 86400} 天前", "${diff / 86400} 天前", "${diff / 86400} days ago")
        else -> SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(epochSeconds * 1000))
    }
}

fun formatDuration(millis: Long, lang: L10n.Lang = L10n.current()): String {
    val seconds = String.format(Locale.US, "%.1f", millis / 1000.0)
    return if (millis < 1000) {
        L10n.pick(lang, "耗时 $millis ms", "耗時 $millis ms", "Took $millis ms")
    } else {
        L10n.pick(lang, "耗时 $seconds 秒", "耗時 $seconds 秒", "Took $seconds s")
    }
}

/** Compact elapsed clock, e.g. "00:12" or "1:02:03". Used for live turn/overlay timers. */
fun formatElapsedClock(millis: Long): String {
    val totalSeconds = millis.coerceAtLeast(0L) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

/** Compact duration for the per-message metadata line, e.g. "12.3秒" / "12.3s". */
fun formatCompactDuration(millis: Long, lang: L10n.Lang = L10n.current()): String {
    val safe = millis.coerceAtLeast(0L)
    if (safe >= 60_000L) return formatElapsedClock(safe)
    val value = String.format(Locale.US, "%.1f", safe / 1000.0)
    val unit = L10n.pick(lang, "秒", "秒", "s")
    return "$value$unit"
}

/** Per-turn timestamp label: "HH:mm" today, "MM-dd HH:mm" this year, full date otherwise. */
fun formatTurnTimestamp(
    epochMs: Long,
    nowMs: Long = System.currentTimeMillis(),
    zone: TimeZone = TimeZone.getDefault(),
): String {
    val time = Calendar.getInstance(zone).apply { timeInMillis = epochMs }
    val now = Calendar.getInstance(zone).apply { timeInMillis = nowMs }
    val hour = time.get(Calendar.HOUR_OF_DAY)
    val minute = time.get(Calendar.MINUTE)
    return when {
        time.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
            time.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR) ->
            String.format(Locale.US, "%02d:%02d", hour, minute)

        time.get(Calendar.YEAR) == now.get(Calendar.YEAR) ->
            String.format(
                Locale.US,
                "%02d-%02d %02d:%02d",
                time.get(Calendar.MONTH) + 1,
                time.get(Calendar.DAY_OF_MONTH),
                hour,
                minute,
            )

        else -> String.format(
            Locale.US,
            "%04d-%02d-%02d %02d:%02d",
            time.get(Calendar.YEAR),
            time.get(Calendar.MONTH) + 1,
            time.get(Calendar.DAY_OF_MONTH),
            hour,
            minute,
        )
    }
}
