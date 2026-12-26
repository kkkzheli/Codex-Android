// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.bridge

import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.util.Base64
import java.util.UUID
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

internal fun JsonObject.str(key: String): String? {
    val value = this[key] as? JsonPrimitive ?: return null
    if (value is JsonNull) return null
    return value.contentOrNull
}

internal fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

internal fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray

internal fun JsonObject.int(key: String): Long? = str(key)?.toLongOrNull()

internal fun JsonPrimitive.stringOrNull(): String? = if (this is JsonNull) null else contentOrNull

internal fun newCallId(prefix: String = "call"): String =
    "${prefix}_" + UUID.randomUUID().toString().replace("-", "").take(24)

internal fun normalizeNamespace(namespace: String?): String? {
    val clean = namespace?.trim().orEmpty()
    return clean.takeIf { it.isNotEmpty() && it != "functions" }
}

/**
 * Maps Codex tool definitions (function/custom/namespaced) onto flat, provider-safe wire names
 * and maps model tool calls back to Codex function_call / custom_tool_call items.
 */
class ToolAliasTable(tools: JsonArray? = null) {
    data class Alias(
        val alias: String,
        val originalName: String,
        val namespace: String?,
        val custom: Boolean,
        val description: String,
        val schema: JsonObject,
    )

    private val mutableAliases = mutableListOf<Alias>()
    private val used = mutableSetOf<String>()
    private val byAlias = mutableMapOf<String, Alias>()

    val aliases: List<Alias> get() = mutableAliases

    init {
        tools?.forEach { element ->
            val obj = element as? JsonObject ?: return@forEach
            when (obj.str("type")) {
                "function" -> registerFunction(obj, null)
                "custom" -> registerCustom(obj, null)
                "namespace" -> {
                    val ns = normalizeNamespace(obj.str("name")) ?: return@forEach
                    obj.arr("tools")?.forEach { nested ->
                        val tool = nested as? JsonObject ?: return@forEach
                        when (tool.str("type")) {
                            "function" -> registerFunction(tool, ns)
                            "custom" -> registerCustom(tool, ns)
                        }
                    }
                }
            }
        }
    }

    private fun registerFunction(obj: JsonObject, namespace: String?) {
        val name = obj.str("name")?.trim().orEmpty()
        if (name.isEmpty()) return
        val alias = allocateAlias(name, namespace)
        val schema = normalizeSchema(obj["parameters"] as? JsonObject)
        val entry = Alias(
            alias = alias,
            originalName = name,
            namespace = namespace,
            custom = false,
            description = obj.str("description").orEmpty(),
            schema = schema,
        )
        mutableAliases += entry
        byAlias[alias] = entry
    }

    private fun registerCustom(obj: JsonObject, namespace: String?) {
        val name = obj.str("name")?.trim().orEmpty()
        if (name.isEmpty()) return
        val alias = allocateAlias(name, namespace)
        val schema = buildJsonObject {
            put("type", "object")
            put(
                "properties",
                buildJsonObject {
                    put(
                        "input",
                        buildJsonObject {
                            put("type", "string")
                            put("description", "Raw freeform input for the \"$name\" tool.")
                        },
                    )
                },
            )
            put("required", buildJsonArray { add(JsonPrimitive("input")) })
        }
        val entry = Alias(
            alias = alias,
            originalName = name,
            namespace = namespace,
            custom = true,
            description = obj.str("description").orEmpty(),
            schema = schema,
        )
        mutableAliases += entry
        byAlias[alias] = entry
    }

    private fun allocateAlias(name: String, namespace: String?): String {
        val raw = if (namespace != null) "${namespace}__$name" else name
        val sanitized = raw.map { ch ->
            if (ch.isLetterOrDigit() && ch.code < 128 || ch == '_' || ch == '-') ch else '_'
        }.joinToString("").trim('_').ifEmpty { "tool" }
        var base = if (sanitized.length > 56) {
            sanitized.take(47) + "_" + Integer.toHexString(sanitized.hashCode())
        } else {
            sanitized
        }
        if (base.isEmpty()) base = "tool"
        var candidate = base
        var counter = 2
        while (!used.add(candidate)) {
            val suffix = "_$counter"
            candidate = base.take(64 - suffix.length) + suffix
            counter++
        }
        return candidate
    }

