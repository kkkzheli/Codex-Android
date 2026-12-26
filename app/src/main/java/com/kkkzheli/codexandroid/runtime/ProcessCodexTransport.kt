// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.runtime

import com.kkkzheli.codexandroid.protocol.CodexTransport
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Bridges a running Codex app-server child process to [CodexTransport].
 *
 * Reads stdout as decoded UTF-8 chunks into a bounded channel so a burst of output applies
 * backpressure to the child instead of filling the app heap. The collector starts immediately
 * after process launch, so a few hundred chunks of headroom are enough to bridge startup.
 * [onStderr]; process termination is reported through [onExit].
 */
class ProcessCodexTransport(
    private val process: Process,
    scope: CoroutineScope,
    private val onStderr: (String) -> Unit = {},
    private val onExit: (Int) -> Unit = {},
    private val maxChunkChars: Int = 8_192,
) : CodexTransport {
    private val chunks = Channel<String>(capacity = 256)
    override val incoming: Flow<String> = chunks.receiveAsFlow()

    private val sendMutex = Mutex()
    private val writer = OutputStreamWriter(process.outputStream, Charsets.UTF_8)

    init {
        scope.launch(Dispatchers.IO) {
            try {
                InputStreamReader(process.inputStream, Charsets.UTF_8).use { reader ->
                    val buffer = CharArray(maxChunkChars)
                    while (true) {
                        val count = reader.read(buffer)
                        if (count < 0) break
                        if (count == 0) continue
                        chunks.send(String(buffer, 0, count))
                    }
                }
            } catch (t: Throwable) {
                onStderr("[stdout reader] ${t.message ?: t}")
            } finally {
                chunks.close()
            }
        }
        scope.launch(Dispatchers.IO) {
            try {
                process.errorStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    reader.forEachLine { line -> onStderr(line) }
                }
            } catch (_: Throwable) {
                // Process teardown closes stderr; nothing useful to report.
            }
        }
        scope.launch(Dispatchers.IO) {
            val code = try {
                process.waitFor()
            } catch (_: Throwable) {
                -1
            }
            onExit(code)
        }
    }

    override suspend fun send(line: String) {
        sendMutex.withLock {
            writer.write(line)
            writer.write("\n")
            writer.flush()
        }
    }

    override fun close() {
        runCatching { writer.close() }
        runCatching { process.destroy() }
    }
}
