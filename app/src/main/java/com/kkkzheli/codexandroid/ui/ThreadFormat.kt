// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import com.kkkzheli.codexandroid.app.L10n
import com.kkkzheli.codexandroid.protocol.ThreadSummary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
