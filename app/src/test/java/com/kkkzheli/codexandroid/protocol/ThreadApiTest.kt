// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.protocol

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ThreadApiTest {

    private fun TestScope.clientWith(
        transport: FakeTransport,
        handler: (JsonObject) -> JsonObject?,
    ): AppServerClient {
        transport.responder = responder@{ obj ->
            val id = obj["id"] ?: return@responder
            val result = handler(obj) ?: return@responder
            transport.emit("{\"id\":$id,\"result\":$result}\n")
        }
        val rpc = JsonRpcClient(transport, backgroundScope)
        rpc.start()
        runCurrent()
        return AppServerClient(rpc)
    }

    private fun sentRequest(transport: FakeTransport, index: Int): JsonObject =
        Json.parseToJsonElement(transport.sent[index]).jsonObject

    private fun sentParams(transport: FakeTransport, index: Int): JsonObject =
        sentRequest(transport, index)["params"]!!.jsonObject

    private val threadJson = """{"id":"t1","name":null,"preview":"hi","cwd":"/root/workspace","model":"gpt-6-luna","updatedAt":1700000000,"createdAt":1699999999,"status":{"type":"idle"}}"""

    @Test
    fun list_threads_sends_defaults_and_maps_page() = runTest {
        val transport = FakeTransport()
        val client = clientWith(transport) { obj ->
            if (obj.string("method") == "thread/list") {
                Json.parseToJsonElement("""{"data":[$threadJson],"nextCursor":"c2"}""").jsonObject
            } else {
                null
            }
        }

        val page = client.listThreads()

        assertEquals("thread/list", sentRequest(transport, 0).string("method"))
        val params = sentParams(transport, 0)
        assertEquals(30, params.int("limit"))
        assertEquals(false, params.bool("archived"))
        val providers = params["modelProviders"]
        assertTrue(providers is JsonArray)
        assertEquals(0, (providers as JsonArray).size)
        assertNull(params["cursor"])
        assertNull(params["searchTerm"])
        assertEquals(
            listOf(ThreadSummary("t1", null, "hi", "/root/workspace", "gpt-6-luna", 1700000000L, 1699999999L, "idle")),
            page.threads,
        )
        assertEquals("c2", page.nextCursor)
    }

    @Test
    fun list_threads_sends_cursor_and_search_when_present() = runTest {
        val transport = FakeTransport()
        val client = clientWith(transport) { obj ->
            if (obj.string("method") == "thread/list") {
                buildJsonObject { put("data", buildJsonArray {}) }
            } else {
                null
            }
        }

        val page = client.listThreads(limit = 10, cursor = "c2", archived = true, searchTerm = "排序")

        val params = sentParams(transport, 0)
        assertEquals(10, params.int("limit"))
        assertEquals(true, params.bool("archived"))
        assertEquals("c2", params.string("cursor"))
        assertEquals("排序", params.string("searchTerm"))
        assertTrue(page.threads.isEmpty())
        assertNull(page.nextCursor)
    }

    @Test
    fun resume_thread_sends_policy_and_overrides() = runTest {
        val transport = FakeTransport()
        val client = clientWith(transport) { obj ->
            if (obj.string("method") == "thread/resume") {
                Json.parseToJsonElement("""{"thread":$threadJson}""").jsonObject
            } else {
                null
            }
        }

        val result = client.resumeThread("t1", "gpt-6-luna", "high")

        assertTrue(result["thread"] is JsonObject)
        val params = sentParams(transport, 0)
        assertEquals("thread/resume", sentRequest(transport, 0).string("method"))
        assertEquals("t1", params.string("threadId"))
        assertEquals("untrusted", params.string("approvalPolicy"))
        assertEquals("danger-full-access", params.string("sandbox"))
        assertEquals("gpt-6-luna", params.string("model"))
        assertEquals("high", params.string("effort"))

        client.resumeThread("t1", null, null)
        val minimal = sentParams(transport, 1)
        assertNull(minimal["model"])
        assertNull(minimal["effort"])
    }

    @Test
    fun rename_archive_unarchive_delete_send_expected_params() = runTest {
        val transport = FakeTransport()
        val client = clientWith(transport) { obj ->
            when (obj.string("method")) {
                "thread/name/set", "thread/archive", "thread/unarchive", "thread/delete" -> buildJsonObject {}
                else -> null
            }
        }

        client.renameThread("t1", "新名字")
        client.archiveThread("t1")
        client.unarchiveThread("t1")
        client.deleteThread("t1")

        assertEquals("thread/name/set", sentRequest(transport, 0).string("method"))
        assertEquals("t1", sentParams(transport, 0).string("threadId"))
        assertEquals("新名字", sentParams(transport, 0).string("name"))
        assertEquals("thread/archive", sentRequest(transport, 1).string("method"))
        assertEquals("t1", sentParams(transport, 1).string("threadId"))
        assertEquals("thread/unarchive", sentRequest(transport, 2).string("method"))
        assertEquals("t1", sentParams(transport, 2).string("threadId"))
        assertEquals("thread/delete", sentRequest(transport, 3).string("method"))
        assertEquals("t1", sentParams(transport, 3).string("threadId"))
    }

    @Test
    fun thread_read_requires_include_turns_and_returns_thread_object() = runTest {
        val transport = FakeTransport()
        val client = clientWith(transport) { obj ->
            if (obj.string("method") == "thread/read") {
                Json.parseToJsonElement("""{"thread":$threadJson}""").jsonObject
            } else {
                null
            }
        }

        val thread = client.readThread("t1")

        assertEquals("t1", thread.string("id"))
        val params = sentParams(transport, 0)
        assertEquals("t1", params.string("threadId"))
        assertEquals(true, params.bool("includeTurns"))
    }

    @Test
    fun rejects_missing_thread_id_in_read_response() = runTest {
        val transport = FakeTransport()
        val client = clientWith(transport) { obj ->
            if (obj.string("method") == "thread/read") {
                buildJsonObject {}
            } else {
                null
            }
        }

        val failure = runCatching { client.readThread("t1") }.exceptionOrNull()
        assertTrue(failure is IllegalStateException)
    }

    @Test
    fun start_turn_includes_model_and_effort_overrides() = runTest {
        val transport = FakeTransport()
        val client = clientWith(transport) { obj ->
            if (obj.string("method") == "turn/start") {
                buildJsonObject { put("turn", buildJsonObject { put("id", "turn_1") }) }
            } else {
                null
            }
        }

        val turnId = client.startTurn("t1", "hello", model = "gpt-6-luna", effort = "high")

        assertEquals("turn_1", turnId)
        val params = sentParams(transport, 0)
        assertEquals("t1", params.string("threadId"))
        assertEquals("[{\"type\":\"text\",\"text\":\"hello\"}]", params["input"].toString())
        assertEquals("gpt-6-luna", params.string("model"))
        assertEquals("high", params.string("effort"))
        assertEquals("auto", params.string("summary"))

        client.startTurn("t1", "again", model = null, effort = null)
        val minimal = sentParams(transport, 1)
        assertNull(minimal["model"])
        assertNull(minimal["effort"])
    }

    @Test
    fun steer_and_interrupt_send_expected_params() = runTest {
        val transport = FakeTransport()
        val client = clientWith(transport) { obj ->
            when (obj.string("method")) {
                "turn/steer" -> buildJsonObject { put("turnId", "turn_1") }
                "turn/interrupt" -> buildJsonObject {}
                else -> null
            }
        }

        val turnId = client.steerTurn("t1", "turn_1", "换个思路")
        assertEquals("turn_1", turnId)
        val steerParams = sentParams(transport, 0)
        assertEquals("turn/steer", sentRequest(transport, 0).string("method"))
        assertEquals("t1", steerParams.string("threadId"))
        assertEquals("turn_1", steerParams.string("expectedTurnId"))
        assertEquals("[{\"type\":\"text\",\"text\":\"换个思路\"}]", steerParams["input"].toString())

        client.interruptTurn("t1", "turn_1")
        val interruptParams = sentParams(transport, 1)
        assertEquals("turn/interrupt", sentRequest(transport, 1).string("method"))
        assertEquals("t1", interruptParams.string("threadId"))
        assertEquals("turn_1", interruptParams.string("turnId"))
    }

    @Test
    fun list_models_follows_next_cursor() = runTest {
        val transport = FakeTransport()
        val client = clientWith(transport) { obj ->
            if (obj.string("method") == "model/list") {
                if (obj["params"]!!.jsonObject.string("cursor") == null) {
                    buildJsonObject {
                        put(
                            "data",
                            buildJsonArray {
                                add(
                                    buildJsonObject {
                                        put("id", "m1")
                                        put("model", "gpt-6-luna")
                                        put("displayName", "GPT-6 Luna")
                                        put("isDefault", true)
                                        put("hidden", false)
                                        put("defaultReasoningEffort", "medium")
                                        put(
                                            "supportedReasoningEfforts",
                                            buildJsonArray {
                                                add(buildJsonObject { put("reasoningEffort", "low"); put("description", "fast") })
                                                add(buildJsonObject { put("reasoningEffort", "high"); put("description", "deep") })
                                            },
                                        )
                                    },
                                )
                            },
                        )
                        put("nextCursor", "p2")
                    }
                } else {
                    buildJsonObject {
                        put(
                            "data",
                            buildJsonArray {
                                add(
                                    buildJsonObject {
                                        put("id", "m2")
                                        put("model", "gpt-6-sol")
                                        put("displayName", "GPT-6 Sol")
                                        put("isDefault", false)
                                        put("hidden", false)
                                        put("defaultReasoningEffort", "low")
                                        put("supportedReasoningEfforts", JsonNull)
                                    },
                                )
                            },
                        )
                        put("nextCursor", JsonNull)
                    }
                }
            } else {
                null
            }
        }

        val models = client.listModels()

        assertEquals(listOf("m1", "m2"), models.map { it.id })
        assertEquals(listOf("low", "high"), models[0].supportedReasoningEfforts)
        assertEquals(emptyList<String>(), models[1].supportedReasoningEfforts)
        assertEquals(2, transport.sent.size)
        assertEquals("p2", sentParams(transport, 1).string("cursor"))
    }

    @Test
    fun approval_policy_overrides_are_sent() = runTest {
        val transport = FakeTransport()
        val client = clientWith(transport) { obj ->
            when (obj.string("method")) {
                "thread/start" -> buildJsonObject { put("thread", buildJsonObject { put("id", "th1") }) }
                "thread/resume" -> buildJsonObject { put("thread", buildJsonObject { put("id", "t1") }) }
                "turn/start" -> buildJsonObject { put("turn", buildJsonObject { put("id", "tu1") }) }
                else -> null
            }
        }

        client.startThread("gpt-6-luna", "/root/workspace", "high", approvalPolicy = "never")
        assertEquals("never", sentParams(transport, 0).string("approvalPolicy"))

        client.resumeThread("t1", null, null, approvalPolicy = "never")
        assertEquals("never", sentParams(transport, 1).string("approvalPolicy"))

        client.startTurn("t1", "hi", model = null, effort = null, approvalPolicy = "never")
        assertEquals("never", sentParams(transport, 2).string("approvalPolicy"))

        client.startTurn("t1", "hi again")
        assertNull(sentParams(transport, 3)["approvalPolicy"])
    }

    @Test
    fun logout_sends_empty_params() = runTest {
        val transport = FakeTransport()
        val client = clientWith(transport) { obj ->
            if (obj.string("method") == "account/logout") buildJsonObject {} else null
        }

        client.logout()

        val request = sentRequest(transport, 0)
        assertEquals("account/logout", request.string("method"))
        assertEquals(0, request["params"]!!.jsonObject.size)
    }
}
