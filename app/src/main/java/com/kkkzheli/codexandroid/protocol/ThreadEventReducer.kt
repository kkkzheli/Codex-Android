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
            startedAtMs = epochMillis(
                turnJson.long("startedAtMs") ?: turnJson.long("createdAtMs") ?: turnJson.long("createdAt"),
            ),
        )
    }

    private fun epochMillis(value: Long?): Long? {
        if (value == null || value <= 0L) return null
        // Thread summaries use epoch seconds; turn/item timing fields use epoch millis.
        return if (value in 1_000_000_000L..9_999_999_999L) value * 1000L else value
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
                startedAtMs = epochMillis(itemJson.long("startedAtMs") ?: itemJson.long("createdAtMs")),
                durationMs = itemJson.long("durationMs")?.takeIf { it >= 0L },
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

            "mcpToolCall" -> {
                val resultObj = itemJson["result"] as? JsonObject
                val appContext = itemJson["appContext"] as? JsonObject
                val meta = resultObj?.get("_meta") as? JsonObject
                val authFailure = ((meta?.get("_codex_apps") as? JsonObject)?.get("connector_auth_failure")) as? JsonObject
                val structured = resultObj?.get("structuredContent") as? JsonObject
                ChatItem.McpToolCall(
                    id = id,
                    server = itemJson.string("server") ?: "",
                    tool = itemJson.string("tool") ?: "",
                    status = itemJson.string("status") ?: "",
                    arguments = prettyJson(itemJson["arguments"]),
                    resultText = mcpResultText(resultObj),
                    error = (itemJson["error"] as? JsonObject)?.string("message")
                        ?: (itemJson["error"] as? JsonPrimitive)?.contentOrNull
                        ?: authFailure?.string("message")
                        ?: structured?.string("error"),
                    durationMs = itemJson.long("durationMs"),
                    appName = appContext?.string("appName"),
                    actionName = appContext?.string("actionName"),
                    reauthUrl = authFailure?.string("install_url")?.takeIf { url ->
                        url.startsWith("https://chatgpt.com/") || url.startsWith("https://www.chatgpt.com/")
                    },
                )
            }

            "dynamicToolCall" -> ChatItem.DynamicToolCall(
                id = id,
                tool = itemJson.string("tool") ?: "",
                namespace = itemJson.string("namespace"),
                status = itemJson.string("status") ?: "",
                success = itemJson.bool("success"),
                output = collectText(itemJson["contentItems"])?.ifBlank { null },
                durationMs = itemJson.long("durationMs"),
            )

            "webSearch" -> {
                val action = itemJson["action"] as? JsonObject
                val results = (itemJson["results"] as? JsonArray).orEmpty().mapNotNull { element ->
                    when (element) {
                        is JsonObject -> {
                            val title = element.string("title")
                            val url = element.string("url")
                            when {
                                title != null && url != null -> "$title\n$url"
                                url != null -> url
                                title != null -> title
                                else -> collectText(element)?.ifBlank { null } ?: prettyJson(element).ifBlank { null }
                            }
                        }
                        is JsonPrimitive -> element.contentOrNull
                        else -> null
                    }
                }
                ChatItem.WebSearch(
                    id = id,
                    query = itemJson.string("query") ?: action?.string("query") ?: "",
                    actionType = action?.string("type") ?: "search",
                    url = action?.string("url"),
                    results = results,
                )
            }

            "imageView" -> ChatItem.ImageView(id, itemJson.string("path") ?: "")

            "imageGeneration" -> {
                val failure = (itemJson["failure"] as? JsonObject)?.let { f ->
                    val kind = f.string("type") ?: ""
                    val limit = f.string("limitId")
                    if (limit != null) "$kind: $limit" else kind
                }
                ChatItem.ImageGeneration(
                    id = id,
                    status = itemJson.string("status") ?: "",
                    revisedPrompt = itemJson.string("revisedPrompt"),
                    savedPath = itemJson.string("savedPath"),
                    failure = failure,
                    inlineResult = itemJson.string("result")?.takeIf { it.isNotBlank() },
                )
            }

            "contextCompaction" -> ChatItem.ContextCompaction(id, completed = true)

            "enteredReviewMode" -> ChatItem.ReviewMode(id, entered = true, review = itemJson.string("review") ?: "")
            "exitedReviewMode" -> ChatItem.ReviewMode(id, entered = false, review = itemJson.string("review") ?: "")

            "collabAgentToolCall" -> ChatItem.CollabAgentCall(
                id = id,
                tool = itemJson.string("tool") ?: "",
                status = itemJson.string("status") ?: "",
                prompt = itemJson.string("prompt"),
                agentCount = (itemJson["receiverThreadIds"] as? JsonArray)?.size ?: 0,
                model = itemJson.string("model"),
            )

            "subAgentActivity", "sleep", "hookPrompt", "functionCallOutput" -> ChatItem.Hidden(id, type ?: "")

            else -> ChatItem.Unknown(id, type ?: "")
        }
    }

    fun apply(view: ThreadView, msg: JsonObject, nowMs: Long = System.currentTimeMillis()): ThreadView {
        val method = msg.string("method") ?: return view
        val params = msg["params"] as? JsonObject ?: return view
        val threadId = params.string("threadId")
        if (threadId != null && threadId != view.threadId) return view

        return when (method) {
            "turn/started" -> {
                val turnObj = params["turn"] as? JsonObject ?: return view
                val parsed = parseTurn(turnObj)
                val turn = if (parsed.startedAtMs == null) parsed.copy(startedAtMs = nowMs) else parsed
                view.copy(turns = upsertStartedTurn(view.turns, turn), activeTurnId = turn.id)
            }

            "item/started" -> {
                val turnId = params.string("turnId") ?: return view
                val itemObj = params["item"] as? JsonObject ?: return view
                val parsed = parseItem(itemObj)
                // A contextCompaction item is only "started" here; it must show progress, not the
                // final "compacted" state, until item/completed (or the compaction turn ends).
                val startedAt = epochMillis(params.long("startedAtMs"))
                val item = when {
                    parsed is ChatItem.ContextCompaction -> parsed.copy(completed = false, failed = false)
                    parsed is ChatItem.Reasoning -> parsed.copy(
                        startedAtMs = parsed.startedAtMs ?: startedAt ?: nowMs,
                        streaming = true,
                    )
                    else -> parsed
                }
                updateTurn(view, turnId) { turn ->
                    val existing = turn.items.firstOrNull { it.id == item.id }
                    when {
                        existing == null -> turn.copy(items = turn.items + item)
                        existing is ChatItem.Reasoning && item is ChatItem.Reasoning &&
                            existing.startedAtMs == null && item.startedAtMs != null ->
                            turn.copy(items = upsertItem(turn.items, existing.copy(startedAtMs = item.startedAtMs)))
                        else -> turn
                    }
                }
            }

            "item/completed" -> {
                val turnId = params.string("turnId") ?: return view
                val itemObj = params["item"] as? JsonObject ?: return view
                val parsed = parseItem(itemObj)
                val item = if (parsed is ChatItem.ContextCompaction) parsed.copy(completed = true, failed = false) else parsed
                val completedAt = epochMillis(params.long("completedAtMs")) ?: nowMs
                updateTurn(view, turnId) { turn ->
                    val previous = turn.items.firstOrNull { it.id == item.id }
                    val merged = if (item is ChatItem.Reasoning && previous is ChatItem.Reasoning) {
                        val summary = item.summary.ifEmpty { previous.summary }
                        val content = item.content.ifEmpty { previous.content }
                        val startedAt = item.startedAtMs ?: previous.startedAtMs
                        val duration = item.durationMs ?: previous.durationMs
                            ?: startedAt?.let { (completedAt - it).coerceAtLeast(0L) }
                        if (summary !== item.summary || content !== item.content ||
                            startedAt != item.startedAtMs || duration != item.durationMs
                        ) {
                            item.copy(
                                summary = summary,
                                content = content,
                                startedAtMs = startedAt,
                                durationMs = duration,
                            )
                        } else {
                            item
                        }
                    } else {
                        item
                    }
                    turn.copy(items = upsertItem(turn.items, merged))
                }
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
                updateItem(view, turnId, itemId, { ChatItem.Reasoning(itemId, streaming = true, startedAtMs = nowMs) }) { item ->
                    if (item is ChatItem.Reasoning) {
                        item.copy(
                            summary = ensureSize(item.summary, index + 1),
                            streaming = true,
                            startedAtMs = item.startedAtMs ?: nowMs,
                        )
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
                updateItem(view, turnId, itemId, { ChatItem.Reasoning(itemId, streaming = true, startedAtMs = nowMs) }) { item ->
                    if (item is ChatItem.Reasoning) {
                        item.copy(
                            summary = appendAt(item.summary, index, delta),
                            streaming = true,
                            startedAtMs = item.startedAtMs ?: nowMs,
                        )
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
                updateItem(view, turnId, itemId, { ChatItem.Reasoning(itemId, streaming = true, startedAtMs = nowMs) }) { item ->
                    if (item is ChatItem.Reasoning) {
                        item.copy(
                            content = appendAt(item.content, index, delta),
                            streaming = true,
                            startedAtMs = item.startedAtMs ?: nowMs,
                        )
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
                val parsed = parseTurn(turnObj)
                val failed = parsed.status == "failed" || parsed.status == "interrupted" || parsed.error != null
                val completed = parsed.copy(
                    items = parsed.items.map { item ->
                        if (item is ChatItem.ContextCompaction) item.copy(completed = true, failed = failed || item.failed) else item
                    },
                )
                val turns = upsertCompletedTurn(view.turns, completed)
                val active = if (view.activeTurnId == completed.id) null else view.activeTurnId
                view.copy(turns = turns, activeTurnId = active)
            }

            "item/mcpToolCall/progress" -> {
                val turnId = params.string("turnId") ?: return view
                val itemId = params.string("itemId") ?: return view
                val text = params.string("message") ?: return view
                updateItem(
                    view,
                    turnId,
                    itemId,
                    { ChatItem.McpToolCall(itemId, "", "", "inProgress") },
                ) { item ->
                    if (item is ChatItem.McpToolCall) item.copy(progress = item.progress + text) else item
                }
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
                val tokenUsage = params["tokenUsage"] as? JsonObject ?: return view
                val last = (tokenUsage["last"] as? JsonObject) ?: (tokenUsage["total"] as? JsonObject) ?: return view
                val lastUsage = parseTokenUsage(last)
                val totalObj = tokenUsage["total"] as? JsonObject ?: return view.copy(tokenUsage = lastUsage)
                val cumulative = parseTokenUsage(totalObj)
                var updated = view.copy(tokenUsage = lastUsage, cumulativeTokens = cumulative)
                val turnId = params.string("turnId") ?: return updated
                // The app-server reports a thread-wide cumulative total; each turn's consumption
                // is the delta from the cumulative total recorded before that turn's first request.
                // When the thread was loaded without a seeded baseline, derive it from the first
                // event by subtracting that request's own usage (works for non-first turns too).
                val baseline = view.turnTokenBaselines[turnId]
                    ?: view.cumulativeTokens
                    ?: if (view.turns.firstOrNull()?.id == turnId) {
                        TokenUsage(0L, 0L, 0L)
                    } else {
                        cumulative - lastUsage
                    }
                val delta = cumulative - baseline
                if (!view.turnTokenBaselines.containsKey(turnId)) {
                    updated = updated.copy(turnTokenBaselines = view.turnTokenBaselines + (turnId to baseline))
                }
                updateTurn(updated, turnId) { it.copy(tokenUsage = delta) }
            }

            else -> view
        }
    }

    /** Marks any in-progress contextCompaction items as completed (used by thread/compacted). */
    fun markCompactionsCompleted(view: ThreadView): ThreadView {
        var changed = false
        val turns = view.turns.map { turn ->
            var turnChanged = false
            val items = turn.items.map { item ->
                if (item is ChatItem.ContextCompaction && !item.completed) {
                    turnChanged = true
                    item.copy(completed = true, failed = item.failed)
                } else {
                    item
                }
            }
            if (turnChanged) {
                changed = true
                turn.copy(items = items)
            } else {
                turn
            }
        }
        return if (changed) view.copy(turns = turns) else view
    }

    private fun parseTokenUsage(obj: JsonObject): TokenUsage = TokenUsage(
        inputTokens = obj.longAny("inputTokens", "input_tokens") ?: 0L,
        outputTokens = obj.longAny("outputTokens", "output_tokens") ?: 0L,
        totalTokens = obj.longAny("totalTokens", "total_tokens") ?: 0L,
        cachedInputTokens = obj.longAny("cachedInputTokens", "cached_input_tokens") ?: 0L,
        cacheWriteInputTokens = obj.longAny(
            "cacheWriteInputTokens",
            "cacheCreationInputTokens",
            "cache_write_input_tokens",
        ) ?: 0L,
        reasoningOutputTokens = obj.longAny("reasoningOutputTokens", "reasoning_output_tokens") ?: 0L,
    )

    private operator fun TokenUsage.minus(other: TokenUsage): TokenUsage = TokenUsage(
        inputTokens = (inputTokens - other.inputTokens).coerceAtLeast(0L),
        outputTokens = (outputTokens - other.outputTokens).coerceAtLeast(0L),
        totalTokens = (totalTokens - other.totalTokens).coerceAtLeast(0L),
        cachedInputTokens = (cachedInputTokens - other.cachedInputTokens).coerceAtLeast(0L),
        cacheWriteInputTokens = (cacheWriteInputTokens - other.cacheWriteInputTokens).coerceAtLeast(0L),
        reasoningOutputTokens = (reasoningOutputTokens - other.reasoningOutputTokens).coerceAtLeast(0L),
    )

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
                startedAtMs = started.startedAtMs ?: existing.startedAtMs,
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
                startedAtMs = completed.startedAtMs ?: existing.startedAtMs,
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

    private fun mcpResultText(result: JsonObject?): String? {
        if (result == null) return null
        val texts = (result["content"] as? JsonArray).orEmpty().mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            when (obj.string("type")) {
                "text" -> obj.string("text")
                "image", "audio", "resource_link" -> {
                    val mime = obj.string("mimeType") ?: obj.string("uri") ?: ""
                    "[$mime]"
                }

                "resource" -> (obj["resource"] as? JsonObject)?.let { r ->
                    r.string("text") ?: r.string("uri")
                }

                else -> collectText(obj)
            }
        }.filterNotNull().filter { it.isNotBlank() }
        if (texts.isNotEmpty()) return texts.joinToString("\n\n")
        val structured = result["structuredContent"]
        if (structured != null && structured !is kotlinx.serialization.json.JsonNull) return prettyJson(structured).ifBlank { null }
        return null
    }

    private fun prettyJson(element: JsonElement?): String {
        if (element == null || element is kotlinx.serialization.json.JsonNull) return ""
        val raw = when (element) {
            is JsonPrimitive -> if (element.isString) element.content else element.content
            else -> runCatching { prettyJsonPrinter.encodeToString(JsonElement.serializer(), element) }.getOrNull() ?: element.toString()
        }
        return if (raw.length > MAX_JSON_CHARS) raw.take(MAX_JSON_CHARS) + "…" else raw
    }

    private fun collectText(element: JsonElement?): String? {
        if (element == null || element is kotlinx.serialization.json.JsonNull) return null
        return when (element) {
            is JsonPrimitive -> element.contentOrNull
            is JsonArray -> element.mapNotNull { collectText(it) }.filter { it.isNotBlank() }.joinToString("\n").ifBlank { null }
            is JsonObject -> {
                val direct = element.string("text") ?: element.string("output") ?: element.string("message")
                when {
                    direct != null -> direct
                    element.string("imageUrl") != null -> "[" + element.string("imageUrl") + "]"
                    element.string("audioUrl") != null -> "[" + element.string("audioUrl") + "]"
                    else -> prettyJson(element).ifBlank { null }
                }
            }
        }
    }

    private const val MAX_JSON_CHARS = 8000
    private val prettyJsonPrinter = kotlinx.serialization.json.Json { prettyPrint = true }

    private fun textList(element: JsonElement?): List<String> =
        (element as? JsonArray).orEmpty().mapNotNull { item ->
            when (item) {
                is JsonObject -> item.string("text")
                is JsonPrimitive -> item.contentOrNull
                else -> null
            }
        }
}
