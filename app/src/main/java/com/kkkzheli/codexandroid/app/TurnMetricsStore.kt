// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.app

import com.kkkzheli.codexandroid.protocol.ThreadView
import com.kkkzheli.codexandroid.protocol.TokenUsage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

data class TurnMetrics(
    val startedAtMs: Long? = null,
    val durationMs: Long? = null,
    val inputTokens: Long = 0L,
    val outputTokens: Long = 0L,
    val totalTokens: Long = 0L,
    val cachedInputTokens: Long = 0L,
    val cacheWriteInputTokens: Long = 0L,
    val reasoningOutputTokens: Long = 0L,
)

/** Persists per-turn time and token metrics locally so reopened threads keep showing them. */
object TurnMetricsStore {
    const val MAX_ENTRIES = 800
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(metrics: Map<String, TurnMetrics>): String {
        val root = JsonObject(
            metrics.mapValues { (_, m) ->
                JsonObject(
                    buildMap {
                        m.startedAtMs?.let { put("startedAtMs", JsonPrimitive(it)) }
                        m.durationMs?.let { put("durationMs", JsonPrimitive(it)) }
                        put("inputTokens", JsonPrimitive(m.inputTokens))
                        put("outputTokens", JsonPrimitive(m.outputTokens))
                        put("totalTokens", JsonPrimitive(m.totalTokens))
                        if (m.cachedInputTokens != 0L) put("cachedInputTokens", JsonPrimitive(m.cachedInputTokens))
                        if (m.cacheWriteInputTokens != 0L) put("cacheWriteInputTokens", JsonPrimitive(m.cacheWriteInputTokens))
                        if (m.reasoningOutputTokens != 0L) put("reasoningOutputTokens", JsonPrimitive(m.reasoningOutputTokens))
                    },
                )
            },
        )
        return root.toString()
    }

    fun decode(raw: String?): Map<String, TurnMetrics> {
        if (raw.isNullOrBlank()) return emptyMap()
        val root = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return emptyMap()
        val result = LinkedHashMap<String, TurnMetrics>()
        for ((id, element) in root) {
            val obj = element as? JsonObject ?: continue
            result[id] = TurnMetrics(
                startedAtMs = obj.long("startedAtMs"),
                durationMs = obj.long("durationMs"),
                inputTokens = obj.long("inputTokens") ?: 0L,
                outputTokens = obj.long("outputTokens") ?: 0L,
                totalTokens = obj.long("totalTokens") ?: 0L,
                cachedInputTokens = obj.long("cachedInputTokens") ?: 0L,
                cacheWriteInputTokens = obj.long("cacheWriteInputTokens") ?: 0L,
                reasoningOutputTokens = obj.long("reasoningOutputTokens") ?: 0L,
            )
        }
        return result
    }

    fun extract(view: ThreadView): Map<String, TurnMetrics> {
        val result = LinkedHashMap<String, TurnMetrics>()
        for (turn in view.turns) {
            val usage = turn.tokenUsage
            if (turn.startedAtMs == null && turn.durationMs == null && usage == null) continue
            result[turn.id] = TurnMetrics(
                startedAtMs = turn.startedAtMs,
                durationMs = turn.durationMs,
                inputTokens = usage?.inputTokens ?: 0L,
                outputTokens = usage?.outputTokens ?: 0L,
                totalTokens = usage?.totalTokens ?: 0L,
                cachedInputTokens = usage?.cachedInputTokens ?: 0L,
                cacheWriteInputTokens = usage?.cacheWriteInputTokens ?: 0L,
                reasoningOutputTokens = usage?.reasoningOutputTokens ?: 0L,
            )
        }
        return result
    }

    fun mergeInto(view: ThreadView, saved: Map<String, TurnMetrics>): ThreadView {
        if (saved.isEmpty() || view.turns.isEmpty()) return view
        var changed = false
        val turns = view.turns.map { turn ->
            val stored = saved[turn.id] ?: return@map turn
            val usage = turn.tokenUsage ?: if (stored.totalTokens > 0L) {
                TokenUsage(
                    inputTokens = stored.inputTokens,
                    outputTokens = stored.outputTokens,
                    totalTokens = stored.totalTokens,
                    cachedInputTokens = stored.cachedInputTokens,
                    cacheWriteInputTokens = stored.cacheWriteInputTokens,
                    reasoningOutputTokens = stored.reasoningOutputTokens,
                )
            } else {
                null
            }
            val merged = turn.copy(
                startedAtMs = turn.startedAtMs ?: stored.startedAtMs,
                durationMs = turn.durationMs ?: stored.durationMs,
                tokenUsage = usage,
            )
            if (merged != turn) changed = true
            merged
        }
        return if (changed) view.copy(turns = turns) else view
    }

    private fun JsonObject.long(key: String): Long? =
        (this[key] as? JsonPrimitive)?.longOrNull
}
