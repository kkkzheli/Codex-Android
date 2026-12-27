// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.protocol

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

data class BrowserLogin(
    val loginId: String,
    val authUrl: String,
)

data class DeviceCodeLogin(
    val loginId: String,
    val verificationUrl: String,
    val userCode: String,
)

data class ModelServiceTier(
    val id: String,
    val name: String,
    val description: String = "",
)

data class ModelInfo(
    val id: String,
    val model: String,
    val displayName: String,
    val isDefault: Boolean,
    val hidden: Boolean,
    val defaultReasoningEffort: String,
    val supportedReasoningEfforts: List<String> = emptyList(),
    val serviceTiers: List<ModelServiceTier> = emptyList(),
    val defaultServiceTier: String? = null,
    val providerId: String? = null,
)

data class ThreadSummary(
    val id: String,
    val name: String?,
    val preview: String,
    val cwd: String,
    val model: String?,
    val updatedAt: Long,
    val createdAt: Long,
    val statusType: String,
)

data class ThreadPage(
    val threads: List<ThreadSummary>,
    val nextCursor: String?,
)

internal fun JsonObject.string(key: String): String? {
    val value = this[key] as? JsonPrimitive ?: return null
    if (value is JsonNull) return null
    return value.contentOrNull
}

internal fun JsonObject.bool(key: String): Boolean? {
    val value = this[key] as? JsonPrimitive ?: return null
    if (value is JsonNull) return null
    return value.booleanOrNull
}

internal fun JsonObject.int(key: String): Int? {
    val value = this[key] as? JsonPrimitive ?: return null
    if (value is JsonNull) return null
    return value.intOrNull
}

internal fun JsonObject.long(key: String): Long? {
    val value = this[key] as? JsonPrimitive ?: return null
    if (value is JsonNull) return null
    return value.longOrNull
}

internal fun JsonObject.longAny(vararg keys: String): Long? =
    keys.firstNotNullOfOrNull { long(it) }
