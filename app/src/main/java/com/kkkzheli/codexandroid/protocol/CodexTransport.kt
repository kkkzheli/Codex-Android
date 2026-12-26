// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.protocol

import kotlinx.coroutines.flow.Flow

/**
 * Byte-stream-like transport to a Codex app-server connection.
 *
 * [incoming] emits arbitrary UTF-8 text chunks and does not guarantee line boundaries;
 * [send] always receives exactly one complete JSON document without a trailing newline.
 */
interface CodexTransport {
    val incoming: Flow<String>

    suspend fun send(line: String)

    fun close()
}
