// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.bridge

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/** Converts Codex Responses API requests/streams to/from OpenAI-compatible Chat Completions. */
object ChatCompletionsBridge {
    fun endpoint(baseUrl: String): String {
        val base = baseUrl.trim().trimEnd('/')
        return if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
    }

    fun buildRequest(request: JsonObject, tools: ToolAliasTable): JsonObject {
        val systemParts = mutableListOf<String>()
        val messages = mutableListOf<JsonObject>()

        fun userContent(content: JsonElement?): JsonElement? {
            val images = mutableListOf<String>()
            val textParts = mutableListOf<String>()
            fun addText(text: String?) {
                if (!text.isNullOrEmpty()) textParts += text
            }
            fun addImage(url: String?, fileId: String?) {
                when {
                    !url.isNullOrBlank() -> images += url
                    !fileId.isNullOrBlank() -> addText("[image file_id: $fileId]")
                }
            }
            when (content) {
                null, is JsonNull -> return null
                is JsonPrimitive -> addText(content.contentOrNull)
                is JsonArray -> content.forEach { element ->
                    when (element) {
                        is JsonPrimitive -> addText(element.contentOrNull)
                        is JsonObject -> when (element.str("type")) {
                            "input_text", "output_text", "text" -> addText(element.str("text"))
                            "input_image", "image_url" -> addImage(element.str("image_url") ?: element.str("url"), element.str("file_id"))
                            else -> addText(element.str("text"))
                        }
                        else -> Unit
                    }
                }
                is JsonObject -> addText(content.str("text") ?: content.str("content"))
            }
            if (images.isEmpty()) return textParts.joinToString("\n").takeIf { it.isNotEmpty() }?.let { JsonPrimitive(it) }
            val parts = buildJsonArray {
                if (textParts.isNotEmpty()) {
                    add(
                        buildJsonObject {
                            put("type", "text")
                            put("text", textParts.joinToString("\n"))
                        },
                    )
                }
                for (url in images) {
                    add(
                        buildJsonObject {
                            put("type", "image_url")
                            put("image_url", buildJsonObject { put("url", url) })
                        },
                    )
                }
            }
            return parts
        }

        fun appendAssistantText(text: String) {
            if (text.isEmpty()) return
            val last = messages.lastOrNull()
            if (last != null && last.str("role") == "assistant") {
                val existing = last["content"]
                val merged = when (existing) {
                    null, is JsonNull -> JsonPrimitive(text)
                    is JsonPrimitive -> JsonPrimitive((existing.contentOrNull.orEmpty() + "\n" + text).trimStart('\n'))
                    else -> JsonPrimitive(text)
                }
                messages[messages.lastIndex] = JsonObject(last.toMutableMap().apply { put("content", merged) })
            } else {
                messages += buildJsonObject {
                    put("role", "assistant")
                    put("content", text)
                }
            }
        }

        fun appendAssistantToolCall(callId: String, wireName: String, arguments: String) {
            val toolCall = buildJsonObject {
                put("id", callId)
                put("type", "function")
                put(
                    "function",
                    buildJsonObject {
                        put("name", wireName)
                        put("arguments", arguments)
                    },
                )
            }
            val last = messages.lastOrNull()
            if (last != null && last.str("role") == "assistant") {
                val existing = (last["tool_calls"] as? JsonArray)?.toMutableList() ?: mutableListOf()
                existing += toolCall
                messages[messages.lastIndex] = JsonObject(last.toMutableMap().apply { put("tool_calls", JsonArray(existing)) })
            } else {
                messages += buildJsonObject {
                    put("role", "assistant")
                    put("tool_calls", buildJsonArray { add(toolCall) })
                }
            }
        }

        val input = request["input"] as? JsonArray ?: JsonArray(emptyList())
        for (element in input) {
            val item = element as? JsonObject ?: continue
            when (item.str("type")) {
                "message" -> {
                    val role = item.str("role")?.lowercase().orEmpty()
                    when (role) {
                        "system", "developer" -> {
                            val text = messageContentText(item["content"])
                            if (text.isNotEmpty()) systemParts += text
                        }
                        "assistant" -> appendAssistantText(messageContentText(item["content"]))
                        "user" -> userContent(item["content"])?.let { content ->
                            messages += buildJsonObject {
                                put("role", "user")
                                put("content", content)
                            }
                        }
                        else -> userContent(item["content"])?.let { content ->
                            messages += buildJsonObject {
                                put("role", "user")
                                put("content", content)
                            }
                        }
                    }
                }
                "function_call" -> {
                    val callId = item.str("call_id")?.takeIf { it.isNotBlank() } ?: newCallId("call")
                    val name = item.str("name").orEmpty()
                    val wire = tools.aliasForHistory(name, item.str("namespace"), custom = false)
                    appendAssistantToolCall(callId, wire, normalizeArgumentsObject(item.str("arguments").orEmpty()))
                }
                "custom_tool_call" -> {
                    val callId = item.str("call_id")?.takeIf { it.isNotBlank() } ?: newCallId("call")
                    val name = item.str("name").orEmpty()
                    val wire = tools.aliasForHistory(name, item.str("namespace"), custom = true)
                    appendAssistantToolCall(callId, wire, wrapCustomArguments(item.str("input").orEmpty()))
                }
                "function_call_output", "custom_tool_call_output" -> {
                    val callId = item.str("call_id")?.takeIf { it.isNotBlank() } ?: continue
                    messages += buildJsonObject {
                        put("role", "tool")
                        put("tool_call_id", callId)
                        put("content", toolOutputText(item["output"]))
                    }
                }
                else -> Unit
            }
        }

        val toolDefs = buildJsonArray {
            for (alias in tools.aliases) {
                add(
                    buildJsonObject {
                        put("type", "function")
                        put(
                            "function",
                            buildJsonObject {
                                put("name", alias.alias)
                                if (alias.description.isNotBlank()) put("description", alias.description)
                                put("parameters", alias.schema)
                            },
                        )
                    },
                )
            }
        }
        val allMessages = buildList {
            val systemText = systemParts.filter { it.isNotBlank() }.joinToString("\n\n")
            if (systemText.isNotEmpty()) {
                add(buildJsonObject { put("role", "system"); put("content", systemText) })
            }
            addAll(messages)
        }

        return buildJsonObject {
            put("model", request.str("model").orEmpty())
            put("stream", true)
            put(
                "messages",
                JsonArray(
                    if (allMessages.isEmpty()) {
                        listOf(buildJsonObject { put("role", "user"); put("content", "Continue.") })
                    } else {
                        allMessages
                    },
                ),
            )
            if (tools.aliases.isNotEmpty()) {
                put("tools", toolDefs)
                when (val raw = request["tool_choice"]) {
                    is JsonPrimitive -> when (val choice = raw.contentOrNull) {
                        null, "", "auto" -> put("tool_choice", "auto")
                        "none" -> put("tool_choice", "none")
                        "required" -> put("tool_choice", "required")
                        else -> put(
                            "tool_choice",
                            buildJsonObject {
                                put("type", "function")
                                put("function", buildJsonObject { put("name", choice) })
                            },
                        )
                    }
                    is JsonObject -> raw.str("name")?.let { name ->
                        put(
                            "tool_choice",
                            buildJsonObject {
                                put("type", "function")
                                put("function", buildJsonObject { put("name", name) })
                            },
                        )
                    }
                    else -> Unit
                }
            }
            val effort = request.obj("reasoning")?.str("effort")?.trim()?.lowercase()
            if (!effort.isNullOrEmpty() && effort != "none") {
                val mapped = when (effort) {
                    "ultra" -> "max"
                    else -> effort
                }
                put("reasoning_effort", mapped)
            }
        }
    }

