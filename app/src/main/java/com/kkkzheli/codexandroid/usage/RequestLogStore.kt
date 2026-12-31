// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.usage

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt

/** One captured model request, for the request log. */
@Serializable
data class RequestLogEntry(
    val id: String,
    val createdAtMs: Long,
    val threadId: String? = null,
    val turnId: String? = null,
    val providerId: String = "",
    val providerName: String = "",
    val model: String = "",
    val reasoningEffort: String? = null,
    /** Raw input tokens (inclusive of cache read and cache write), Codex/OpenAI semantics. */
    val inputTokens: Long = 0L,
    val cachedInputTokens: Long = 0L,
    val cacheWriteInputTokens: Long = 0L,
    val outputTokens: Long = 0L,
    val reasoningOutputTokens: Long = 0L,
    val totalTokens: Long = 0L,
    val durationMs: Long? = null,
    val outputTps: Double? = null,
    val tpsEstimated: Boolean = true,
    val pricingModel: String? = null,
    val pricingTier: String? = null,
    val inputPerMillion: Double? = null,
    val outputPerMillion: Double? = null,
    val cacheReadPerMillion: Double? = null,
    val cacheCreationPerMillion: Double? = null,
    val inputCostUsd: Double = 0.0,
    val outputCostUsd: Double = 0.0,
    val cacheReadCostUsd: Double = 0.0,
    val cacheWriteCostUsd: Double = 0.0,
    val totalCostUsd: Double = 0.0,
    val priced: Boolean = false,
) {
    val breakdown: TokenBreakdown
        get() = TokenAccounting.breakdown(
            inputTokens = inputTokens,
            cachedInputTokens = cachedInputTokens,
            cacheWriteInputTokens = cacheWriteInputTokens,
            outputTokens = outputTokens,
            reasoningOutputTokens = reasoningOutputTokens,
            totalTokens = totalTokens,
        )

    val tier: PeakTier? get() = PeakTier.fromKey(pricingTier)

    val displayModel: String get() = PricingCatalog.cleanModelId(model).ifBlank { "—" }

    val displayProvider: String get() = providerName.ifBlank { providerId }.ifBlank { "—" }
}

object RequestLogBuilder {
    /** Speed estimate thresholds matched to estimated-speed thresholds. */
    const val MIN_OUTPUT_TOKENS_FOR_SPEED = 200L
    const val MIN_DURATION_MS_FOR_SPEED = 1_000L
    const val MAX_PLAUSIBLE_TPS = 10_000.0

    fun estimateTps(outputTokens: Long, durationMs: Long?): Double? {
        if (outputTokens < MIN_OUTPUT_TOKENS_FOR_SPEED) return null
        if (durationMs == null || durationMs < MIN_DURATION_MS_FOR_SPEED) return null
        val tps = outputTokens * 1000.0 / durationMs
        return tps.takeIf { it > 0.0 && it <= MAX_PLAUSIBLE_TPS }
    }

