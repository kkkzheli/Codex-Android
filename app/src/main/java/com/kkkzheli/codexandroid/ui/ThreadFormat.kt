package com.kkkzheli.codexandroid.ui

import com.kkkzheli.codexandroid.protocol.ThreadSummary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun threadTitle(thread: ThreadSummary): String {
    thread.name?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
    val firstLine = thread.preview.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }
    if (firstLine.isNullOrEmpty()) return "未命名线程"
    return if (firstLine.length > 60) firstLine.take(59) + "…" else firstLine
}

fun relativeTime(epochSeconds: Long, nowSeconds: Long = System.currentTimeMillis() / 1000): String {
    val diff = nowSeconds - epochSeconds
    return when {
        diff < 60 -> "刚刚"
        diff < 3600 -> "${diff / 60} 分钟前"
        diff < 86400 -> "${diff / 3600} 小时前"
        diff < 2 * 86400 -> "昨天"
        diff < 7 * 86400 -> "${diff / 86400} 天前"
        else -> SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(epochSeconds * 1000))
    }
}

fun formatDuration(millis: Long): String =
    if (millis < 1000) "耗时 $millis ms" else "耗时 ${String.format(Locale.US, "%.1f", millis / 1000.0)} 秒"
