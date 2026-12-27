// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.usage

data class QuotaWindow(
    val usedPercent: Int,
    val windowSeconds: Long?,
    val resetsAtEpochSec: Long?,
) {
    val remainingPercent: Int get() = (100 - usedPercent).coerceIn(0, 100)
}

data class QuotaCredits(
    val hasCredits: Boolean,
    val unlimited: Boolean,
    val balance: String?,
)

/** Normalized usage snapshot shared by the ChatGPT (wham/usage) and Codex (account/rateLimits/read) APIs. */
data class UsageSnapshot(
    val planType: String? = null,
    val windows: List<QuotaWindow> = emptyList(),
    val credits: QuotaCredits? = null,
    val limitReached: Boolean = false,
)

data class DailyTokenBucket(val startDate: String, val tokens: Long)

data class TokenUsageSummary(
    val lifetimeTokens: Long? = null,
    val peakDailyTokens: Long? = null,
    val currentStreakDays: Long? = null,
    val longestStreakDays: Long? = null,
    val longestRunningTurnSec: Long? = null,
    val todayTokens: Long? = null,
    val dailyBuckets: List<DailyTokenBucket> = emptyList(),
)

data class ThreadTokenUsage(
    /** Cumulative thread input; includes cache reads and cache writes. */
    val inputTokens: Long = 0,
    /** Cumulative cache-read (cache hit) input tokens. */
    val cachedInputTokens: Long = 0,
    /** Cumulative cache-write (cache creation) input tokens when the engine reports them. */
    val cacheWriteInputTokens: Long = 0,
    /** Cumulative output tokens; includes reasoning tokens. */
    val outputTokens: Long = 0,
    val reasoningOutputTokens: Long = 0,
    val totalTokens: Long = 0,
    /** Effective context window reported by the Codex engine (often 95% of the model maximum). */
    val contextWindow: Long? = null,
    /** Tokens used by the most recent request — this is the current context occupancy. */
    val lastTotalTokens: Long = 0,
    val lastInputTokens: Long = 0,
    val lastCachedInputTokens: Long = 0,
    val lastCacheWriteInputTokens: Long = 0,
    val lastOutputTokens: Long = 0,
    val lastReasoningOutputTokens: Long = 0,
) {
    /** Current context size: the last request's tokens, falling back to the cumulative total. */
    val contextTokens: Long get() = if (lastTotalTokens > 0) lastTotalTokens else totalTokens

    val totalBreakdown: TokenBreakdown
        get() = TokenAccounting.breakdown(
            inputTokens = inputTokens,
            cachedInputTokens = cachedInputTokens,
            cacheWriteInputTokens = cacheWriteInputTokens,
            outputTokens = outputTokens,
            reasoningOutputTokens = reasoningOutputTokens,
            totalTokens = totalTokens,
        )

    val lastBreakdown: TokenBreakdown
        get() = TokenAccounting.breakdown(
            inputTokens = lastInputTokens,
            cachedInputTokens = lastCachedInputTokens,
            cacheWriteInputTokens = lastCacheWriteInputTokens,
            outputTokens = lastOutputTokens,
            reasoningOutputTokens = lastReasoningOutputTokens,
            totalTokens = lastTotalTokens,
        )

    /** Breakdown for the current context window: latest request when available, else cumulative. */
    val contextBreakdown: TokenBreakdown
        get() = if (lastTotalTokens > 0) lastBreakdown else totalBreakdown
}

data class AccountProfile(
    val displayName: String? = null,
    val email: String? = null,
    val pictureUrl: String? = null,
    val planType: String? = null,
)
