// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.runtime

import com.kkkzheli.codexandroid.protocol.CodexTransport
import kotlinx.coroutines.CoroutineScope

/** A launched Codex engine process and its stdio transport. */
interface EngineProcess {
    val transport: CodexTransport

    fun destroy()
}

/** Seam that lets [CodexEngine] run against a real PRoot child or a fake in unit tests. */
fun interface EngineLauncher {
    fun launch(
        spec: ProcessSpec,
        scope: CoroutineScope,
        onStderr: (String) -> Unit,
        onExit: (Int) -> Unit,
    ): EngineProcess
}

object ProcessEngineLauncher : EngineLauncher {
    override fun launch(
        spec: ProcessSpec,
        scope: CoroutineScope,
        onStderr: (String) -> Unit,
        onExit: (Int) -> Unit,
    ): EngineProcess {
        val started = ProcessBuilder(spec.argv).apply {
            environment().clear()
            environment().putAll(spec.env)
        }.redirectErrorStream(false).start()
        val transport = ProcessCodexTransport(started, scope, onStderr, onExit)
        return object : EngineProcess {
            override val transport: CodexTransport = transport

            override fun destroy() {
                runCatching { transport.close() }
                runCatching { started.destroy() }
            }
        }
    }
}
