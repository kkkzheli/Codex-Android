// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui.components

import com.kkkzheli.codexandroid.app.L10n
import java.util.Locale

data class ReasoningDisplay(
    val summary: List<String>,
    val content: List<String>,
)

internal fun buildReasoningDisplay(summary: List<String>, content: List<String>): ReasoningDisplay {
    val cleanSummary = summary.map { it.trim() }.filter { it.isNotEmpty() }
    val cleanContent = content.map { it.trim() }.filter { it.isNotEmpty() }
    val summaryText = cleanSummary.joinToString("\n")
    val contentParts = if (summaryText.isEmpty()) {
        cleanContent
    } else {
        cleanContent.filter { it != summaryText }
    }
    return ReasoningDisplay(cleanSummary, contentParts)
}

/** One-decimal thinking duration label, e.g. "12.3s" / "12.3秒". */
fun formatThinkingDuration(millis: Long, lang: L10n.Lang = L10n.current()): String {
    val seconds = String.format(Locale.US, "%.1f", millis.coerceAtLeast(0L) / 1000.0)
    return if (lang == L10n.Lang.EN) "${seconds}s" else "${seconds}秒"
}

/** Elapsed thinking time: completed duration wins, otherwise live while streaming. */
fun thinkingElapsedMs(startedAtMs: Long?, nowMs: Long, streaming: Boolean, durationMs: Long?): Long? {
    if (durationMs != null && durationMs >= 0L) return durationMs
    if (!streaming || startedAtMs == null) return null
    return (nowMs - startedAtMs).coerceAtLeast(0L)
}
