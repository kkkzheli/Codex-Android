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

/** Converts Codex Responses API requests/streams to/from Anthropic Messages API. */
object AnthropicBridge {
    const val ANTHROPIC_VERSION = "2023-06-01"
    const val DEFAULT_MAX_TOKENS = 32_000

    fun endpoint(baseUrl: String): String {
        val base = baseUrl.trim().trimEnd('/')
        return if (base.endsWith("/v1/messages")) base else if (base.endsWith("/v1")) "$base/messages" else "$base/v1/messages"
    }

    fun buildRequest(request: JsonObject, tools: ToolAliasTable): JsonObject {
        val systemParts = mutableListOf<String>()
        val messages = mutableListOf<Pair<String, MutableList<JsonObject>>>()
        var pendingThinking = mutableListOf<JsonObject>()

        fun addBlocks(role: String, blocks: List<JsonObject>) {
            if (blocks.isEmpty()) return
            val last = messages.lastOrNull()
            if (last != null && last.first == role) {
                last.second += blocks
            } else {
                messages += role to blocks.toMutableList()
            }
        }

        fun flushThinkingWith(vararg trailing: JsonObject): List<JsonObject> {
            val blocks = pendingThinking.toMutableList()
            pendingThinking = mutableListOf()
            blocks += trailing
            return blocks
        }

        fun userContentBlocks(content: JsonElement?): List<JsonObject> {
            val blocks = mutableListOf<JsonObject>()
            fun addText(text: String?) {
                if (!text.isNullOrEmpty()) blocks += buildJsonObject { put("type", "text"); put("text", text) }
            }
            when (content) {
                null, is JsonNull -> Unit
                is JsonPrimitive -> addText(content.contentOrNull ?: "")
                is JsonArray -> content.forEach { element ->
                    when (element) {
                        is JsonPrimitive -> addText(element.contentOrNull)
                        is JsonObject -> when (element.str("type")) {
                            "input_text", "output_text", "text" -> addText(element.str("text"))
                            "input_image", "image_url" -> {
                                val imageBlock = anthropicImageBlock(element.str("image_url") ?: element.str("url"), element.str("file_id"))
                                if (imageBlock != null) blocks += imageBlock
                            }
                            else -> addText(element.str("text"))
                        }
                        else -> Unit
                    }
                }
                is JsonObject -> addText(content.str("text") ?: content.str("content"))
            }
            return blocks
        }

        fun toolResultContent(output: JsonElement?): JsonElement {
            val images = collectImages(output)
            val text = toolOutputText(output)
            if (images.isEmpty()) return JsonPrimitive(text)
            val blocks = buildJsonArray {
                if (text.isNotEmpty()) {
                    add(buildJsonObject { put("type", "text"); put("text", text) })
                }
                for (image in images) {
                    val block = anthropicImageBlock(image.url, image.fileId)
                    if (block != null) add(block)
                }
            }
            return if (blocks.isEmpty()) JsonPrimitive(text) else blocks
        }

        val input = request["input"] as? JsonArray ?: JsonArray(emptyList())
        for (element in input) {
            val item = element as? JsonObject ?: continue
            when (item.str("type")) {
                "message" -> {
                    val role = item.str("role")?.lowercase().orEmpty()
                    when (role) {
                        "system", "developer" -> {
                            pendingThinking = mutableListOf()
                            val text = messageContentText(item["content"])
                            if (text.isNotEmpty()) systemParts += text
                        }
                        "assistant" -> {
                            val textBlocks = userContentBlocks(item["content"]).filter { it.str("type") == "text" }
                            if (textBlocks.isNotEmpty()) {
                                addBlocks("assistant", flushThinkingWith(*textBlocks.toTypedArray()))
                            }
                        }
                        "user" -> {
                            pendingThinking = mutableListOf()
                            addBlocks("user", userContentBlocks(item["content"]))
                        }
                        else -> {
                            pendingThinking = mutableListOf()
                            addBlocks("user", userContentBlocks(item["content"]))
                        }
                    }
                }
                "reasoning" -> {
                    val blocks = AnthropicThinkingCodec.blocksForHistory(item.str("encrypted_content"))
                    if (blocks.isNotEmpty()) pendingThinking += blocks
                }
                "function_call" -> {
                    val callId = item.str("call_id")?.takeIf { it.isNotBlank() } ?: newCallId("toolu")
                    val name = item.str("name").orEmpty()
                    val wire = tools.aliasForHistory(name, item.str("namespace"), custom = false)
                    val inputObj = parseArgumentsObject(normalizeArgumentsObject(item.str("arguments").orEmpty()))
                    val toolUse = buildJsonObject {
                        put("type", "tool_use")
                        put("id", callId)
                        put("name", wire)
                        put("input", inputObj)
                    }
                    addBlocks("assistant", flushThinkingWith(toolUse))
                }
                "custom_tool_call" -> {
                    val callId = item.str("call_id")?.takeIf { it.isNotBlank() } ?: newCallId("toolu")
                    val name = item.str("name").orEmpty()
                    val wire = tools.aliasForHistory(name, item.str("namespace"), custom = true)
                    val inputObj = buildJsonObject { put("input", item.str("input").orEmpty()) }
                    val toolUse = buildJsonObject {
                        put("type", "tool_use")
                        put("id", callId)
                        put("name", wire)
                        put("input", inputObj)
                    }
                    addBlocks("assistant", flushThinkingWith(toolUse))
                }
                "function_call_output", "custom_tool_call_output" -> {
                    pendingThinking = mutableListOf()
                    val callId = item.str("call_id")?.takeIf { it.isNotBlank() } ?: continue
                    val result = buildJsonObject {
                        put("type", "tool_result")
                        put("tool_use_id", callId)
                        put("content", toolResultContent(item["output"]))
                    }
                    addBlocks("user", listOf(result))
                }
                else -> Unit
            }
        }

        // Populate tool definitions only after history conversion so historical calls don't add tools.
        val toolDefs = buildJsonArray {
            for (alias in tools.aliases) {
                add(
                    buildJsonObject {
                        put("name", alias.alias)
                        if (alias.description.isNotBlank()) put("description", alias.description)
                        put("input_schema", alias.schema)
                    },
                )
            }
        }
        val effectiveMessages: List<Pair<String, MutableList<JsonObject>>> =
            if (messages.isEmpty()) listOf("user" to mutableListOf(buildJsonObject { put("type", "text"); put("text", "Continue.") }))
            else messages

        return buildJsonObject {
            put("model", request.str("model").orEmpty())
            put("max_tokens", DEFAULT_MAX_TOKENS)
            put("stream", true)
            val systemText = systemParts.filter { it.isNotBlank() }.joinToString("\n\n")
            if (systemText.isNotEmpty()) put("system", systemText)
            put(
                "messages",
                buildJsonArray {
                    for ((role, blocks) in effectiveMessages) {
                        add(
                            buildJsonObject {
                                put("role", role)
                                put("content", JsonArray(blocks))
                            },
                        )
                    }
                },
            )
            if (tools.aliases.isNotEmpty()) put("tools", toolDefs)
            val parallel = (request["parallel_tool_calls"] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull()
            val choice = when (val raw = request["tool_choice"]) {
                is JsonPrimitive -> raw.contentOrNull
                is JsonObject -> raw.str("name") ?: raw.obj("function")?.str("name")
                else -> null
            }
            when (choice) {
                null, "", "auto" -> if (parallel == false && tools.aliases.isNotEmpty()) {
                    put("tool_choice", buildJsonObject { put("type", "auto"); put("disable_parallel_tool_use", true) })
                }
                "none" -> put("tool_choice", buildJsonObject { put("type", "none") })
                "required" -> if (tools.aliases.isNotEmpty()) {
                    put("tool_choice", buildJsonObject { put("type", "any") })
                }
                else -> if (tools.aliases.isNotEmpty()) {
                    put("tool_choice", buildJsonObject { put("type", "tool"); put("name", choice) })
                }
            }
            val effort = anthropicEffort(request)
            if (effort != null) {
                put("output_config", buildJsonObject { put("effort", effort) })
            }
        }
    }

    fun anthropicEffort(request: JsonObject): String? {
        val requested = request.obj("reasoning")?.str("effort")?.trim()?.lowercase() ?: return null
        return when (requested) {
            "", "none" -> null
            "minimal", "low" -> "low"
            "medium" -> "medium"
            "high" -> "high"
            "xhigh" -> "xhigh"
            "max", "ultra" -> "max"
            else -> requested
        }
    }

    private fun anthropicImageBlock(url: String?, fileId: String?): JsonObject? {
        val imageUrl = url?.trim().orEmpty()
        if (imageUrl.isNotEmpty()) {
            dataUrlParts(imageUrl)?.let { (mime, data) ->
                return buildJsonObject {
                    put("type", "image")
                    put(
                        "source",
                        buildJsonObject {
                            put("type", "base64")
                            put("media_type", mime)
                            put("data", data)
                        },
                    )
                }
            }
            if (isHttpUrl(imageUrl)) {
                return buildJsonObject {
                    put("type", "image")
                    put("source", buildJsonObject { put("type", "url"); put("url", imageUrl) })
                }
            }
        }
        if (!fileId.isNullOrBlank()) {
            return buildJsonObject {
                put("type", "text")
                put("text", "[image file_id: $fileId]")
            }
        }
        return null
    }

    fun translator(writer: ResponsesStreamWriter, tools: ToolAliasTable, model: String): Translator =
        Translator(writer, tools, model)

    class Translator(
        private val writer: ResponsesStreamWriter,
        private val tools: ToolAliasTable,
        private val model: String,
    ) {
        private sealed interface BlockState {
            val id: String
        }

        private class TextState(override val id: String) : BlockState {
            val text = StringBuilder()
        }

        private class ThinkingState(override val id: String) : BlockState {
            val text = StringBuilder()
            val signature = StringBuilder()
        }

        private class ToolState(
            override val id: String,
            val callId: String,
            val wireName: String,
        ) : BlockState {
            val args = StringBuilder()
        }

        private val blocks = mutableMapOf<Int, BlockState>()
        private val outputItems = mutableListOf<JsonObject>()
        private val usage = BridgeUsage()
        private var responseId: String? = null
        private var created = false
        private var finished = false
        private var stopReason: String? = null

        private fun ensureCreated(): String {
            val id = responseId ?: ("resp_bridge_" + newCallId("r").removePrefix("r_")).also { responseId = it }
            if (!created) {
                created = true
                writer.responseCreated(id)
            }
            return id
        }

        fun onFrame(frame: SseReader.Frame) {
            if (finished) return
            val data = runCatching { Json.parseToJsonElement(frame.data) as? JsonObject }.getOrNull() ?: return
            val type = data.str("type") ?: frame.event.orEmpty()
            when (type) {
                "message_start" -> {
                    val message = data.obj("message")
                    if (!created) {
                        message?.str("id")?.takeIf { it.isNotBlank() }?.let { responseId = it }
                    }
                    ensureCreated()
                    message?.obj("usage")?.let { applyUsage(it, initial = true) }
                }
                "content_block_start" -> {
                    ensureCreated()
                    val index = data.int("index")?.toInt() ?: return
                    val block = data.obj("content_block") ?: return
                    when (block.str("type")) {
                        "text" -> {
                            val state = TextState("msg_${responseId}_${index}")
                            blocks[index] = state
                            writer.outputItemAdded(messageItemEmpty(state.id))
                        }
                        "thinking" -> {
                            val state = ThinkingState("rs_${responseId}_${index}")
                            blocks[index] = state
                            writer.outputItemAdded(reasoningItem(state.id, "", ""))
                            writer.reasoningSummaryPartAdded()
                            val seed = block.str("thinking").orEmpty()
                            if (seed.isNotEmpty()) {
                                state.text.append(seed)
                                writer.reasoningSummaryDelta(seed)
                            }
                            block.str("signature")?.let { if (it.isNotEmpty()) state.signature.append(it) }
                        }
                        "redacted_thinking" -> {
                            val dataText = block.str("data").orEmpty()
                            if (dataText.isNotEmpty()) {
                                val id = "rs_${responseId}_${index}"
                                val item = reasoningItem(id, "", AnthropicThinkingCodec.encodeRedacted(dataText))
                                writer.outputItemAdded(reasoningItem(id, "", ""))
                                writer.outputItemDone(item)
                                outputItems += item
                            }
                        }
                        "tool_use" -> {
                            val id = "fc_${responseId}_${index}"
                            val callId = block.str("id")?.takeIf { it.isNotBlank() } ?: newCallId("toolu")
                            val wireName = block.str("name").orEmpty()
                            val state = ToolState(id, callId, wireName)
                            blocks[index] = state
                            val alias = tools.aliasForWire(wireName)
                            val added = if (alias?.custom == true) {
                                customToolCallItem(id, callId, alias.originalName, alias.namespace, "")
                            } else {
                                functionCallItem(id, callId, alias?.originalName ?: wireName, alias?.namespace, "")
                            }
                            writer.outputItemAdded(added)
                        }
                    }
                }
                "content_block_delta" -> {
                    ensureCreated()
                    val index = data.int("index")?.toInt() ?: return
                    val delta = data.obj("delta") ?: return
                    when (delta.str("type")) {
                        "text_delta" -> {
                            val state = blocks[index] as? TextState ?: return
                            val text = delta.str("text").orEmpty()
                            if (text.isNotEmpty()) {
                                state.text.append(text)
                                writer.outputTextDelta(text)
                            }
                        }
                        "thinking_delta" -> {
                            val state = blocks[index] as? ThinkingState ?: return
                            val text = delta.str("thinking").orEmpty()
                            if (text.isNotEmpty()) {
                                state.text.append(text)
                                writer.reasoningSummaryDelta(text)
                            }
                        }
                        "signature_delta" -> {
                            val state = blocks[index] as? ThinkingState ?: return
                            state.signature.append(delta.str("signature").orEmpty())
                        }
                        "input_json_delta" -> {
                            val state = blocks[index] as? ToolState ?: return
                            state.args.append(delta.str("partial_json").orEmpty())
                        }
                    }
                }
                "content_block_stop" -> {
                    val index = data.int("index")?.toInt() ?: return
                    finalizeBlock(index)
                }
                "message_delta" -> {
                    data.obj("delta")?.str("stop_reason")?.let { stopReason = it }
                    data.obj("usage")?.let { applyUsage(it, initial = false) }
                }
                "message_stop" -> {
                    finalizeAllOpen()
                    ensureCreated()
                    writer.completed(responseId ?: "resp_bridge", usage)
                    finished = true
                }
                "error" -> {
                    val error = data.obj("error")
                    val message = error?.str("message") ?: data.str("message") ?: "Anthropic stream error"
                    val kind = error?.str("type")?.takeIf { it.isNotBlank() }
                    writer.failed(if (kind != null) "Anthropic API error ($kind): $message" else "Anthropic API error: $message")
                    finished = true
                }
                "ping" -> if (created) writer.keepAlive()
            }
        }

        private fun finalizeAllOpen() {
            blocks.keys.sorted().forEach { index -> finalizeBlock(index) }
        }

        private fun finalizeBlock(index: Int) {
            when (val state = blocks.remove(index)) {
                is TextState -> {
                    val item = messageItem(state.id, state.text.toString())
                    writer.outputItemDone(item)
                    outputItems += item
                }
                is ThinkingState -> {
                    val text = state.text.toString()
                    val signature = state.signature.toString()
                    if (text.isNotEmpty() || signature.isNotEmpty()) {
                        writer.reasoningSummaryDone(state.id, text)
                        val item = reasoningItem(
                            state.id,
                            text,
                            AnthropicThinkingCodec.encodeThinking(text, signature),
                        )
                        writer.outputItemDone(item)
                        outputItems += item
                    }
                }
                is ToolState -> {
                    val raw = state.args.toString()
                    val arguments = if (isValidJsonObject(raw)) raw else normalizeArgumentsObject(raw)
                    val alias = tools.aliasForWire(state.wireName)
                    val item = aliasFunctionCallItem(state.id, state.callId, alias, state.wireName, arguments)
                    writer.outputItemDone(item)
                    outputItems += item
                }
                null -> Unit
            }
        }

        private fun applyUsage(obj: JsonObject, initial: Boolean) {
            val input = obj.int("input_tokens") ?: 0L
            val cacheRead = obj.int("cache_read_input_tokens") ?: 0L
            val cacheCreation = obj.int("cache_creation_input_tokens") ?: 0L
            if (initial || input > 0) {
                usage.inputTokens = input + cacheRead + cacheCreation
                usage.cachedTokens = cacheRead
                usage.cacheWriteTokens = cacheCreation
            }
            obj.int("output_tokens")?.let { if (it > 0) usage.outputTokens = it }
        }

        fun onEof() {
            if (finished) return
            if (!created) {
                writer.failed("Anthropic stream ended before any response event")
                finished = true
                return
            }
            // Some proxies end the stream right after content without message_stop; finalize gracefully
            // only when we actually received a stop_reason (normal completion).
            if (stopReason != null) {
                finalizeAllOpen()
                writer.completed(responseId ?: "resp_bridge", usage)
            } else {
                writer.failed("Anthropic stream ended unexpectedly before message_stop")
            }
            finished = true
        }
    }
}
