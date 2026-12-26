// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.chatgpt

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * The Codex engine keeps the ChatGPT OAuth tokens in $CODEX_HOME/auth.json inside the PRoot rootfs.
 * The native ChatGPT mode reads the same file so both modes share one login.
 */
class ChatGptAuth(private val authFile: File) {
    data class Credentials(
        val accessToken: String,
        val accountId: String,
    )

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun read(): Credentials? = runCatching {
        val root = json.parseToJsonElement(authFile.readText()).jsonObject
        val tokens = root["tokens"] as? JsonObject ?: return null
        val token = (tokens["access_token"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
        if (token.isBlank()) return null
        val account = (tokens["account_id"] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()
        Credentials(token, account)
    }.getOrNull()
}