    fun aliasForHistory(name: String, namespace: String?, custom: Boolean): String {
        val ns = normalizeNamespace(namespace)
        val match = mutableAliases.firstOrNull {
            it.originalName == name && it.namespace == ns && it.custom == custom
        } ?: mutableAliases.firstOrNull { it.originalName == name && it.custom == custom }
            ?: mutableAliases.firstOrNull { it.originalName == name }
        if (match != null) return match.alias
        val raw = if (ns != null) "${ns}__$name" else name
        return raw.map { ch ->
            if (ch.isLetterOrDigit() && ch.code < 128 || ch == '_' || ch == '-') ch else '_'
        }.joinToString("").trim('_').ifEmpty { "tool" }.take(64)
    }

    fun aliasForWire(wireName: String): Alias? = byAlias[wireName]

    private fun normalizeSchema(input: JsonObject?): JsonObject {
        if (input == null) {
            return buildJsonObject {
                put("type", "object")
                put("properties", JsonObject(emptyMap()))
            }
        }
        val result = linkedMapOf<String, JsonElement>()
        input.forEach { (key, value) -> result[key] = value }
        if (result["type"] == null) result["type"] = JsonPrimitive("object")
        if (result["properties"] == null && (result["type"] as? JsonPrimitive)?.contentOrNull == "object") {
            result["properties"] = JsonObject(emptyMap())
        }
        return JsonObject(result)
    }
}

class SseReader(private val input: InputStream) {
    data class Frame(val event: String?, val data: String)

    private val reader = BufferedReader(InputStreamReader(input, Charsets.UTF_8))

    fun next(): Frame? {
        var event: String? = null
        val data = StringBuilder()
        while (true) {
            val line = reader.readLine() ?: return if (data.isNotEmpty()) Frame(event, data.toString()) else null
            when {
                line.isEmpty() -> {
                    if (data.isNotEmpty()) return Frame(event, data.toString())
                    event = null
                }
                line.startsWith(":") -> Unit
                line.startsWith("event:") -> event = line.removePrefix("event:").trim()
                line.startsWith("data:") -> {
                    if (data.isNotEmpty()) data.append('\n')
                    data.append(line.removePrefix("data:").removePrefix(" "))
                }
            }
        }
    }
}

data class BridgeUsage(
    var inputTokens: Long = 0L,
    var outputTokens: Long = 0L,
    var cachedTokens: Long = 0L,
    var cacheWriteTokens: Long = 0L,
    var reasoningTokens: Long = 0L,
)

/** Emits the subset of OpenAI Responses SSE events that Codex 0.180 consumes. */
class ResponsesStreamWriter(private val out: OutputStream) {
    private var closed = false

    fun event(payload: JsonObject) {
        if (closed) return
        val type = payload.str("type").orEmpty()
        val bytes = buildString {
            append("event: ").append(type).append('\n')
            append("data: ").append(payload.toString()).append("\n\n")
        }.toByteArray(Charsets.UTF_8)
        out.write(bytes)
        out.flush()
    }

    fun responseCreated(id: String) {
        event(
            buildJsonObject {
                put("type", "response.created")
                put("response", buildJsonObject { put("id", id) })
            },
        )
    }

    fun keepAlive() {
        if (closed) return
        val bytes = "event: response.in_progress\ndata: {\"type\":\"response.in_progress\"}\n\n".toByteArray(Charsets.UTF_8)
        out.write(bytes)
        out.flush()
    }

    fun outputItemAdded(item: JsonObject) {
        event(
            buildJsonObject {
                put("type", "response.output_item.added")
                put("item", item)
            },
        )
    }

    fun outputItemDone(item: JsonObject) {
        event(
            buildJsonObject {
                put("type", "response.output_item.done")
                put("item", item)
            },
        )
    }

