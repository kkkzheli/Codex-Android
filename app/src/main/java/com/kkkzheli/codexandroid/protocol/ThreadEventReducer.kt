// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.protocol

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

object ThreadEventReducer {

    fun seedFromThread(threadJson: JsonObject): ThreadView {
        val threadId = threadJson.string("id") ?: ""
        val turns = (threadJson["turns"] as? JsonArray).orEmpty().mapNotNull { element ->
            (element as? JsonObject)?.let(::parseTurn)
        }
        val active = turns.lastOrNull { it.status == "inProgress" }?.id
        return ThreadView(threadId = threadId, turns = turns, activeTurnId = active)
    }

    fun parseTurn(turnJson: JsonObject): TurnView {
        val items = (turnJson["items"] as? JsonArray).orEmpty().mapNotNull { element ->
            (element as? JsonObject)?.let(::parseItem)
        }
        val error = (turnJson["error"] as? JsonObject)?.string("message")
        return TurnView(
            id = turnJson.string("id") ?: "",
            status = turnJson.string("status") ?: "",
            error = error,
            items = items,
            durationMs = turnJson.long("durationMs"),
        )
    }

    fun parseItem(itemJson: JsonObject): ChatItem {
        val id = itemJson.string("id") ?: ""
        val type = itemJson.string("type")
        return when (type) {
            "userMessage" -> {
                val text = (itemJson["content"] as? JsonArray).orEmpty()
                    .mapNotNull { element ->
                        val obj = element as? JsonObject ?: return@mapNotNull null
                        if (obj.string("type") != "text") return@mapNotNull null
                        obj.string("text")
                    }
                    .joinToString("\n")
                ChatItem.UserMessage(id, text)
            }

            "agentMessage" -> ChatItem.AgentMessage(id, itemJson.string("text") ?: "")

            "reasoning" -> ChatItem.Reasoning(
                id = id,
                summary = textList(itemJson["summary"]),
                content = textList(itemJson["content"]),
            )

            "plan" -> ChatItem.Plan(id, itemJson.string("text") ?: "")

            "commandExecution" -> ChatItem.CommandExecution(
                id = id,
                command = itemJson.string("command") ?: "",
                cwd = itemJson.string("cwd"),
                status = itemJson.string("status") ?: "",
                exitCode = itemJson.int("exitCode"),
                output = itemJson.string("aggregatedOutput") ?: "",
                durationMs = itemJson.long("durationMs"),
            )

            "fileChange" -> ChatItem.FileChange(
                id = id,
                changes = (itemJson["changes"] as? JsonArray).orEmpty().mapNotNull { element ->
                    val obj = element as? JsonObject ?: return@mapNotNull null
                    val path = obj.string("path") ?: return@mapNotNull null
                    val kind = (obj["kind"] as? JsonObject)?.string("type") ?: ""
                    FileChangeEntry(path, kind, obj.string("diff") ?: "")
                },
                status = itemJson.string("status") ?: "",
            )

            else -> ChatItem.Unknown(id, type ?: "")
        }
    }

