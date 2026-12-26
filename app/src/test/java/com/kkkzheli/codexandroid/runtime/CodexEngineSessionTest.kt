// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.runtime

import com.kkkzheli.codexandroid.protocol.ApprovalChoice
import com.kkkzheli.codexandroid.protocol.ApprovalRequest
import com.kkkzheli.codexandroid.protocol.ApprovalRouter
import com.kkkzheli.codexandroid.protocol.FakeTransport
import com.kkkzheli.codexandroid.protocol.string
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CodexEngineSessionTest {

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

    private class FakeLauncher(
        private val configure: (FakeEngineProcess) -> Unit,
    ) : EngineLauncher {
        val processes = mutableListOf<FakeEngineProcess>()

        override fun launch(
            spec: ProcessSpec,
            scope: CoroutineScope,
            onStderr: (String) -> Unit,
            onExit: (Int) -> Unit,
        ): EngineProcess {
            val process = FakeEngineProcess()
            process.bindExit(onExit)
            configure(process)
            processes += process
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

    private fun respond(transport: FakeTransport) {
        transport.responder = responder@{ obj ->
            val id = obj["id"] ?: return@responder
            val method = obj.string("method") ?: return@responder
            val result = when (method) {
                "initialize" -> """{"userAgent":"codex/0.180.0"}"""
                "account/read" -> """{"account":null}"""
                "thread/list" -> """{"data":[],"nextCursor":null}"""
                "thread/start" -> """{"thread":{"id":"th1"}}"""
                "thread/resume" -> """{"thread":{"id":"th9","turns":[]}}"""
                "thread/read" -> """{"thread":{"id":"th1","turns":[]}}"""
                "turn/start" -> """{"turn":{"id":"tu1"}}"""
                "turn/steer" -> """{"turnId":"tu1"}"""
                "thread/name/set", "thread/archive", "thread/unarchive", "thread/delete",
                "turn/interrupt", "account/logout",
                -> """{}"""

                else -> return@responder
            }
            transport.emit("{\"id\":$id,\"result\":$result}\n")
        }
    }

    private fun TestScope.engine(launcher: EngineLauncher): CodexEngine =
        CodexEngine(
            testPaths(),
            CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler)),
            launcher,
        )

    private fun sentObjects(transport: FakeTransport): List<JsonObject> =
        transport.sent.mapNotNull { runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull() }

    private suspend fun awaitCondition(timeoutMs: Long = 2_000, condition: () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!condition()) delay(1)
        }
    }

    private suspend fun awaitSent(transport: FakeTransport, predicate: (JsonObject) -> Boolean): JsonObject {
        awaitCondition { transport.sent.any { line -> runCatching { predicate(Json.parseToJsonElement(line).jsonObject) }.getOrDefault(false) } }
        return sentObjects(transport).last(predicate)
    }

    private fun paramsOf(request: JsonObject): JsonObject = request["params"]!!.jsonObject

    @Test
    fun approval_request_is_queued_and_accept_responds_with_decision() = runTest {
        val launcher = FakeLauncher { respond(it.transport) }
        val engine = engine(launcher)
        engine.start().getOrThrow()
        val transport = launcher.processes.single().transport

        transport.emit(
            """{"id":7,"method":"item/commandExecution/requestApproval","params":{"itemId":"i1","threadId":"th1","turnId":"tu1","startedAtMs":1,"command":"ls","cwd":"/root/workspace"}}""" + "\n",
        )
        awaitCondition { engine.approvals.value.size == 1 }

        val pending = engine.approvals.value.single()
        val request = pending.request as ApprovalRequest.CommandExecution
        assertEquals("item/commandExecution/requestApproval", request.method)
        assertEquals("ls", request.command)
        assertEquals("/root/workspace", request.cwd)

        val result = engine.respondApproval(pending.raw["id"]!!, ApprovalRouter.commandDecision(ApprovalChoice.ACCEPT))
        assertTrue(result.isSuccess)
        assertTrue(engine.approvals.value.isEmpty())

        val response = awaitSent(transport) { it["id"]?.toString() == "7" && it.containsKey("result") }
        assertEquals("accept", response["result"]!!.jsonObject.string("decision"))
    }

    @Test
    fun reject_approval_sends_error_and_removes_pending() = runTest {
        val launcher = FakeLauncher { respond(it.transport) }
        val engine = engine(launcher)
        engine.start().getOrThrow()
        val transport = launcher.processes.single().transport

        transport.emit(
            """{"id":8,"method":"item/fileChange/requestApproval","params":{"itemId":"i2","threadId":"th1","turnId":"tu1","startedAtMs":1,"reason":"write"}}""" + "\n",
        )
        awaitCondition { engine.approvals.value.size == 1 }
        val pendingId = engine.approvals.value.single().raw["id"]!!

        engine.rejectApproval(pendingId, "User denied")
        assertTrue(engine.approvals.value.isEmpty())

        val response = awaitSent(transport) { it["id"]?.toString() == "8" && it.containsKey("error") }
        assertEquals("User denied", response["error"]!!.jsonObject.string("message"))
    }

    @Test
    fun unsupported_server_request_is_rejected_with_error_response() = runTest {
        val launcher = FakeLauncher { respond(it.transport) }
        val engine = engine(launcher)
        engine.start().getOrThrow()
        val transport = launcher.processes.single().transport

        transport.emit("""{"id":9,"method":"item/tool/call","params":{"tool":"x"}}""" + "\n")

        val response = awaitSent(transport) { it["id"]?.toString() == "9" && it.containsKey("error") }
        assertEquals(-32000, (response["error"]!!.jsonObject["code"] as JsonPrimitive).int)
        assertTrue(engine.approvals.value.isEmpty())
    }

    @Test
    fun start_new_thread_and_send_message_send_model_and_effort() = runTest {
        val launcher = FakeLauncher { respond(it.transport) }
        val engine = engine(launcher)
        engine.start().getOrThrow()
        val transport = launcher.processes.single().transport

        val threadId = engine.startNewThread("gpt-6-luna", "high")
        assertEquals("th1", threadId)
        val startParams = paramsOf(awaitSent(transport) { it.string("method") == "thread/start" })
        assertEquals("/root/workspace", startParams.string("cwd"))
        assertEquals("untrusted", startParams.string("approvalPolicy"))
        assertEquals("danger-full-access", startParams.string("sandbox"))
        assertEquals("gpt-6-luna", startParams.string("model"))
        assertEquals("high", startParams.string("effort"))

        val turnId = engine.sendMessage("th1", "hello", "gpt-6-luna", "high")
        assertEquals("tu1", turnId)
        val turnParams = paramsOf(awaitSent(transport) { it.string("method") == "turn/start" })
        assertEquals("th1", turnParams.string("threadId"))
        assertEquals("hello", (turnParams["input"] as JsonArray).single().jsonObject.string("text"))
        assertEquals("gpt-6-luna", turnParams.string("model"))
        assertEquals("high", turnParams.string("effort"))
    }

    @Test
    fun steer_and_interrupt_send_expected_params() = runTest {
        val launcher = FakeLauncher { respond(it.transport) }
        val engine = engine(launcher)
        engine.start().getOrThrow()
        val transport = launcher.processes.single().transport

        val turnId = engine.steer("th1", "tu1", "换个思路")
        assertEquals("tu1", turnId)
        val steerParams = paramsOf(awaitSent(transport) { it.string("method") == "turn/steer" })
        assertEquals("th1", steerParams.string("threadId"))
        assertEquals("tu1", steerParams.string("expectedTurnId"))
        assertEquals("换个思路", (steerParams["input"] as JsonArray).single().jsonObject.string("text"))

        engine.interrupt("th1", "tu1")
        val interruptParams = paramsOf(awaitSent(transport) { it.string("method") == "turn/interrupt" })
        assertEquals("th1", interruptParams.string("threadId"))
        assertEquals("tu1", interruptParams.string("turnId"))
    }

    @Test
    fun session_methods_delegate_to_client() = runTest {
        val launcher = FakeLauncher { respond(it.transport) }
        val engine = engine(launcher)
        engine.start().getOrThrow()
        val transport = launcher.processes.single().transport

        assertEquals(0, engine.listThreads().threads.size)
        engine.renameThread("th1", "新名")
        engine.archiveThread("th1")
        engine.unarchiveThread("th1")
        engine.deleteThread("th1")
        val resumed = engine.resumeThread("th1", "gpt-6-luna", "low")
        assertEquals("th9", (resumed["thread"] as JsonObject).string("id"))
        val read = engine.readThread("th1")
        assertEquals("th1", read.string("id"))
        engine.logout()

        val methods = sentObjects(transport).mapNotNull { it.string("method") }.toSet()
        for (expected in listOf(
            "thread/list",
            "thread/name/set",
            "thread/archive",
            "thread/unarchive",
            "thread/delete",
            "thread/resume",
            "thread/read",
            "account/logout",
        )) {
            assertTrue("missing $expected", expected in methods)
        }
        val resumeParams = paramsOf(awaitSent(transport) { it.string("method") == "thread/resume" })
        assertEquals("th1", resumeParams.string("threadId"))
        assertEquals("untrusted", resumeParams.string("approvalPolicy"))
        assertEquals("danger-full-access", resumeParams.string("sandbox"))
        assertEquals("low", resumeParams.string("effort"))
    }

    @Test
    fun stop_clears_pending_approvals() = runTest {
        val launcher = FakeLauncher { respond(it.transport) }
        val engine = engine(launcher)
        engine.start().getOrThrow()
        val transport = launcher.processes.single().transport

        transport.emit(
            """{"id":5,"method":"item/tool/requestUserInput","params":{"itemId":"i1","threadId":"th1","turnId":"tu1","isBlocking":true,"questions":[{"id":"q1","header":"H","question":"Q?","isOther":false,"isSecret":false}]}}""" + "\n",
        )
        awaitCondition { engine.approvals.value.size == 1 }

        engine.stop()

        assertTrue(engine.approvals.value.isEmpty())
    }

    @Test
    fun process_exit_clears_pending_approvals() = runTest {
        val launcher = FakeLauncher { respond(it.transport) }
        val engine = engine(launcher)
        engine.start().getOrThrow()
        val process = launcher.processes.single()

        process.transport.emit(
            """{"id":6,"method":"item/permissions/requestApproval","params":{"itemId":"i1","threadId":"th1","turnId":"tu1","startedAtMs":1,"cwd":"/root/workspace","permissions":{"network":{"enabled":true}}}}""" + "\n",
        )
        awaitCondition { engine.approvals.value.size == 1 }

        process.exit(0)

        assertTrue(engine.approvals.value.isEmpty())
        assertTrue(engine.state.value is CodexEngine.State.Failed)
    }
}
