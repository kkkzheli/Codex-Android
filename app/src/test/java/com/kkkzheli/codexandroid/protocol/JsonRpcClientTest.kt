// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.protocol

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class JsonRpcClientTest {

    private fun TestScope.newClient(transport: FakeTransport): JsonRpcClient {
        val client = JsonRpcClient(transport, backgroundScope)
        client.start()
        runCurrent()
        return client
    }

    @Test
    fun request_writes_jsonl_without_jsonrpc_header_and_resolves_response() = runTest {
        val transport = FakeTransport()
        val client = newClient(transport)

        val pending = async {
            client.request(
                "initialize",
                buildJsonObject {
                    put("clientInfo", buildJsonObject { put("name", "codex_android") })
                },
            )
        }
        runCurrent()

        assertEquals(1, transport.sent.size)
        val raw = transport.sent.single()
        assertFalse(raw.contains('\n'))
        val sent = Json.parseToJsonElement(raw).jsonObject
        assertEquals(1, sent["id"]!!.jsonPrimitive.int)
        assertEquals("initialize", sent["method"]!!.jsonPrimitive.content)
        assertNull(sent["jsonrpc"])

        transport.emit("{\"id\":1,\"result\":{\"userAgent\":\"codex/0.180.0\"}}\n")
        runCurrent()

        assertEquals("codex/0.180.0", pending.await().string("userAgent"))
    }

    @Test
    fun request_without_params_sends_empty_params_object() = runTest {
        val transport = FakeTransport()
        val client = newClient(transport)
        val pending = async { client.request("account/read") }
        runCurrent()

        val sent = Json.parseToJsonElement(transport.sent.single()).jsonObject
        assertEquals("{}", sent["params"].toString())

        transport.emit("{\"id\":1,\"result\":{}}\n")
        runCurrent()
        pending.await()
    }

    @Test
    fun notifications_and_server_requests_are_routed() = runTest {
        val transport = FakeTransport()
        val client = newClient(transport)
        val note = async { client.notifications.first() }
        val serverRequest = async { client.serverRequests.first() }
        runCurrent()

        transport.emit("{\"method\":\"turn/started\",\"params\":{\"turn\":{\"id\":\"t1\"}}}\n")
        transport.emit("{\"id\":7,\"method\":\"item/commandExecution/requestApproval\",\"params\":{}}\n")
        runCurrent()

        assertEquals("turn/started", note.await().string("method"))
        val request = serverRequest.await()
        assertEquals("item/commandExecution/requestApproval", request.string("method"))
        assertEquals(7, request["id"]!!.jsonPrimitive.int)

        client.respond(request["id"]!!, buildJsonObject { put("decision", "accept") })

        assertEquals(
            "{\"id\":7,\"result\":{\"decision\":\"accept\"}}",
            Json.parseToJsonElement(transport.sent.last()).toString(),
        )
    }

    @Test
    fun chunks_are_framed_across_boundaries() = runTest {
        val transport = FakeTransport()
        val client = newClient(transport)
        val received = mutableListOf<JsonObject>()
        val collector = launch {
            client.notifications.take(2).collect { received += it }
        }
        runCurrent()

        transport.emit("{\"method\":\"a\"")
        transport.emit("}\r\n{\"method\":\"b\"}\n")
        runCurrent()
        collector.join()

        assertEquals(listOf("a", "b"), received.map { it.string("method") })
    }

    @Test
    fun server_request_with_colliding_id_is_not_treated_as_response() = runTest {
        val transport = FakeTransport()
        val client = newClient(transport)
        val pending = async { client.request("x") }
        runCurrent()
        val serverRequest = async { client.serverRequests.first() }
        runCurrent()

        transport.emit("{\"id\":1,\"method\":\"item/tool/requestUserInput\",\"params\":{}}\n")
        runCurrent()

        assertEquals("item/tool/requestUserInput", serverRequest.await().string("method"))
        assertTrue(pending.isActive)
        pending.cancel()
    }

    @Test
    fun error_response_throws_JsonRpcException() = runTest {
        val transport = FakeTransport()
        val client = newClient(transport)
        val pending = async { runCatching { client.request("bad") } }
        runCurrent()

        transport.emit("{\"id\":1,\"error\":{\"code\":-32602,\"message\":\"bad\"}}\n")
        runCurrent()

        val thrown = pending.await().exceptionOrNull()
        assertTrue("expected JsonRpcException, got $thrown", thrown is JsonRpcException)
        assertEquals(-32602, (thrown as JsonRpcException).code)
        assertEquals("bad", thrown.message)
    }

    @Test
    fun utf8_text_round_trips_and_is_escaped_as_json() = runTest {
        val transport = FakeTransport()
        val client = newClient(transport)
        val pending = async {
            client.request("echo", buildJsonObject { put("text", "你好 👋") })
        }
        runCurrent()

        val raw = transport.sent.single()
        assertFalse(raw.contains('\n'))
        assertEquals(
            "你好 👋",
            Json.parseToJsonElement(raw).jsonObject["params"]!!.jsonObject.string("text"),
        )

        transport.emit("{\"id\":1,\"result\":{\"text\":\"你好 👋\"}}\n")
        runCurrent()
        assertEquals("你好 👋", pending.await().string("text"))

        client.respond(JsonPrimitive(9), buildJsonObject { put("text", "谢谢 🎉") })
        val response = Json.parseToJsonElement(transport.sent.last()).jsonObject
        assertEquals("谢谢 🎉", response["result"]!!.jsonObject.string("text"))
    }

    @Test
    fun fail_pending_rejects_outstanding_requests() = runTest {
        val transport = FakeTransport()
        val client = newClient(transport)
        val pending = async { runCatching { client.request("slow") } }
        runCurrent()

        client.failPending(-32000, "engine exited")

        val thrown = pending.await().exceptionOrNull()
        assertTrue("expected JsonRpcException, got $thrown", thrown is JsonRpcException)
        assertEquals("engine exited", thrown?.message)
    }

    @Test
    fun non_json_line_is_reported_not_thrown() = runTest {
        val transport = FakeTransport()
        val client = newClient(transport)
        val error = async { client.protocolErrors.first() }
        runCurrent()

        transport.emit("2026-12-26 INFO starting\n\n")
        runCurrent()

        assertEquals("2026-12-26 INFO starting", error.await())
    }

    @Test
    fun oversized_line_is_dropped_and_following_messages_still_parse() = runTest {
        val transport = FakeTransport()
        val client = JsonRpcClient(transport, backgroundScope, maxLineChars = 64)
        client.start()
        runCurrent()
        val error = async { client.protocolErrors.first() }
        val note = async { client.notifications.first() }
        runCurrent()

        transport.emit("{\"method\":\"huge\",\"params\":\"")
        transport.emit("x".repeat(200))
        transport.emit("\"}\n")
        runCurrent()

        val dropped = error.await()
        assertTrue("unexpected protocol error: $dropped", dropped.startsWith("oversized message dropped"))
        transport.emit("{\"method\":\"ok\"}\n")
        runCurrent()
        assertEquals("ok", note.await().string("method"))
    }

    @Test
    fun oversized_line_ending_in_same_chunk_still_delivers_next_line() = runTest {
        val transport = FakeTransport()
        val client = JsonRpcClient(transport, backgroundScope, maxLineChars = 32)
        client.start()
        runCurrent()
        val error = async { client.protocolErrors.first() }
        val note = async { client.notifications.first() }
        runCurrent()

        transport.emit("x".repeat(100) + "\n{\"method\":\"after\"}\n")
        runCurrent()

        assertTrue(error.await().startsWith("oversized message dropped"))
        assertEquals("after", note.await().string("method"))
    }
}
