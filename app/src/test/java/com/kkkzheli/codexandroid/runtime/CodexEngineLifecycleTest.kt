// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.runtime

import com.kkkzheli.codexandroid.protocol.FakeTransport
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CodexEngineLifecycleTest {

    private class FakeEngineProcess(
        override val transport: FakeTransport = FakeTransport(),
    ) : EngineProcess {
        private var exitCallback: ((Int) -> Unit)? = null

        fun bindExit(callback: (Int) -> Unit) {
            exitCallback = callback
        }

        override fun destroy() = Unit

        fun exit(code: Int) {
            exitCallback?.invoke(code)
        }
    }

    private class FakeLauncher : EngineLauncher {
        val processes = mutableListOf<FakeEngineProcess>()
        var configure: (Int, FakeEngineProcess) -> Unit = { _, _ -> }

        override fun launch(
            spec: ProcessSpec,
            scope: CoroutineScope,
            onStderr: (String) -> Unit,
            onExit: (Int) -> Unit,
        ): EngineProcess {
            val process = FakeEngineProcess()
            process.bindExit(onExit)
            processes += process
            configure(processes.size, process)
            return process
        }
    }

    private fun testPaths() = RuntimePaths(
        rootfs = File("/data/test/rootfs"),
        workspace = File("/data/test/rootfs/root/workspace"),
        runtimeDir = File("/data/test/runtime"),
        nativeLibDir = File("/data/test/native"),
        tmpDir = File("/data/test/runtime/tmp"),
        libDir = File("/data/test/runtime/lib"),
        cacheDir = File("/data/test/cache"),
        marker = File("/data/test/runtime/.bootstrap"),
    )

    private fun respond(transport: FakeTransport, results: (String) -> String?) {
        transport.responder = responder@{ obj ->
            val id = obj["id"] ?: return@responder
            val method = (obj["method"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: return@responder
            val result = results(method) ?: return@responder
            transport.emit("{\"id\":$id,\"result\":$result}\n")
        }
    }

    private fun TestScope.engine(launcher: EngineLauncher): CodexEngine =
        CodexEngine(
            testPaths(),
            CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler)),
            launcher,
        )

    private val readyResults: (String) -> String? = { method ->
        when (method) {
            "initialize" -> """{"userAgent":"codex/0.180.0"}"""
            "account/read" -> """{"account":null}"""
            else -> null
        }
    }

    @Test
    fun stop_during_initialize_fails_fast_and_stale_run_does_not_kill_new_engine() = runTest {
        val launcher = FakeLauncher()
        val engine = engine(launcher)
        var firstProcess: FakeEngineProcess? = null
        launcher.configure = { index, process ->
            if (index == 1) {
                firstProcess = process
                process.transport.responder = { /* never answer initialize */ }
            } else {
                respond(process.transport, readyResults)
            }
        }

        val firstStart = async { engine.start() }
        while (firstProcess == null) yield()
        val initialTransport = firstProcess!!.transport
        while (initialTransport.sent.none { it.contains("\"method\":\"initialize\"") }) yield()

        engine.stop()
        val firstResult = withTimeout(1_000) { firstStart.await() }
        assertTrue("stale start should fail", firstResult.isFailure)
        assertTrue(engine.state.value is CodexEngine.State.Stopped)

        val secondStart = async { engine.start() }
        val secondResult = withTimeout(1_000) { secondStart.await() }
        assertTrue("second start should succeed: ${secondResult.exceptionOrNull()}", secondResult.isSuccess)
        assertTrue(engine.state.value is CodexEngine.State.Ready)

        // A late exit callback from the stopped first run must not mark the new engine failed.
        firstProcess!!.exit(0)
        assertTrue(engine.state.value is CodexEngine.State.Ready)
    }

    @Test
    fun engine_startup_does_not_wait_for_account_read() = runTest {
        val launcher = FakeLauncher()
        val engine = engine(launcher)
        launcher.configure = { _, process ->
            process.transport.responder = responder@{ obj ->
                val id = obj["id"] ?: return@responder
                val method = (obj["method"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: return@responder
                if (method == "initialize") {
                    process.transport.emit("{\"id\":$id,\"result\":{\"userAgent\":\"codex/0.180.0\"}}\n")
                }
                // account/read may block while ChatGPT workspace routing is unreachable.
            }
        }

        val result = withTimeout(1_000) { engine.start() }
        assertTrue("engine should start without waiting for account/read: ${result.exceptionOrNull()}", result.isSuccess)
        assertTrue(engine.state.value is CodexEngine.State.Ready)
    }

    @Test
    fun process_exit_during_turn_fails_turn_promptly() = runTest {
        val launcher = FakeLauncher()
        val engine = engine(launcher)
        var process: FakeEngineProcess? = null
        launcher.configure = { _, created ->
            process = created
            respond(created.transport) { method ->
                when (method) {
                    "initialize" -> """{"userAgent":"codex/0.180.0"}"""
                    "account/read" -> """{"account":null}"""
                    "model/list" -> """{"data":[{"id":"m1","model":"gpt-test","displayName":"Test","isDefault":true,"hidden":false}]}"""
                    "thread/start" -> """{"thread":{"id":"th1"}}"""
                    "turn/start" -> """{"turn":{"id":"tu1"}}"""
                    else -> null
                }
            }
        }

        engine.start().getOrThrow()
        val turn = async { engine.sendTestTurn("hi") {} }
        while (process!!.transport.sent.none { it.contains("\"method\":\"turn/start\"") }) yield()

        process!!.exit(0)

        val result = withTimeout(2_000) { turn.await() }
        assertTrue("turn should fail when engine exits", result.isFailure)
        assertTrue(
            "failure should mention engine exit: ${result.exceptionOrNull()?.message}",
            result.exceptionOrNull()?.message?.contains("exited") == true,
        )
    }
}
