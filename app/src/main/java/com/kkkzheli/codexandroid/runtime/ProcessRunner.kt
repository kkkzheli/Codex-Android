// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.runtime

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ProcessResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
)

class ProcessRunner {
    suspend fun run(
        argv: List<String>,
        env: Map<String, String> = emptyMap(),
        timeoutMs: Long = 120_000,
    ): ProcessResult = withContext(Dispatchers.IO) {
        try {
            val process = ProcessBuilder(argv).apply {
                environment().clear()
                environment().putAll(env)
            }.start()

            val stdout = StringBuilder()
            val stderr = StringBuilder()
            val stdoutReader = Thread {
                process.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    reader.forEachLine { stdout.append(it).append('\n') }
                }
            }.apply {
                isDaemon = true
                start()
            }
            val stderrReader = Thread {
                process.errorStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    reader.forEachLine { stderr.append(it).append('\n') }
                }
            }.apply {
                isDaemon = true
                start()
            }

            val finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!finished) {
                process.destroyForcibly()
            }
            stdoutReader.join(2_000)
            stderrReader.join(2_000)
            ProcessResult(
                exitCode = if (finished) process.exitValue() else -1,
                stdout = stdout.toString(),
                stderr = if (finished) stderr.toString() else stderr.toString() + "\ntimeout after ${timeoutMs}ms\n",
            )
        } catch (t: Throwable) {
            ProcessResult(exitCode = -1, stdout = "", stderr = t.message ?: t.toString())
        }
    }
}