    fun build(
        createdAtMs: Long,
        requestStartedAtMs: Long,
        threadId: String?,
        turnId: String?,
        providerId: String,
        providerName: String,
        model: String,
        reasoningEffort: String?,
        inputTokens: Long,
        cachedInputTokens: Long,
        cacheWriteInputTokens: Long,
        outputTokens: Long,
        reasoningOutputTokens: Long,
        totalTokens: Long,
        durationMs: Long?,
        baseUrl: String?,
    ): RequestLogEntry {
        val breakdown = TokenAccounting.breakdown(
            inputTokens = inputTokens,
            cachedInputTokens = cachedInputTokens,
            cacheWriteInputTokens = cacheWriteInputTokens,
            outputTokens = outputTokens,
            reasoningOutputTokens = reasoningOutputTokens,
            totalTokens = totalTokens,
        )
        val effective = PricingCatalog.effective(model, baseUrl, requestStartedAtMs)
        val cost = effective?.let { PricingCatalog.calculateCost(breakdown, it.price) }
        val cleanModel = PricingCatalog.cleanModelId(model)
        return RequestLogEntry(
            id = "${turnId ?: threadId ?: "req"}-$createdAtMs",
            createdAtMs = createdAtMs,
            threadId = threadId,
            turnId = turnId,
            providerId = providerId,
            providerName = providerName,
            model = cleanModel,
            reasoningEffort = reasoningEffort,
            inputTokens = breakdown.inputTokens,
            cachedInputTokens = breakdown.cacheReadTokens,
            cacheWriteInputTokens = breakdown.cacheWriteTokens,
            outputTokens = breakdown.outputTokens,
            reasoningOutputTokens = breakdown.reasoningOutputTokens,
            totalTokens = breakdown.totalTokens,
            durationMs = durationMs,
            outputTps = estimateTps(breakdown.outputTokens, durationMs),
            tpsEstimated = true,
            pricingModel = effective?.price?.modelId,
            pricingTier = effective?.tier?.storageKey,
            inputPerMillion = effective?.price?.inputPerMillion,
            outputPerMillion = effective?.price?.outputPerMillion,
            cacheReadPerMillion = effective?.price?.cacheReadPerMillion,
            cacheCreationPerMillion = effective?.price?.cacheCreationPerMillion,
            inputCostUsd = cost?.inputCostUsd ?: 0.0,
            outputCostUsd = cost?.outputCostUsd ?: 0.0,
            cacheReadCostUsd = cost?.cacheReadCostUsd ?: 0.0,
            cacheWriteCostUsd = cost?.cacheWriteCostUsd ?: 0.0,
            totalCostUsd = cost?.totalCostUsd ?: 0.0,
            priced = effective != null,
        )
    }
}

data class RequestLogStats(
    val requests: Int,
    val totalCostUsd: Double,
    val realTokens: Long,
    val cacheHitRate: Double?,
    val avgTps: Double?,
    val outputTokens: Long = 0L,
    val generatedMs: Long = 0L,
)

object RequestLogStatsCalculator {
    fun summarize(entries: List<RequestLogEntry>): RequestLogStats {
        if (entries.isEmpty()) return RequestLogStats(0, 0.0, 0L, null, null)
        var cost = 0.0
        var real = 0L
        var cacheRead = 0L
        var cacheable = 0L
        var output = 0L
        var genMs = 0L
        for (entry in entries) {
            val b = entry.breakdown
            cost += entry.totalCostUsd
            real += b.consumedTokens
            cacheRead += b.cacheReadTokens
            cacheable += b.freshInputTokens + b.cacheWriteTokens + b.cacheReadTokens
            if (entry.outputTps != null && entry.durationMs != null && entry.durationMs > 0) {
                output += b.outputTokens
                genMs += entry.durationMs
            }
        }
        return RequestLogStats(
            requests = entries.size,
            totalCostUsd = cost,
            realTokens = real,
            cacheHitRate = if (cacheable > 0) cacheRead.toDouble() / cacheable else null,
            avgTps = if (genMs > 0 && output > 0) output * 1000.0 / genMs else null,
            outputTokens = output,
            generatedMs = genMs,
        )
    }
}

object RequestLogStore {
    const val MAX_ENTRIES = 500
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    fun encode(entries: List<RequestLogEntry>): String = runCatching { json.encodeToString(entries) }.getOrDefault("[]")

    fun decode(raw: String?): List<RequestLogEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<RequestLogEntry>>(raw) }.getOrDefault(emptyList())
    }

    /** Inserts newest-first and caps history at [MAX_ENTRIES]. */
    fun append(existing: List<RequestLogEntry>, entry: RequestLogEntry): List<RequestLogEntry> =
        (listOf(entry) + existing).take(MAX_ENTRIES)
}

fun Double?.percentText(): String =
    if (this == null) "—" else "${(this.coerceIn(0.0, 1.0) * 100.0).roundToInt()}%"
