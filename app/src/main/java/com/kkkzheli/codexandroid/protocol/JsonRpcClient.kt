// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.protocol

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class JsonRpcException(
    val code: Int,
    override val message: String,
    val data: JsonElement? = null,
) : Exception(message)

/**
 * Codex app-server uses JSON-RPC "lite": request/response/notification shapes without the
 * `jsonrpc` header, framed as newline-delimited JSON (JSONL) over a transport.
 */
class JsonRpcClient(
    private val transport: CodexTransport,
    private val scope: CoroutineScope,
    private val requestTimeoutMs: Long = 60_000,
    private val maxLineChars: Int = DEFAULT_MAX_LINE_CHARS,
) {
    private val json = Json {
        explicitNulls = false
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _notifications = MutableSharedFlow<JsonObject>(extraBufferCapacity = 256)
    val notifications: SharedFlow<JsonObject> = _notifications.asSharedFlow()

    private val _serverRequests = MutableSharedFlow<JsonObject>(extraBufferCapacity = 64)
    val serverRequests: SharedFlow<JsonObject> = _serverRequests.asSharedFlow()

    private val _protocolErrors = MutableSharedFlow<String>(extraBufferCapacity = 64)
    val protocolErrors: SharedFlow<String> = _protocolErrors.asSharedFlow()

    private val sendMutex = Mutex()
    private var nextId = 0L
    private val pending = ConcurrentHashMap<String, CompletableDeferred<JsonObject>>()
    private val lineBuffer = StringBuilder()
    private var discardingLine = false
    private var discardedChars = 0L
    private val started = AtomicBoolean(false)

    fun start() {
        if (!started.compareAndSet(false, true)) return
        scope.launch {
            transport.incoming.collect { chunk ->
                feed(chunk)
            }
        }
    }

    fun failPending(code: Int, message: String) {
        for (key in pending.keys.toList()) {
            pending.remove(key)?.completeExceptionally(JsonRpcException(code, message, null))
        }
    }

    suspend fun request(method: String, params: JsonObject? = null): JsonObject {
        val (id, deferred) = sendMutex.withLock {
            val newId = ++nextId
            val newDeferred = CompletableDeferred<JsonObject>()
            pending[newId.toString()] = newDeferred
            val message = buildJsonObject {
                put("id", newId)
                put("method", method)
                // Codex's ClientRequest schema requires `params` on every request, even when empty.
                put("params", params ?: buildJsonObject { })
            }
            try {
                transport.send(encode(message))
            } catch (t: Throwable) {
                pending.remove(newId.toString())
                throw t
            }
            newId to newDeferred
        }

        return try {
            withTimeout(requestTimeoutMs) { deferred.await() }
        } catch (e: TimeoutCancellationException) {
            pending.remove(id.toString())
            throw JsonRpcException(-32000, "timeout: $method", null)
        } catch (e: CancellationException) {
            pending.remove(id.toString())
            throw e
        }
    }

    suspend fun notify(method: String, params: JsonObject? = null) {
        val message = buildJsonObject {
            put("method", method)
            if (params != null) put("params", params)
        }
        sendMutex.withLock { transport.send(encode(message)) }
    }

    suspend fun respond(id: JsonElement, result: JsonObject) {
        val message = buildJsonObject {
            put("id", id)
            put("result", result)
        }
        sendMutex.withLock { transport.send(encode(message)) }
    }

    suspend fun respondError(id: JsonElement, code: Int, message: String) {
        val payload = buildJsonObject {
            put("id", id)
            put(
                "error",
                buildJsonObject {
                    put("code", code)
                    put("message", message)
                },
            )
        }
        sendMutex.withLock { transport.send(encode(payload)) }
    }

    private suspend fun feed(chunk: String) {
        var start = 0
        while (start < chunk.length) {
            val newline = chunk.indexOf('\n', start)
            val end = if (newline < 0) chunk.length else newline
            val length = end - start
            if (discardingLine) {
                discardedChars += length
            } else if (lineBuffer.length.toLong() + length > maxLineChars.toLong()) {
                lineBuffer.setLength(0)
                if (lineBuffer.capacity() > 1_000_000) lineBuffer.trimToSize()
                discardingLine = true
                discardedChars = length.toLong()
            } else {
                lineBuffer.append(chunk, start, end)
            }
            if (newline < 0) break
            if (discardingLine) {
                val dropped = discardedChars
                discardingLine = false
                discardedChars = 0L
                _protocolErrors.emit("oversized message dropped ($dropped chars)")
            } else {
                val rawLine = lineBuffer.toString().trimEnd('\r')
                lineBuffer.setLength(0)
                if (lineBuffer.capacity() > 1_000_000) lineBuffer.trimToSize()
                handleLine(rawLine)
            }
            start = newline + 1
        }
    }

    private suspend fun handleLine(rawLine: String) {
        val line = rawLine.trim()
        if (line.isEmpty()) return

        val element = try {
            json.parseToJsonElement(line)
        } catch (e: Exception) {
            _protocolErrors.emit(line)
            return
        }
        val obj = element as? JsonObject
        if (obj == null) {
            _protocolErrors.emit(line)
            return
        }

        val method = (obj["method"] as? JsonPrimitive)?.takeIf { it !is JsonNull }
        val id = obj["id"]?.takeIf { it !is JsonNull }
        when {
            method != null && id != null -> _serverRequests.emit(obj)
            method != null -> _notifications.emit(obj)
            id != null -> handleResponse(obj, id)
            else -> _protocolErrors.emit(line)
        }
    }

    private suspend fun handleResponse(obj: JsonObject, id: JsonElement) {
        val key = (id as? JsonPrimitive)?.content ?: id.toString()
        val deferred = pending.remove(key) ?: return
        val error = obj["error"] as? JsonObject
        if (error != null) {
            deferred.completeExceptionally(
                JsonRpcException(
                    code = error.int("code") ?: -32000,
                    message = error.string("message") ?: "JSON-RPC error",
                    data = error["data"],
                ),
            )
            return
        }
        val result = obj["result"] as? JsonObject
        if (result == null) {
            deferred.completeExceptionally(JsonRpcException(-32000, "malformed response: missing result", null))
            return
        }
        deferred.complete(result)
    }

    private fun encode(message: JsonObject): String =
        json.encodeToString(JsonObject.serializer(), message)

    companion object {
        const val DEFAULT_MAX_LINE_CHARS = 16_000_000
    }
}
