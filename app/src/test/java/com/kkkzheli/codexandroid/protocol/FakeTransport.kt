// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.protocol

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

class FakeTransport : CodexTransport {
    private val chunks = MutableSharedFlow<String>(extraBufferCapacity = 128)

    override val incoming: Flow<String> = chunks

    val sent: MutableList<String> = mutableListOf()

    var responder: (suspend (JsonObject) -> Unit)? = null

    override suspend fun send(line: String) {
        sent += line
        val obj = Json.parseToJsonElement(line) as? JsonObject ?: return
        responder?.invoke(obj)
    }

    override fun close() = Unit

    fun emit(chunk: String) {
        check(chunks.tryEmit(chunk)) { "FakeTransport buffer is full" }
    }
}
