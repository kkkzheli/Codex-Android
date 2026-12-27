// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.app

import com.kkkzheli.codexandroid.protocol.ThreadView
import com.kkkzheli.codexandroid.protocol.TokenUsage
import com.kkkzheli.codexandroid.protocol.TurnView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TurnMetricsStoreTest {

    @Test
    fun encode_decode_round_trip() {
        val metrics = mapOf(
            "turn1" to TurnMetrics(startedAtMs = 1000L, durationMs = 5000L, inputTokens = 100L, outputTokens = 20L, totalTokens = 120L),
            "turn2" to TurnMetrics(startedAtMs = 2000L),
        )
        assertEquals(metrics, TurnMetricsStore.decode(TurnMetricsStore.encode(metrics)))
        assertEquals(emptyMap<String, TurnMetrics>(), TurnMetricsStore.decode(null))
        assertEquals(emptyMap<String, TurnMetrics>(), TurnMetricsStore.decode("not json"))
    }

    @Test
    fun extract_and_merge_restore_missing_turn_metadata() {
        val live = ThreadView(
            threadId = "t1",
            turns = listOf(
                TurnView(
                    id = "turn1",
                    status = "completed",
                    durationMs = 5000L,
                    startedAtMs = 1000L,
                    tokenUsage = TokenUsage(100, 20, 120),
                ),
            ),
        )
        val saved = TurnMetricsStore.extract(live)
        val reloaded = ThreadView(
            threadId = "t1",
            turns = listOf(TurnView("turn1", "completed"), TurnView("turn2", "completed")),
        )
        val merged = TurnMetricsStore.mergeInto(reloaded, saved)
        val first = merged.turns.first { it.id == "turn1" }
        assertEquals(1000L, first.startedAtMs)
        assertEquals(5000L, first.durationMs)
        assertEquals(TokenUsage(100, 20, 120), first.tokenUsage)
        val second = merged.turns.first { it.id == "turn2" }
        assertNull(second.startedAtMs)
        assertNull(second.tokenUsage)
    }

    @Test
    fun cache_and_reasoning_fields_round_trip_and_merge() {
        val metrics = mapOf(
            "turn1" to TurnMetrics(
                startedAtMs = 1000L,
                durationMs = 5000L,
                inputTokens = 1000L,
                outputTokens = 80L,
                totalTokens = 1080L,
                cachedInputTokens = 900L,
                cacheWriteInputTokens = 50L,
                reasoningOutputTokens = 30L,
            ),
        )
        assertEquals(metrics, TurnMetricsStore.decode(TurnMetricsStore.encode(metrics)))

        val live = ThreadView(
            threadId = "t1",
            turns = listOf(
                TurnView(
                    id = "turn1",
                    status = "completed",
                    tokenUsage = TokenUsage(1000, 80, 1080, cachedInputTokens = 900, cacheWriteInputTokens = 50, reasoningOutputTokens = 30),
                ),
            ),
        )
        val merged = TurnMetricsStore.mergeInto(
            ThreadView("t1", turns = listOf(TurnView("turn1", "completed"))),
            TurnMetricsStore.extract(live),
        )
        assertEquals(live.turns.single().tokenUsage, merged.turns.single().tokenUsage)
    }

    @Test
    fun merge_keeps_live_values_over_saved_ones() {
        val view = ThreadView(
            threadId = "t1",
            turns = listOf(
                TurnView(
                    id = "turn1",
                    status = "inProgress",
                    startedAtMs = 9000L,
                    tokenUsage = TokenUsage(1, 2, 3),
                ),
            ),
        )
        val saved = mapOf("turn1" to TurnMetrics(1000L, 5000L, 100L, 20L, 120L))
        val merged = TurnMetricsStore.mergeInto(view, saved)
        val turn = merged.turns.single()
        assertEquals(9000L, turn.startedAtMs)
        assertEquals(TokenUsage(1, 2, 3), turn.tokenUsage)
        assertEquals(5000L, turn.durationMs)
    }
}