    fun apply(view: ThreadView, msg: JsonObject): ThreadView {
        val method = msg.string("method") ?: return view
        val params = msg["params"] as? JsonObject ?: return view
        val threadId = params.string("threadId")
        if (threadId != null && threadId != view.threadId) return view

        return when (method) {
            "turn/started" -> {
                val turnObj = params["turn"] as? JsonObject ?: return view
                val turn = parseTurn(turnObj)
                view.copy(turns = upsertStartedTurn(view.turns, turn), activeTurnId = turn.id)
            }

            "item/started" -> {
                val turnId = params.string("turnId") ?: return view
                val itemObj = params["item"] as? JsonObject ?: return view
                val item = parseItem(itemObj)
                updateTurn(view, turnId) { turn ->
                    if (turn.items.any { it.id == item.id }) turn
                    else turn.copy(items = turn.items + item)
                }
            }

            "item/completed" -> {
                val turnId = params.string("turnId") ?: return view
                val itemObj = params["item"] as? JsonObject ?: return view
                val item = parseItem(itemObj)
                updateTurn(view, turnId) { turn -> turn.copy(items = upsertItem(turn.items, item)) }
            }

            "item/agentMessage/delta" -> {
                val turnId = params.string("turnId") ?: return view
                val itemId = params.string("itemId") ?: return view
                val delta = params.string("delta") ?: return view
                updateItem(view, turnId, itemId, { ChatItem.AgentMessage(itemId, "") }) { item ->
                    if (item is ChatItem.AgentMessage) item.copy(text = item.text + delta, streaming = true)
                    else item
                }
            }

            "item/reasoning/summaryPartAdded" -> {
                val turnId = params.string("turnId") ?: return view
                val itemId = params.string("itemId") ?: return view
                val index = params.int("summaryIndex") ?: return view
                updateItem(view, turnId, itemId, { ChatItem.Reasoning(itemId, streaming = true) }) { item ->
                    if (item is ChatItem.Reasoning) {
                        item.copy(summary = ensureSize(item.summary, index + 1), streaming = true)
                    } else {
                        item
                    }
                }
            }

            "item/reasoning/summaryTextDelta" -> {
                val turnId = params.string("turnId") ?: return view
                val itemId = params.string("itemId") ?: return view
                val index = params.int("summaryIndex") ?: return view
                val delta = params.string("delta") ?: return view
                updateItem(view, turnId, itemId, { ChatItem.Reasoning(itemId, streaming = true) }) { item ->
                    if (item is ChatItem.Reasoning) {
                        item.copy(summary = appendAt(item.summary, index, delta), streaming = true)
                    } else {
                        item
                    }
                }
            }

            "item/reasoning/textDelta" -> {
                val turnId = params.string("turnId") ?: return view
                val itemId = params.string("itemId") ?: return view
                val index = params.int("contentIndex") ?: return view
                val delta = params.string("delta") ?: return view
                updateItem(view, turnId, itemId, { ChatItem.Reasoning(itemId, streaming = true) }) { item ->
                    if (item is ChatItem.Reasoning) {
                        item.copy(content = appendAt(item.content, index, delta), streaming = true)
                    } else {
                        item
                    }
                }
            }

            "item/commandExecution/outputDelta" -> {
                val turnId = params.string("turnId") ?: return view
                val itemId = params.string("itemId") ?: return view
                val delta = params.string("delta") ?: return view
                updateItem(view, turnId, itemId, { ChatItem.CommandExecution(itemId, "", null, "inProgress") }) { item ->
                    if (item is ChatItem.CommandExecution) item.copy(output = item.output + delta) else item
                }
            }

            "item/fileChange/outputDelta" -> {
                val turnId = params.string("turnId") ?: return view
                val itemId = params.string("itemId") ?: return view
                val delta = params.string("delta") ?: return view
                updateItem(view, turnId, itemId, { ChatItem.FileChange(itemId, emptyList(), "inProgress") }) { item ->
                    if (item is ChatItem.FileChange) item.copy(output = item.output + delta) else item
                }
            }

            "item/plan/delta" -> {
                val turnId = params.string("turnId") ?: return view
                val itemId = params.string("itemId") ?: return view
                val delta = params.string("delta") ?: return view
                updateItem(view, turnId, itemId, { ChatItem.Plan(itemId, "") }) { item ->
                    if (item is ChatItem.Plan) item.copy(text = item.text + delta) else item
                }
            }

            "turn/plan/updated" -> {
                val turnId = params.string("turnId") ?: return view
                val plan = (params["plan"] as? JsonArray).orEmpty().mapNotNull { element ->
                    val obj = element as? JsonObject ?: return@mapNotNull null
                    PlanStep(obj.string("step") ?: "", obj.string("status") ?: "")
                }
                updateTurn(view, turnId) { turn -> turn.copy(plan = plan) }
            }

            "turn/completed" -> {
                val turnObj = params["turn"] as? JsonObject ?: return view
                val completed = parseTurn(turnObj)
                val turns = upsertCompletedTurn(view.turns, completed)
                val active = if (view.activeTurnId == completed.id) null else view.activeTurnId
                view.copy(turns = turns, activeTurnId = active)
            }

            "error" -> {
                val message = (params["error"] as? JsonObject)?.string("message") ?: return view
                if (params.bool("willRetry") == true) {
                    view.copy(warnings = view.warnings + message)
                } else {
                    view.copy(lastError = message)
                }
            }

            "warning" -> {
                val message = params.string("message") ?: return view
                view.copy(warnings = view.warnings + message)
            }

            "thread/tokenUsage/updated" -> {
                val total = ((params["tokenUsage"] as? JsonObject)?.get("total")) as? JsonObject ?: return view
                view.copy(
                    tokenUsage = TokenUsage(
                        inputTokens = total.long("inputTokens") ?: 0L,
                        outputTokens = total.long("outputTokens") ?: 0L,
                        totalTokens = total.long("totalTokens") ?: 0L,
                    ),
                )
            }

            else -> view
        }
    }

