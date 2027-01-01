// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import com.kkkzheli.codexandroid.app.L10n
import com.kkkzheli.codexandroid.ui.components.buildReasoningDisplay
import com.kkkzheli.codexandroid.ui.components.formatThinkingDuration
import com.kkkzheli.codexandroid.ui.components.thinkingElapsedMs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReasoningDisplayTest {
    @Test
    fun trims_and_drops_blank_parts() {
        val display = buildReasoningDisplay(
            summary = listOf("  Step one  ", " ", "\n"),
            content = listOf("", "  raw chain  "),
        )
        assertEquals(listOf("Step one"), display.summary)
        assertEquals(listOf("raw chain"), display.content)
    }

    @Test
    fun duplicate_content_equal_to_summary_is_hidden() {
        val display = buildReasoningDisplay(
            summary = listOf("Plan the edit", "Check the result"),
            content = listOf("Plan the edit\nCheck the result"),
        )
        assertEquals(listOf("Plan the edit", "Check the result"), display.summary)
        assertTrue(display.content.isEmpty())
    }

    @Test
    fun distinct_content_is_kept_alongside_summary() {
        val display = buildReasoningDisplay(
            summary = listOf("Summary line"),
            content = listOf("Detailed thought"),
        )
        assertEquals(listOf("Summary line"), display.summary)
        assertEquals(listOf("Detailed thought"), display.content)
    }

    @Test
    fun content_only_reasoning_is_preserved() {
        val display = buildReasoningDisplay(summary = emptyList(), content = listOf("Chain of thought"))
        assertTrue(display.summary.isEmpty())
        assertEquals(listOf("Chain of thought"), display.content)
    }

    @Test
    fun thinking_duration_keeps_one_decimal_in_all_languages() {
        assertEquals("12.3s", formatThinkingDuration(12_340L, L10n.Lang.EN))
        assertEquals("12.3秒", formatThinkingDuration(12_340L, L10n.Lang.ZH_CN))
        assertEquals("12.3秒", formatThinkingDuration(12_340L, L10n.Lang.ZH_TW))
        assertEquals("65.4s", formatThinkingDuration(65_400L, L10n.Lang.EN))
        assertEquals("0.0s", formatThinkingDuration(0L, L10n.Lang.EN))
    }

    @Test
    fun live_thinking_elapsed_uses_start_until_completed_duration_exists() {
        assertNull(thinkingElapsedMs(startedAtMs = null, nowMs = 2500L, streaming = true, durationMs = null))
        assertEquals(1500L, thinkingElapsedMs(startedAtMs = 1000L, nowMs = 2500L, streaming = true, durationMs = null))
        assertEquals(0L, thinkingElapsedMs(startedAtMs = 3000L, nowMs = 2000L, streaming = true, durationMs = null))
        assertEquals(4200L, thinkingElapsedMs(startedAtMs = 1000L, nowMs = 9999L, streaming = true, durationMs = 4200L))
        assertEquals(4200L, thinkingElapsedMs(startedAtMs = 1000L, nowMs = 9999L, streaming = false, durationMs = 4200L))
        assertNull(thinkingElapsedMs(startedAtMs = 1000L, nowMs = 9999L, streaming = false, durationMs = null))
    }
}
