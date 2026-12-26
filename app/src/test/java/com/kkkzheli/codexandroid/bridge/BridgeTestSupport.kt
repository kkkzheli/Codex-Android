// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.bridge

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal fun parseObj(text: String): JsonObject = Json.parseToJsonElement(text) as JsonObject

internal fun jsonArrayOf(text: String): JsonArray = Json.parseToJsonElement(text) as JsonArray

internal fun parseSsePayloads(bytes: ByteArray): List<JsonObject> {
    val text = String(bytes, Charsets.UTF_8)
    return text.split("\n\n")
        .mapNotNull { block ->
            val dataLine = block.lines().firstOrNull { it.startsWith("data:") } ?: return@mapNotNull null
            val json = dataLine.removePrefix("data:").trim()
            if (json.isEmpty()) null else runCatching { parseObj(json) }.getOrNull()
        }
}

internal fun JsonObject.strVal(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

internal fun JsonObject.objVal(key: String): JsonObject? = this[key] as? JsonObject

internal fun JsonObject.arrVal(key: String): JsonArray? = this[key] as? JsonArray

internal fun sampleToolsJson(): String = """
    [
      {"type":"function","name":"shell","description":"Run a shell command","parameters":{"type":"object","properties":{"command":{"type":"string"}},"required":["command"]}},
      {"type":"custom","name":"apply_patch","description":"Apply a freeform patch"},
      {"type":"namespace","name":"mcp__android_phone","tools":[
        {"type":"function","name":"open_url","description":"Open a URL","parameters":{"type":"object","properties":{"url":{"type":"string"}},"required":["url"]}}
      ]}
    ]
""".trimIndent()

internal fun sampleToolsTable(): ToolAliasTable = ToolAliasTable(jsonArrayOf(sampleToolsJson()))
