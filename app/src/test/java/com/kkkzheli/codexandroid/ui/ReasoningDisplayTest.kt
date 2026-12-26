// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import com.kkkzheli.codexandroid.ui.components.buildReasoningDisplay
import org.junit.Assert.assertEquals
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
}
