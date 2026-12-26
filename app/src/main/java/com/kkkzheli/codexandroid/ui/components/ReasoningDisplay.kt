// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui.components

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
