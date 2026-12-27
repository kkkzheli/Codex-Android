// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.usage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TokenAccountingTest {
    @Test
    fun inclusive_input_is_split_into_fresh_and_cache_read() {
        val b = TokenAccounting.breakdown(
            inputTokens = 190171,
            cachedInputTokens = 189952,
            outputTokens = 30,
            reasoningOutputTokens = 19,
            totalTokens = 190201,
        )
        assertEquals(219L, b.freshInputTokens)
        assertEquals(189952L, b.cacheReadTokens)
        assertEquals(0L, b.cacheWriteTokens)
        assertEquals(190171L, b.promptTokens)
        assertEquals(11L, b.nonReasoningOutputTokens)
        assertEquals(190201L, b.consumedTokens)
        assertEquals(190201L, b.billedTokens)
        assertEquals(100, b.cacheHitRatePercent)
        assertEquals(63, b.reasoningSharePercent)
    }

    @Test
    fun cache_write_is_not_double_counted_as_fresh_input() {
        val b = TokenAccounting.breakdown(
            inputTokens = 1000,
            cachedInputTokens = 600,
            cacheWriteInputTokens = 150,
            outputTokens = 100,
            reasoningOutputTokens = 25,
            totalTokens = 1100,
        )
        assertEquals(250L, b.freshInputTokens)
        assertEquals(1000L, b.promptTokens)
        assertEquals(60, b.cacheHitRatePercent)
        assertEquals(75L, b.nonReasoningOutputTokens)
        assertEquals(1100L, b.consumedTokens)
    }

    @Test
    fun consumed_falls_back_to_computed_sum_and_never_goes_negative() {
        val b = TokenAccounting.breakdown(
            inputTokens = 50,
            cachedInputTokens = 80,
            outputTokens = 10,
        )
        assertEquals(0L, b.freshInputTokens)
        assertEquals(50L, b.promptTokens)
        assertEquals(90L, b.consumedTokens)
        assertEquals(90L, b.billedTokens)
        val empty = TokenAccounting.breakdown(0, 0, 0, 0, 0, 0)
        assertNull(empty.cacheHitRatePercent)
        assertNull(empty.reasoningSharePercent)
    }

    @Test
    fun display_window_prefers_model_window_over_engine_effective_window() {
        assertEquals(1_000_000L, TokenAccounting.displayWindow(950_000L, 1_000_000L))
        assertEquals(950_000L, TokenAccounting.displayWindow(950_000L, null))
        assertEquals(950_000L, TokenAccounting.displayWindow(950_000L, 0L))
        assertNull(TokenAccounting.displayWindow(null, null))
        assertEquals(95, TokenAccounting.engineEffectivePercent(950_000L, 1_000_000L))
    }

    @Test
    fun context_percent_uses_display_window_and_clamps() {
        assertEquals(19, TokenAccounting.contextPercent(190_201L, 1_000_000L))
        assertEquals(0, TokenAccounting.contextPercent(0L, 1_000_000L))
        assertEquals(1, TokenAccounting.contextPercent(1L, 1_000_000L))
        assertEquals(100, TokenAccounting.contextPercent(1_500_000L, 1_000_000L))
        assertNull(TokenAccounting.contextPercent(100L, null))
    }
}