    fun outputTextDelta(delta: String) {
        event(
            buildJsonObject {
                put("type", "response.output_text.delta")
                put("delta", delta)
            },
        )
    }

    fun reasoningSummaryPartAdded() {
        event(
            buildJsonObject {
                put("type", "response.reasoning_summary_part.added")
                put("summary_index", 0)
            },
        )
    }

    fun reasoningSummaryDelta(delta: String) {
        event(
            buildJsonObject {
                put("type", "response.reasoning_summary_text.delta")
                put("summary_index", 0)
                put("delta", delta)
            },
        )
    }

    fun reasoningSummaryDone(itemId: String, text: String) {
        event(
            buildJsonObject {
                put("type", "response.reasoning_summary_text.done")
                put("item_id", itemId)
                put("summary_index", 0)
                put("text", text)
            },
        )
    }

    fun completed(responseId: String, usage: BridgeUsage) {
        val usageJson = buildJsonObject {
            put("input_tokens", usage.inputTokens)
            put(
                "input_tokens_details",
                buildJsonObject {
                    put("cached_tokens", usage.cachedTokens)
                    put("cache_write_tokens", usage.cacheWriteTokens)
                },
            )
            put("output_tokens", usage.outputTokens)
            put(
                "output_tokens_details",
                buildJsonObject { put("reasoning_tokens", usage.reasoningTokens) },
            )
            put("total_tokens", usage.inputTokens + usage.outputTokens)
        }
        event(
            buildJsonObject {
                put("type", "response.completed")
                put(
                    "response",
                    buildJsonObject {
                        put("id", responseId)
                        put("usage", usageJson)
                    },
                )
            },
        )
        closed = true
    }

    fun failed(message: String) {
        if (closed) return
        event(
            buildJsonObject {
                put("type", "response.failed")
                put(
                    "response",
                    buildJsonObject {
                        put("id", "resp_failed_" + UUID.randomUUID().toString().take(8))
                        put(
                            "error",
                            buildJsonObject {
                                put("type", "server_error")
                                put("code", "bridge_error")
                                put("message", message)
                            },
                        )
                    },
                )
            },
        )
        closed = true
    }
}

internal fun messageItem(id: String, text: String): JsonObject = buildJsonObject {
    put("id", id)
    put("type", "message")
    put("role", "assistant")
    put(
        "content",
        buildJsonArray {
            add(
                buildJsonObject {
                    put("type", "output_text")
                    put("text", text)
                },
            )
        },
    )
}

internal fun messageItemEmpty(id: String): JsonObject = buildJsonObject {
    put("id", id)
    put("type", "message")
    put("role", "assistant")
    put("content", JsonArray(emptyList()))
}

internal fun reasoningItem(
    id: String,
    summary: String,
    encryptedContent: String? = null,
    content: String? = null,
): JsonObject = buildJsonObject {
    put("id", id)
    put("type", "reasoning")
    put(
        "summary",
        buildJsonArray {
            if (summary.isNotEmpty()) {
                add(
                    buildJsonObject {
                        put("type", "summary_text")
                        put("text", summary)
                    },
                )
            }
        },
    )
    if (!content.isNullOrEmpty()) {
        put(
            "content",
            buildJsonArray {
                add(
                    buildJsonObject {
                        put("type", "reasoning_text")
                        put("text", content)
                    },
                )
            },
        )
    }
    put("encrypted_content", encryptedContent ?: "")
}

internal fun functionCallItem(
    id: String,
    callId: String,
    name: String,
    namespace: String?,
    arguments: String,
): JsonObject = buildJsonObject {
    put("id", id)
    put("type", "function_call")
    put("status", "completed")
    put("name", name)
    if (!namespace.isNullOrBlank()) put("namespace", namespace)
    put("arguments", arguments)
    put("call_id", callId)
}

