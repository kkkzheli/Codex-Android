// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.usage

import com.kkkzheli.codexandroid.protocol.TokenUsage
import kotlin.math.roundToInt

/**
 * Provider-neutral token breakdown modeled on Codex/OpenAI Responses accounting:
 * - inputTokens is inclusive: fresh input + cache read + cache write;
 * - outputTokens includes reasoning tokens, so reasoning is a subset and never added twice;
 * - totalTokens is the reported input + output sum (falling back to the computed sum).
 */
data class TokenBreakdown(
    val inputTokens: Long,
    val cachedInputTokens: Long,
    val cacheWriteInputTokens: Long,
    val outputTokens: Long,
    val reasoningOutputTokens: Long,
    val totalTokens: Long,
) {
    /** Input tokens sent to the model without a cache hit. */
    val freshInputTokens: Long
        get() = (inputTokens - cachedInputTokens - cacheWriteInputTokens).coerceAtLeast(0L)

    /** Cache read (cache hit) tokens; billed at a large discount by most providers. */
    val cacheReadTokens: Long get() = cachedInputTokens.coerceAtLeast(0L)

    /** Cache creation / write tokens; billed at a premium or a separate rate by some providers. */
    val cacheWriteTokens: Long get() = cacheWriteInputTokens.coerceAtLeast(0L)

    /** Prompt tokens forming the cache hit-rate denominator (input is inclusive of cache fields). */
    val promptTokens: Long get() = inputTokens.coerceAtLeast(0L)

    /** Reasoning tokens are part of output billing; this is the non-reasoning remainder. */
    val nonReasoningOutputTokens: Long get() = (outputTokens - reasoningOutputTokens).coerceAtLeast(0L)

    /** Everything the provider meters: fresh + cache read + cache write + output (incl. reasoning). */
    val consumedTokens: Long
        get() = freshInputTokens + cacheReadTokens + cacheWriteTokens + outputTokens.coerceAtLeast(0L)

    /** Display total: reported total when present, otherwise the computed consumed sum. */
    val billedTokens: Long get() = if (totalTokens > 0L) totalTokens else consumedTokens

    /** Cache hit share of prompt tokens, 0-100; null when there is no prompt usage to measure. */
    val cacheHitRatePercent: Int?
        get() {
            val prompt = promptTokens
            if (prompt <= 0L) return null
            return ((cacheReadTokens * 100.0) / prompt).roundToInt().coerceIn(0, 100)
        }

    val reasoningSharePercent: Int?
        get() {
            val output = outputTokens.coerceAtLeast(0L)
            if (output <= 0L) return null
            return ((reasoningOutputTokens.coerceAtLeast(0L) * 100.0) / output).roundToInt().coerceIn(0, 100)
        }
}

object TokenAccounting {
    fun breakdown(
        inputTokens: Long,
        cachedInputTokens: Long = 0L,
        cacheWriteInputTokens: Long = 0L,
        outputTokens: Long = 0L,
        reasoningOutputTokens: Long = 0L,
        totalTokens: Long = 0L,
    ): TokenBreakdown = TokenBreakdown(
        inputTokens = inputTokens.coerceAtLeast(0L),
        cachedInputTokens = cachedInputTokens.coerceAtLeast(0L),
        cacheWriteInputTokens = cacheWriteInputTokens.coerceAtLeast(0L),
        outputTokens = outputTokens.coerceAtLeast(0L),
        reasoningOutputTokens = reasoningOutputTokens.coerceAtLeast(0L),
        totalTokens = totalTokens.coerceAtLeast(0L),
    )

    /**
     * The engine reports an effective working window (typically 95% of the model maximum) while
     * the provider's configured model window is the real maximum. Prefer the model window for
     * display so a 1M-context model is not shown as "950K".
     */
    fun displayWindow(engineWindow: Long?, modelWindow: Long?): Long? =
        modelWindow?.takeIf { it > 0L } ?: engineWindow?.takeIf { it > 0L }

    fun contextPercent(contextTokens: Long, window: Long?, floorAtOne: Boolean = true): Int? {
        if (window == null || window <= 0L) return null
        if (contextTokens <= 0L) return 0
        val percent = ((contextTokens * 100.0) / window).roundToInt()
        val low = if (floorAtOne) 1 else 0
        return percent.coerceIn(low, 100)
    }

    /** Engine window as a percentage of the raw model window, e.g. 950000 / 1000000 -> 95. */
    fun engineEffectivePercent(engineWindow: Long?, modelWindow: Long?): Int? {
        if (engineWindow == null || engineWindow <= 0L) return null
        if (modelWindow == null || modelWindow <= 0L) return null
        return ((engineWindow * 100.0) / modelWindow).roundToInt()
    }
}

fun TokenUsage.toBreakdown(): TokenBreakdown = TokenAccounting.breakdown(
    inputTokens = inputTokens,
    cachedInputTokens = cachedInputTokens,
    cacheWriteInputTokens = cacheWriteInputTokens,
    outputTokens = outputTokens,
    reasoningOutputTokens = reasoningOutputTokens,
    totalTokens = totalTokens,
)
