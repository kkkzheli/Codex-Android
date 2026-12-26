package com.kkkzheli.codexandroid.protocol

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

data class BrowserLogin(
    val loginId: String,
    val authUrl: String,
)

data class DeviceCodeLogin(
    val loginId: String,
    val verificationUrl: String,
    val userCode: String,
)

data class ModelInfo(
    val id: String,
    val model: String,
    val displayName: String,
    val isDefault: Boolean,
    val hidden: Boolean,
    val defaultReasoningEffort: String,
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
