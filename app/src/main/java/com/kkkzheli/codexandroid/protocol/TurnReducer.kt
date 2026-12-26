// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.protocol

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

data class TurnProgress(
    val items: Map<String, String> = emptyMap(),
    val deltaText: String = "",
    val completed: Boolean = false,
    val status: String? = null,
    val error: String? = null,
    val warnings: List<String> = emptyList(),
)

object TurnReducer {
    fun reduce(state: TurnProgress, msg: JsonObject): TurnProgress {
        val method = msg.string("method") ?: return state
        val params = msg["params"] as? JsonObject ?: return state
        return when (method) {
            "item/agentMessage/delta" -> {
                val delta = params.string("delta") ?: return state
                state.copy(deltaText = state.deltaText + delta)
            }

            "item/completed" -> {
                val item = params["item"] as? JsonObject ?: return state
                if (item.string("type") != "agentMessage") return state
                val id = item.string("id") ?: return state
                val text = item.string("text") ?: ""
                state.copy(items = state.items + (id to text))
            }

            "error" -> {
                val message = (params["error"] as? JsonObject)?.string("message")
                    ?: params.string("message")
                    ?: return state
                val willRetry = (params["willRetry"] as? JsonPrimitive)?.content == "true"
                if (willRetry) {
                    state.copy(warnings = state.warnings + message)
                } else {
                    state.copy(error = message)
                }
            }

            "warning" -> {
                val message = params.string("message") ?: return state
                state.copy(warnings = state.warnings + message)
            }

            "turn/completed" -> {
                val turn = params["turn"] as? JsonObject ?: return state
                val status = turn.string("status")
                val error = (turn["error"] as? JsonObject)?.string("message")
                state.copy(completed = true, status = status, error = error ?: state.error)
            }

            else -> state
        }
    }

    fun finalText(state: TurnProgress): String =
        if (state.items.isNotEmpty()) state.items.values.joinToString("") else state.deltaText
}