internal fun customToolCallItem(
    id: String,
    callId: String,
    name: String,
    namespace: String?,
    input: String,
): JsonObject = buildJsonObject {
    put("id", id)
    put("type", "custom_tool_call")
    put("status", "completed")
    put("call_id", callId)
    put("name", name)
    if (!namespace.isNullOrBlank()) put("namespace", namespace)
    put("input", input)
}

internal fun aliasFunctionCallItem(id: String, callId: String, alias: ToolAliasTable.Alias?, wireName: String, arguments: String): JsonObject =
    if (alias != null) {
        if (alias.custom) {
            customToolCallItem(id, callId, alias.originalName, alias.namespace, extractCustomInput(arguments))
        } else {
            functionCallItem(id, callId, alias.originalName, alias.namespace, arguments)
        }
    } else {
        functionCallItem(id, callId, wireName, null, arguments)
    }

internal fun extractCustomInput(argumentsJson: String): String {
    if (argumentsJson.isBlank()) return ""
    val parsed = runCatching { Json.parseToJsonElement(argumentsJson) }.getOrNull()
    if (parsed is JsonObject) {
        val input = parsed["input"] as? JsonPrimitive
        if (input != null && input !is JsonNull) return input.contentOrNull ?: ""
    }
    if (parsed is JsonPrimitive && parsed !is JsonNull) return parsed.contentOrNull ?: argumentsJson
    return argumentsJson
}

internal fun extractErrorMessage(root: JsonElement?): String? {
    fun fromObject(obj: JsonObject): String? {
        val error = obj["error"]
        if (error is JsonObject) {
            error.str("message")?.takeIf { it.isNotBlank() }?.let { return it }
            error.str("type")?.takeIf { it.isNotBlank() }?.let { return it }
            error.toString().takeIf { it != "{}" }?.let { return it }
        }
        if (error is JsonPrimitive && error !is JsonNull) {
            error.contentOrNull?.takeIf { it.isNotBlank() }?.let { return it }
        }
        obj.str("message")?.takeIf { it.isNotBlank() }?.let { return it }
        obj.str("detail")?.takeIf { it.isNotBlank() }?.let { return it }
        return null
    }
    return when (root) {
        is JsonObject -> fromObject(root)
        is JsonArray -> root.firstNotNullOfOrNull { element -> (element as? JsonObject)?.let(::fromObject) }
        is JsonPrimitive -> root.contentOrNull?.takeIf { it.isNotBlank() }
        else -> null
    }
}

internal fun isValidJsonObject(text: String): Boolean =
    runCatching { Json.parseToJsonElement(text) is JsonObject }.getOrDefault(false)

internal fun normalizeArgumentsObject(text: String): String {
    if (text.isBlank()) return "{}"
    val parsed = runCatching { Json.parseToJsonElement(text) }.getOrNull()
    if (parsed is JsonObject) return text
    if (parsed is JsonPrimitive && parsed !is JsonNull) {
        val content = parsed.contentOrNull ?: ""
        if (isValidJsonObject(content)) return content
    }
    return buildJsonObject { put("input", text) }.toString()
}

internal fun wrapCustomArguments(rawInput: String): String =
    buildJsonObject { put("input", rawInput) }.toString()

internal fun parseArgumentsObject(text: String): JsonObject {
    val parsed = runCatching { Json.parseToJsonElement(text) }.getOrNull()
    return parsed as? JsonObject ?: JsonObject(emptyMap())
}

internal fun messageContentText(content: JsonElement?): String = when (content) {
    null, is JsonNull -> ""
    is JsonPrimitive -> content.contentOrNull ?: ""
    is JsonArray -> content.mapNotNull { element ->
        val obj = element as? JsonObject ?: return@mapNotNull null
        when (obj.str("type")) {
            "input_text", "output_text", "text", "summary_text", "reasoning_text" -> obj.str("text")
            else -> obj.str("text")
        }
    }.joinToString("\n")
    is JsonObject -> content.str("text") ?: content.str("content") ?: messageContentText(content["parts"])
}

