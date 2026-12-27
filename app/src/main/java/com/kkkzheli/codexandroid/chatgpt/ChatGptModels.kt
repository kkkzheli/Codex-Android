// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.chatgpt

import com.kkkzheli.codexandroid.app.L10n

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

data class ChatGptConversation(
    val id: String,
    val title: String,
    val updateTime: String,
    val isStarred: Boolean = false,
    val pinnedTime: String? = null,
)

data class ChatGptMessage(
    val role: String,
    val text: String,
    val thinkingSummary: String? = null,
    val thinkingContent: String? = null,
)

data class ChatGptConversationDetail(
    val id: String,
    val title: String,
    val messages: List<ChatGptMessage>,
    val lastNodeId: String? = null,
)

data class ChatGptModelOption(
    val slug: String,
    val label: String,
)

sealed interface ChatGptStreamEvent {
    data class MessageDelta(
        val text: String,
        val messageId: String?,
        val conversationId: String?,
        val done: Boolean,
    ) : ChatGptStreamEvent

    /** Reasoning models stream `thoughts` content before the visible answer. */
    data class ThinkingDelta(
        val summary: String?,
        val text: String,
        val done: Boolean,
    ) : ChatGptStreamEvent

    /** Trailing recap of a reasoning turn, e.g. "思考了 7s". */
    data class ThinkingRecap(val label: String) : ChatGptStreamEvent

    data class Error(val message: String) : ChatGptStreamEvent
    data object Done : ChatGptStreamEvent
    data object Ignore : ChatGptStreamEvent
}

fun chatGptModelLabel(slug: String): String {
    val s = slug.trim()
    if (s.equals("auto", ignoreCase = true)) return "Auto"
    var t = s
    if (t.startsWith("GPT-", ignoreCase = true)) t = t.substring(4)
    return t.substringBefore('-').ifBlank { s }
}

object ChatGptParsing {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /**
     * Finds generated-image asset pointers (`file-service://...` / `sediment://...`) in a
     * conversation SSE payload or conversation JSON. Accepts only image_asset_pointer parts with
     * generation metadata (or, as a fallback, any part carrying a pointer when [requireGeneration]
     * is false) so user-uploaded attachments are never mistaken for generated results.
     */
    fun findGeneratedImagePointers(raw: String, requireGeneration: Boolean = false): List<String> = runCatching {
        findGeneratedImagePointers(json.parseToJsonElement(raw), requireGeneration)
    }.getOrDefault(emptyList())

