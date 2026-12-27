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
    val inputTokens: Long = 0,
    val cachedInputTokens: Long = 0,
    val outputTokens: Long = 0,
    val reasoningOutputTokens: Long = 0,
    val totalTokens: Long = 0,
    val contextWindow: Long? = null,
    /** Tokens used by the most recent request — this is the current context occupancy. */
    val lastTotalTokens: Long = 0,
    val lastInputTokens: Long = 0,
    val lastCachedInputTokens: Long = 0,
    val lastOutputTokens: Long = 0,
    val lastReasoningOutputTokens: Long = 0,
) {
    /** Current context size: the last request's tokens, falling back to the cumulative total. */
    val contextTokens: Long get() = if (lastTotalTokens > 0) lastTotalTokens else totalTokens
}

data class AccountProfile(
    val displayName: String? = null,
    val email: String? = null,
    val pictureUrl: String? = null,
    val planType: String? = null,
)