internal fun toolOutputText(output: JsonElement?): String = when (output) {
    null, is JsonNull -> ""
    is JsonPrimitive -> output.contentOrNull ?: output.toString()
    is JsonArray -> output.mapNotNull { element ->
        when (element) {
            is JsonPrimitive -> element.contentOrNull
            is JsonObject -> when (element.str("type")) {
                "input_image", "image_url" -> "[image omitted]"
                else -> element.str("text") ?: element.str("content") ?: element.toString()
            }
            else -> element.toString()
        }
    }.joinToString("\n")
    is JsonObject -> output.str("body") ?: output.str("content") ?: output.str("text") ?: output.toString()
}

data class ImagePart(val url: String?, val fileId: String?)

/** Extracts image references from Codex content items and tool outputs. */
internal fun collectImages(content: JsonElement?): List<ImagePart> {
    val result = mutableListOf<ImagePart>()
    fun visit(element: JsonElement?) {
        when (element) {
            is JsonArray -> element.forEach(::visit)
            is JsonObject -> {
                when (element.str("type")) {
                    "input_image", "image_url" -> {
                        val url = element.str("image_url") ?: element.str("url")
                        val fileId = element.str("file_id")
                        if (!url.isNullOrBlank() || !fileId.isNullOrBlank()) result += ImagePart(url, fileId)
                    }
                    "image" -> {
                        val source = element.obj("source")
                        if (source?.str("type") == "base64") {
                            result += ImagePart("data:${source.str("media_type") ?: "image/png"};base64,${source.str("data").orEmpty()}", null)
                        } else if (source?.str("type") == "url") {
                            result += ImagePart(source.str("url"), null)
                        }
                    }
                }
            }
            else -> Unit
        }
    }
    visit(content)
    return result
}

internal fun dataUrlParts(url: String): Pair<String, String>? {
    if (!url.startsWith("data:")) return null
    val comma = url.indexOf(',')
    if (comma < 0) return null
    val header = url.substring(5, comma)
    if (!header.contains(";base64")) return null
    val mime = header.substringBefore(';').ifBlank { "image/png" }
    return mime to url.substring(comma + 1)
}

internal fun isHttpUrl(url: String?): Boolean =
    url != null && (url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true))

/** Anthropic thinking blocks survive Codex history round-trips inside reasoning.encrypted_content. */
object AnthropicThinkingCodec {
    private const val VERSION = 1

    fun encodeThinking(thinking: String, signature: String): String {
        val payload = buildJsonObject {
            put("v", VERSION)
            put("kind", "thinking")
            put("thinking", thinking)
            put("signature", signature)
        }
        return Base64.getEncoder().encodeToString(payload.toString().toByteArray(Charsets.UTF_8))
    }

    fun encodeRedacted(data: String): String {
        val payload = buildJsonObject {
            put("v", VERSION)
            put("kind", "redacted_thinking")
            put("data", data)
        }
        return Base64.getEncoder().encodeToString(payload.toString().toByteArray(Charsets.UTF_8))
    }

    fun decode(encrypted: String?): JsonObject? {
        if (encrypted.isNullOrBlank()) return null
        return runCatching {
            val bytes = Base64.getDecoder().decode(encrypted.trim())
            Json.parseToJsonElement(String(bytes, Charsets.UTF_8)) as? JsonObject
        }.getOrNull()
    }

    fun blocksForHistory(encrypted: String?): List<JsonObject> {
        val payload = decode(encrypted) ?: return emptyList()
        if ((payload["v"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() != VERSION) return emptyList()
        return when (payload.str("kind")) {
            "thinking" -> {
                val signature = payload.str("signature").orEmpty()
                if (signature.isBlank()) return emptyList()
                listOf(
                    buildJsonObject {
                        put("type", "thinking")
                        put("thinking", payload.str("thinking").orEmpty())
                        put("signature", signature)
                    },
                )
            }
            "redacted_thinking" -> {
                val data = payload.str("data").orEmpty()
                if (data.isBlank()) return emptyList()
                listOf(buildJsonObject { put("type", "redacted_thinking"); put("data", data) })
            }
            else -> emptyList()
        }
    }
}