    fun translator(writer: ResponsesStreamWriter, tools: ToolAliasTable, model: String): Translator =
        Translator(writer, tools, model)

    class Translator(
        private val writer: ResponsesStreamWriter,
        private val tools: ToolAliasTable,
        private val model: String,
    ) {
        private class ToolState(
            val itemId: String,
            var callId: String = "",
            var name: String = "",
            val arguments: StringBuilder = StringBuilder(),
            var added: Boolean = false,
        )

        private val usage = BridgeUsage()
        private val toolStates = linkedMapOf<Int, ToolState>()
        private var responseId: String? = null
        private var created = false
        private var reasoningId: String? = null
        private var reasoningStarted = false
        private val reasoningText = StringBuilder()
        private var reasoningClosed = false
        private var messageId: String? = null
        private var messageStarted = false
        private val messageText = StringBuilder()
        private var messageClosed = false
        private var finished = false
        private var finishReason: String? = null

        private fun ensureCreated(): String {
            val id = responseId ?: ("resp_chat_" + newCallId("r").removePrefix("r_")).also { responseId = it }
            if (!created) {
                created = true
                writer.responseCreated(id)
            }
            return id
        }

        private fun ensureReasoningStarted() {
            if (reasoningStarted) return
            ensureCreated()
            reasoningStarted = true
            val id = "rs_${responseId}_0"
            reasoningId = id
            writer.outputItemAdded(reasoningItem(id, "", ""))
            writer.reasoningSummaryPartAdded()
        }

        private fun ensureMessageStarted() {
            if (messageStarted) return
            ensureCreated()
            messageStarted = true
            val id = "msg_${responseId}_0"
            messageId = id
            writer.outputItemAdded(messageItemEmpty(id))
        }

        private fun ensureToolAdded(state: ToolState) {
            if (state.added || state.name.isBlank()) return
            ensureCreated()
            state.added = true
            writer.outputItemAdded(functionCallItem(state.itemId, state.callId, state.name, null, ""))
        }

        private fun appendReasoning(text: String) {
            if (text.isEmpty()) return
            ensureReasoningStarted()
            reasoningText.append(text)
            writer.reasoningSummaryDelta(text)
        }

        private fun appendText(text: String) {
            if (text.isEmpty()) return
            ensureMessageStarted()
            messageText.append(text)
            writer.outputTextDelta(text)
        }

        fun onFrame(frame: SseReader.Frame) {
            if (finished) return
            val raw = frame.data.trim()
            if (raw == "[DONE]") {
                finalize()
                return
            }
            if (raw.isEmpty()) return
            val obj = runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return
            obj["error"]?.let { error ->
                val message = extractErrorMessage(obj) ?: error.toString()
                writer.failed("Chat Completions API error: $message")
                finished = true
                return
            }
            obj.obj("usage")?.let { applyUsage(it) }
            val choices = obj.arr("choices") ?: return
            val choice = choices.firstOrNull() as? JsonObject ?: return
            choice.str("finish_reason")?.takeIf { it.isNotBlank() && it != "null" }?.let { finishReason = it }
            val delta = choice.obj("delta") ?: choice.obj("message") ?: return
            val reasoning = delta.str("reasoning_content") ?: delta.str("reasoning")
            if (!reasoning.isNullOrEmpty()) appendReasoning(reasoning)
            when (val content = delta["content"]) {
                null, is JsonNull -> Unit
                is JsonPrimitive -> appendText(content.contentOrNull.orEmpty())
                is JsonArray -> content.forEach { part ->
                    when (part) {
                        is JsonPrimitive -> appendText(part.contentOrNull.orEmpty())
                        is JsonObject -> appendText(part.str("text").orEmpty())
                        else -> Unit
                    }
                }
                else -> Unit
            }
            delta.arr("tool_calls")?.forEach { element ->
                val call = element as? JsonObject ?: return@forEach
                val index = call.int("index")?.toInt() ?: 0
                val state = toolStates.getOrPut(index) {
                    ToolState(itemId = "fc_${ensureCreated()}_$index")
                }
                call.str("id")?.takeIf { it.isNotBlank() }?.let { id ->
                    if (state.callId.isBlank()) state.callId = id
                }
                val fn = call.obj("function") ?: call
                fn.str("name")?.takeIf { it.isNotEmpty() }?.let { chunk ->
                    if (state.name.isEmpty()) {
                        state.name = chunk
                    } else if (state.name != chunk && !state.name.endsWith(chunk)) {
                        state.name += chunk
                    }
                }
                fn.str("arguments")?.let { state.arguments.append(it) }
                ensureToolAdded(state)
            }
        }

        private fun finalize() {
            if (finished) return
            finalizeNow()
        }

        private fun finalizeNow() {
            ensureCreated()
            val items = mutableListOf<JsonObject>()
            if (reasoningStarted && !reasoningClosed) {
                val text = reasoningText.toString()
                val id = reasoningId ?: "rs_${responseId}_0"
                writer.reasoningSummaryDone(id, text)
                val item = reasoningItem(id, text)
                writer.outputItemDone(item)
                items += item
                reasoningClosed = true
            }
            if (messageStarted && !messageClosed) {
                val text = messageText.toString()
                val id = messageId ?: "msg_${responseId}_0"
                val item = messageItem(id, text)
                writer.outputItemDone(item)
                items += item
                messageClosed = true
            }
            for ((_, state) in toolStates.toSortedMap()) {
                val callId = state.callId.ifBlank { newCallId("call") }
                val wireName = state.name.ifBlank { "unknown_tool" }
                val raw = state.arguments.toString()
                val arguments = if (isValidJsonObject(raw)) raw else normalizeArgumentsObject(raw)
                ensureToolAdded(state)
                val alias = tools.aliasForWire(wireName)
                val item = aliasFunctionCallItem(state.itemId, callId, alias, wireName, arguments)
                writer.outputItemDone(item)
                items += item
            }
            writer.completed(responseId ?: "resp_chat", usage)
            finished = true
        }

        private fun applyUsage(obj: JsonObject) {
            val prompt = obj.int("prompt_tokens") ?: obj.int("input_tokens") ?: 0L
            val completion = obj.int("completion_tokens") ?: obj.int("output_tokens") ?: 0L
            if (prompt > 0) usage.inputTokens = prompt
            if (completion > 0) usage.outputTokens = completion
            obj.obj("prompt_tokens_details")?.int("cached_tokens")?.let { usage.cachedTokens = it }
            obj.obj("input_tokens_details")?.int("cached_tokens")?.let { usage.cachedTokens = it }
            obj.obj("completion_tokens_details")?.int("reasoning_tokens")?.let { usage.reasoningTokens = it }
            obj.obj("output_tokens_details")?.int("reasoning_tokens")?.let { usage.reasoningTokens = it }
        }

        fun onEof() {
            if (finished) return
            if (!created) {
                writer.failed("Chat Completions stream ended before any response data")
                finished = true
                return
            }
            finalizeNow()
        }
    }
}