    private fun updateTurn(view: ThreadView, turnId: String, transform: (TurnView) -> TurnView): ThreadView {
        val index = view.turns.indexOfFirst { it.id == turnId }
        val updatedTurns = if (index < 0) {
            view.turns + transform(TurnView(turnId, "inProgress"))
        } else {
            view.turns.toMutableList().also { it[index] = transform(it[index]) }
        }
        return view.copy(turns = updatedTurns)
    }

    private fun updateItem(
        view: ThreadView,
        turnId: String,
        itemId: String,
        create: () -> ChatItem,
        transform: (ChatItem) -> ChatItem,
    ): ThreadView = updateTurn(view, turnId) { turn ->
        val existing = turn.items.firstOrNull { it.id == itemId }
        val updated = transform(existing ?: create())
        turn.copy(items = upsertItem(turn.items, updated))
    }

    private fun upsertStartedTurn(turns: List<TurnView>, started: TurnView): List<TurnView> {
        val index = turns.indexOfFirst { it.id == started.id }
        if (index < 0) return turns + started
        return turns.toMutableList().also { list ->
            val existing = list[index]
            list[index] = existing.copy(
                status = started.status,
                items = mergeItems(existing.items, started.items),
            )
        }
    }

    private fun upsertCompletedTurn(turns: List<TurnView>, completed: TurnView): List<TurnView> {
        val index = turns.indexOfFirst { it.id == completed.id }
        if (index < 0) return turns + completed
        return turns.toMutableList().also { list ->
            val existing = list[index]
            list[index] = existing.copy(
                status = completed.status,
                error = completed.error,
                durationMs = completed.durationMs ?: existing.durationMs,
                items = mergeItems(existing.items, completed.items),
            )
        }
    }

    // turn/started and turn/completed may carry only a subset of the turn's items,
    // so incoming items update their existing entries and never drop the rest.
    private fun mergeItems(existing: List<ChatItem>, incoming: List<ChatItem>): List<ChatItem> {
        if (incoming.isEmpty()) return existing
        var merged = existing
        incoming.forEach { item -> merged = upsertItem(merged, item) }
        return merged
    }

    private fun upsertItem(items: List<ChatItem>, item: ChatItem): List<ChatItem> {
        val index = items.indexOfFirst { it.id == item.id }
        if (index < 0) return items + item
        return items.toMutableList().also { it[index] = item }
    }

    private fun ensureSize(list: List<String>, size: Int): List<String> =
        if (list.size >= size) list else list + List(size - list.size) { "" }

    private fun appendAt(list: List<String>, index: Int, delta: String): List<String> {
        val padded = ensureSize(list, index + 1)
        return padded.toMutableList().also { it[index] = it[index] + delta }
    }

    private fun textList(element: JsonElement?): List<String> =
        (element as? JsonArray).orEmpty().mapNotNull { item ->
            when (item) {
                is JsonObject -> item.string("text")
                is JsonPrimitive -> item.contentOrNull
                else -> null
            }
        }
}
