// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import com.kkkzheli.codexandroid.protocol.ChatItem
import com.kkkzheli.codexandroid.protocol.PlanStep
import com.kkkzheli.codexandroid.protocol.ThreadView
import com.kkkzheli.codexandroid.protocol.TokenUsage

sealed interface ChatEntry {
    val key: String

    data class Item(
        override val key: String,
        val item: ChatItem,
        val turnStartedAtMs: Long? = null,
    ) : ChatEntry

    data class Plan(
        override val key: String,
        val steps: List<PlanStep>,
    ) : ChatEntry

    data class TurnStatus(
        override val key: String,
        val turnId: String,
        val status: String,
        val error: String?,
        val durationMs: Long?,
        val startedAtMs: Long? = null,
        val tokenUsage: TokenUsage? = null,
    ) : ChatEntry

    data class Warning(
        override val key: String,
        val message: String,
    ) : ChatEntry

    data class Error(
        override val key: String,
        val message: String,
    ) : ChatEntry
}

/**
 * Desktop Codex places the turn status row ("已完成 ›") above the assistant's output of a turn,
 * after the user bubble(s). A turn that has produced no assistant item yet stays without one.
 */
fun buildChatEntries(view: ThreadView): List<ChatEntry> {
    val entries = mutableListOf<ChatEntry>()
    view.turns.forEach { turn ->
        var statusEmitted = false
        turn.items.forEach { item ->
            if (item is ChatItem.Hidden) return@forEach
            if (item !is ChatItem.UserMessage && !statusEmitted) {
                entries += ChatEntry.TurnStatus(
                    key = "t:${turn.id}",
                    turnId = turn.id,
                    status = turn.status,
                    error = turn.error,
                    durationMs = turn.durationMs,
                    startedAtMs = turn.startedAtMs,
                    tokenUsage = turn.tokenUsage,
                )
                statusEmitted = true
            }
            entries += ChatEntry.Item(
                key = "i:${turn.id}:${item.id}",
                item = item,
                turnStartedAtMs = turn.startedAtMs,
            )
        }
        if (!statusEmitted && turn.status != "inProgress") {
            entries += ChatEntry.TurnStatus(
                key = "t:${turn.id}",
                turnId = turn.id,
                status = turn.status,
                error = turn.error,
                durationMs = turn.durationMs,
                startedAtMs = turn.startedAtMs,
                tokenUsage = turn.tokenUsage,
            )
        }
        if (turn.plan.isNotEmpty()) {
            entries += ChatEntry.Plan(key = "p:${turn.id}", steps = turn.plan)
        }
    }
    view.warnings.forEachIndexed { index, message ->
        entries += ChatEntry.Warning(key = "w:$index:$message", message = message)
    }
    view.lastError?.let { message ->
        entries += ChatEntry.Error(key = "e:$message", message = message)
    }
    return entries
}