    fun findGeneratedImagePointers(element: JsonElement, requireGeneration: Boolean = false): List<String> {
        val found = ArrayList<String>()
        fun visit(node: JsonElement) {
            when (node) {
                is JsonObject -> {
                    val contentType = (node["content_type"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                    if (contentType == "image_asset_pointer") {
                        val pointer = (node["asset_pointer"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                        val generation = (node["metadata"] as? JsonObject)?.get("generation")
                        val hasGeneration = generation != null && generation !is kotlinx.serialization.json.JsonNull
                        if (!pointer.isNullOrBlank() && isImagePointer(pointer) && (!requireGeneration || hasGeneration)) {
                            found.add(pointer)
                        }
                    }
                    node.values.forEach(::visit)
                }
                is JsonArray -> node.forEach(::visit)
                else -> Unit
            }
        }
        visit(element)
        return found.distinct()
    }

    fun isImagePointer(pointer: String): Boolean =
        pointer.startsWith("file-service://") || pointer.startsWith("sediment://")

    fun assetFileId(pointer: String): String? =
        pointer.substringAfter("://", "").substringBefore('?').ifBlank { null }

    private val fallbackModels = listOf(
        ChatGptModelOption("auto", "Auto"),
        ChatGptModelOption("gpt-6", "6"),
    )

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.bool(key: String): Boolean =
        (this[key] as? JsonPrimitive)?.content?.equals("true", ignoreCase = true) == true

    private fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray

    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

    private fun joinStringParts(parts: JsonArray?): String =
        parts.orEmpty().mapNotNull { part ->
            (part as? JsonPrimitive)?.takeIf { it.isString }?.content
        }.joinToString("")

    private fun thoughtsSummary(content: JsonObject): String? =
        content.arr("thoughts")
            ?.mapNotNull { (it as? JsonObject)?.str("summary")?.trim()?.ifBlank { null } }
            ?.distinct()
            ?.joinToString("；")
            ?.ifBlank { null }
            ?: content.str("summary")?.trim()?.ifBlank { null }

    private fun thoughtsText(content: JsonObject): String {
        val parts = content.arr("thoughts").orEmpty().mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val body = o.str("content")?.trim().orEmpty()
            if (body.isNotEmpty()) return@mapNotNull body
            o.arr("chunks").orEmpty().mapNotNull { chunk ->
                when (chunk) {
                    is JsonPrimitive -> chunk.takeIf { it.isString }?.content
                    is JsonObject -> chunk.str("text") ?: chunk.str("content")
                    else -> null
                }
            }.joinToString("").trim().ifBlank { null }
        }
        return parts.joinToString("\n\n")
    }

    fun parseConversations(raw: String): List<ChatGptConversation> = runCatching {
        val root = json.parseToJsonElement(raw).jsonObject
        root.arr("items").orEmpty().mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val id = item.str("id") ?: return@mapNotNull null
            if (item.bool("is_archived")) return@mapNotNull null
            ChatGptConversation(
                id = id,
                title = item.str("title").orEmpty(),
                updateTime = item.str("update_time").orEmpty(),
                isStarred = item.bool("is_starred"),
                pinnedTime = item.str("pinned_time"),
            )
        }
    }.getOrDefault(emptyList())

    fun parseConversationDetail(raw: String): ChatGptConversationDetail {
        val empty = ChatGptConversationDetail("", "", emptyList())
        return runCatching {
            val root = json.parseToJsonElement(raw).jsonObject
            val mapping = root.obj("mapping") ?: return empty
            val chain = ArrayList<JsonObject>()
            val seen = HashSet<String>()
            var nodeId = root.str("current_node")
            while (nodeId != null && seen.add(nodeId)) {
                val node = mapping.obj(nodeId) ?: break
                chain.add(node)
                nodeId = node.str("parent")
            }
            chain.reverse()
            val messages = ArrayList<ChatGptMessage>()
            val pendingSummaries = ArrayList<String>()
            val pendingBody = ArrayList<String>()
            var pendingRecap: String? = null
            for (node in chain) {
                val message = node.obj("message") ?: continue
                val role = message.obj("author")?.str("role") ?: continue
                if (role != "user" && role != "assistant") continue
                val recipient = message.str("recipient")
                if (recipient != null && recipient != "all") continue
                val content = message.obj("content") ?: continue
                val contentType = content.str("content_type").orEmpty()
                if (role == "assistant" && contentType == "thoughts") {
                    thoughtsSummary(content)?.let { pendingSummaries.add(it) }
                    thoughtsText(content).ifBlank { null }?.let { pendingBody.add(it) }
                    continue
                }
                if (role == "assistant" && contentType == "reasoning_recap") {
                    val recap = content.str("content")?.trim()?.ifBlank { null }
                    if (recap != null) pendingRecap = recap
                    continue
                }
                val text = when (contentType) {
                    "text", "multimodal_text" -> joinStringParts(content.arr("parts"))
                    "code", "execution_output" -> {
                        val body = content.str("text") ?: joinStringParts(content.arr("parts"))
                        if (body.isBlank()) "" else "```\n$body\n```"
                    }

                    else -> ""
                }
                if (text.isNotBlank()) {
                    if (role == "assistant") {
                        val summary = pendingRecap
                            ?: pendingSummaries.lastOrNull { it != "思考了" }
                            ?: pendingSummaries.lastOrNull()
                        val body = pendingBody.joinToString("\n\n").ifBlank { null }
                        messages.add(ChatGptMessage(role, text, summary, body))
                    } else {
                        messages.add(ChatGptMessage(role, text))
                    }
                }
                pendingSummaries.clear()
                pendingBody.clear()
                pendingRecap = null
            }
            ChatGptConversationDetail(
                id = root.str("conversation_id").orEmpty(),
                title = root.str("title").orEmpty(),
                messages = messages,
                lastNodeId = root.str("current_node"),
            )
        }.getOrDefault(empty)
    }

    /**
     * Live model catalog from `GET /backend-api/models`: Auto first, then every selectable
     * category the account can use (names come straight from the server so renames and new
     * models appear without an app update).
     */
    fun parseModels(raw: String): List<ChatGptModelOption> = runCatching {
        val root = json.parseToJsonElement(raw).jsonObject
        val categories = root.arr("categories").orEmpty().mapNotNull { it as? JsonObject }
        val result = ArrayList<ChatGptModelOption>()
        val seen = HashSet<String>()
        result.add(ChatGptModelOption("auto", "Auto"))
        seen.add("auto")
        val ordered = categories.filter { it.str("category") != "auto" }
            .sortedBy { category ->
                when {
                    category.str("human_category_short_name").orEmpty().contains("Instant", ignoreCase = true) -> 0
                    category.str("human_category_short_name").orEmpty().contains("Thinking", ignoreCase = true) -> 1
                    else -> 2
                }
            }
        for (category in ordered) {
            val slug = category.str("default_model")?.trim().orEmpty()
            if (slug.isEmpty() || !seen.add(slug)) continue
            val label = category.str("human_category_short_name")?.trim()?.takeIf { it.isNotEmpty() }
                ?: chatGptModelLabel(slug)
            result.add(ChatGptModelOption(slug, label))
        }
        if (result.size < 2) result.add(ChatGptModelOption("gpt-6", "6"))
        result
    }.getOrDefault(fallbackModels)

    fun parseSsePayload(payload: String): ChatGptStreamEvent {
        val p = payload.trim()
        if (p == "[DONE]") return ChatGptStreamEvent.Done
        val root = runCatching { json.parseToJsonElement(p).jsonObject }.getOrNull()
            ?: return ChatGptStreamEvent.Ignore
        val message = root.obj("message")
        if (message == null) {
            root.str("detail")?.let { return ChatGptStreamEvent.Error(it) }
            root.obj("error")?.let { err ->
                return ChatGptStreamEvent.Error(err.str("message") ?: L10n.t("ChatGPT 请求失败", "ChatGPT 請求失敗", "ChatGPT request failed"))
            }
            (root["error"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.let {
                return ChatGptStreamEvent.Error(it)
            }
            return ChatGptStreamEvent.Ignore
        }
        val role = message.obj("author")?.str("role") ?: return ChatGptStreamEvent.Ignore
        if (role != "assistant") return ChatGptStreamEvent.Ignore
        val recipient = message.str("recipient")
        if (recipient != null && recipient != "all") return ChatGptStreamEvent.Ignore
        val content = message.obj("content") ?: return ChatGptStreamEvent.Ignore
        val contentType = content.str("content_type").orEmpty()
        if (contentType == "thoughts") {
            val summary = thoughtsSummary(content)
            val text = thoughtsText(content)
            if (summary == null && text.isBlank()) return ChatGptStreamEvent.Ignore
            return ChatGptStreamEvent.ThinkingDelta(summary, text, message.str("status") == "finished_successfully")
        }
        if (contentType == "reasoning_recap") {
            val label = content.str("content")?.trim().orEmpty()
            if (label.isEmpty()) return ChatGptStreamEvent.Ignore
            return ChatGptStreamEvent.ThinkingRecap(label)
        }
        if (contentType != "text" && contentType != "multimodal_text") return ChatGptStreamEvent.Ignore
        val text = joinStringParts(content.arr("parts"))
        val done = message.str("status") == "finished_successfully"
        if (text.isEmpty() && !done) return ChatGptStreamEvent.Ignore
        return ChatGptStreamEvent.MessageDelta(
            text = text,
            messageId = message.str("id"),
            conversationId = root.str("conversation_id"),
            done = done,
        )
    }

    /** Parses server-sent-event lines (`data:` fields, blank-line separated, `:` comments). */
    fun parseSseLines(lines: Sequence<String>): List<ChatGptStreamEvent> {
        val events = ArrayList<ChatGptStreamEvent>()
        val data = StringBuilder()
        var hasData = false
        fun flush() {
            if (!hasData) return
            val event = parseSsePayload(data.toString().trim())
            if (event != ChatGptStreamEvent.Ignore) events.add(event)
            data.setLength(0)
            hasData = false
        }
        for (line in lines) {
            when {
                line.isEmpty() -> flush()
                line.startsWith(":") -> Unit
                line.startsWith("data:") -> {
                    if (hasData) data.append('\n')
                    data.append(line.removePrefix("data:").removePrefix(" "))
                    hasData = true
                }

                else -> Unit
            }
        }
        flush()
        return events
    }
}
