// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.protocol

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppServerClientTest {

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

    @Test
    fun initialize_sends_client_info_and_initialized_notification() = runTest {
        val transport = FakeTransport()
        val client = clientWith(transport) { obj ->
            if (obj.string("method") == "initialize") {
                buildJsonObject { put("userAgent", "codex/0.180.0") }
            } else {
                null
            }
        }

        val result = client.initialize()

        assertEquals("codex/0.180.0", result.string("userAgent"))
        assertEquals(2, transport.sent.size)

        val first = Json.parseToJsonElement(transport.sent[0]).jsonObject
        assertEquals("initialize", first.string("method"))
        val params = first["params"]!!.jsonObject
        val clientInfo = params["clientInfo"]!!.jsonObject
        assertEquals("codex_android", clientInfo.string("name"))
        assertEquals("Codex Android", clientInfo.string("title"))
        assertEquals("0.1.0", clientInfo.string("version"))
        assertTrue(params["capabilities"]!!.jsonObject["experimentalApi"]!!.jsonPrimitive.boolean)

        val second = Json.parseToJsonElement(transport.sent[1]).jsonObject
        assertEquals("initialized", second.string("method"))
        assertNull(second["id"])
    }

    @Test
    fun parses_browser_and_device_code_login_starts() = runTest {
        val transport = FakeTransport()
        val client = clientWith(transport) { obj ->
            when (obj.string("method")) {
                "account/login/start" -> when (obj["params"]!!.jsonObject.string("type")) {
                    "chatgpt" -> buildJsonObject {
                        put("type", "chatgpt")
                        put("loginId", "login-browser")
                        put("authUrl", "https://auth.openai.com/oauth/authorize?x=1")
                    }

                    "chatgptDeviceCode" -> buildJsonObject {
                        put("type", "chatgptDeviceCode")
                        put("loginId", "login-device")
                        put("verificationUrl", "https://auth.openai.com/codex/device")
                        put("userCode", "ABCD-1234")
                    }

                    else -> null
                }

                else -> null
            }
        }

        assertEquals(
            BrowserLogin("login-browser", "https://auth.openai.com/oauth/authorize?x=1"),
            client.startChatGptLogin(),
        )
        assertEquals(
            DeviceCodeLogin("login-device", "https://auth.openai.com/codex/device", "ABCD-1234"),
            client.startDeviceCodeLogin(),
        )

        val browserParams = Json.parseToJsonElement(transport.sent[0]).jsonObject["params"]!!.jsonObject
        assertEquals("chatgpt", browserParams.string("type"))
        val deviceParams = Json.parseToJsonElement(transport.sent[1]).jsonObject["params"]!!.jsonObject
        assertEquals("chatgptDeviceCode", deviceParams.string("type"))
    }

    @Test
    fun start_thread_and_turn_extract_ids() = runTest {
        val transport = FakeTransport()
        val client = clientWith(transport) { obj ->
            when (obj.string("method")) {
                "thread/start" -> buildJsonObject {
                    put("thread", buildJsonObject { put("id", "thr_1") })
                }

                "turn/start" -> buildJsonObject {
                    put("turn", buildJsonObject { put("id", "turn_1") })
                }

                else -> null
            }
        }

        val threadId = client.startThread("gpt-5.6-luna", "/root/workspace")
        assertEquals("thr_1", threadId)

        val threadParams = Json.parseToJsonElement(transport.sent[0]).jsonObject["params"]!!.jsonObject
        assertEquals("gpt-5.6-luna", threadParams.string("model"))
        assertEquals("/root/workspace", threadParams.string("cwd"))
        assertEquals("untrusted", threadParams.string("approvalPolicy"))
        assertEquals("danger-full-access", threadParams.string("sandbox"))

        val turnId = client.startTurn(threadId, "hello")
        assertEquals("turn_1", turnId)

        val turnParams = Json.parseToJsonElement(transport.sent[1]).jsonObject["params"]!!.jsonObject
        assertEquals("thr_1", turnParams.string("threadId"))
        assertEquals(
            "[{\"type\":\"text\",\"text\":\"hello\"}]",
            turnParams["input"].toString(),
        )

        client.startThread(null, "/root/workspace")
        val nullModelParams = Json.parseToJsonElement(transport.sent[2]).jsonObject["params"]!!.jsonObject
        assertNull(nullModelParams["model"])
        assertEquals("/root/workspace", nullModelParams.string("cwd"))
    }

    @Test
    fun start_turn_sends_collaboration_mode_payload() = runTest {
        val transport = FakeTransport()
        val client = clientWith(transport) { obj ->
            if (obj.string("method") == "turn/start") {
                buildJsonObject { put("turn", buildJsonObject { put("id", "turn_plan") }) }
            } else {
                null
            }
        }

        val turnId = client.startTurn(
            threadId = "thr_1",
            text = "make a plan",
            model = "gpt-5",
            effort = "high",
            collaborationMode = CollaborationModePayload(
                mode = "plan",
                model = "gpt-5",
                reasoningEffort = "high",
            ),
        )
        assertEquals("turn_plan", turnId)

        val params = sentParams(transport, 0)
        val collaboration = params["collaborationMode"]!!.jsonObject
        assertEquals("plan", collaboration.string("mode"))
        val settings = collaboration["settings"]!!.jsonObject
        assertEquals("gpt-5", settings.string("model"))
        assertEquals("high", settings.string("reasoning_effort"))
        assertEquals(JsonNull, settings["developer_instructions"])
    }

    @Test
    fun update_thread_settings_sends_collaboration_mode() = runTest {
        val transport = FakeTransport()
        val client = clientWith(transport) { obj ->
            if (obj.string("method") == "thread/settings/update") {
                buildJsonObject { }
            } else {
                null
            }
        }

        client.updateThreadSettings(
            threadId = "thr_9",
            collaborationMode = CollaborationModePayload(
                mode = "plan",
                model = "gpt-5",
                reasoningEffort = null,
            ),
        )

        assertEquals("thread/settings/update", sentRequest(transport, 0).string("method"))
        val params = sentParams(transport, 0)
        assertEquals("thr_9", params.string("threadId"))
        val collaboration = params["collaborationMode"]!!.jsonObject
        assertEquals("plan", collaboration.string("mode"))
        val settings = collaboration["settings"]!!.jsonObject
        assertEquals("gpt-5", settings.string("model"))
        assertEquals(JsonNull, settings["reasoning_effort"])
        assertEquals(JsonNull, settings["developer_instructions"])
    }

    @Test
    fun list_models_marks_default_and_skips_hidden() = runTest {
        val transport = FakeTransport()
        val client = clientWith(transport) { obj ->
            if (obj.string("method") == "model/list") {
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
                                    put("supportedReasoningEfforts", buildJsonArray {})
                                },
                            )
                            add(
                                buildJsonObject {
                                    put("id", "m2")
                                    put("model", "hidden-model")
                                    put("displayName", "Hidden")
                                    put("isDefault", false)
                                    put("hidden", true)
                                    put("defaultReasoningEffort", "low")
                                    put("supportedReasoningEfforts", buildJsonArray {})
                                },
                            )
                        },
                    )
                    put("nextCursor", JsonNull)
                }
            } else {
                null
            }
        }

        val models = client.listModels()

        assertEquals(
            listOf(ModelInfo("m1", "gpt-6-luna", "GPT-6 Luna", true, false, "medium")),
            models,
        )
    }

    @Test
    fun list_models_parses_service_tiers_and_forwards_provider() = runTest {
        val transport = FakeTransport()
        val client = clientWith(transport) { obj ->
            if (obj.string("method") == "model/list") {
                buildJsonObject {
                    put(
                        "data",
                        buildJsonArray {
                            add(
                                buildJsonObject {
                                    put("id", "m1")
                                    put("model", "gpt-6-sol")
                                    put("displayName", "GPT-6 Sol")
                                    put("isDefault", true)
                                    put("hidden", false)
                                    put("defaultReasoningEffort", "medium")
                                    put("supportedReasoningEfforts", buildJsonArray {})
                                    put("defaultServiceTier", "default")
                                    put(
                                        "serviceTiers",
                                        buildJsonArray {
                                            add(
                                                buildJsonObject {
                                                    put("id", "fast")
                                                    put("name", "Fast")
                                                    put("description", "1.5x speed")
                                                },
                                            )
                                            add(
                                                buildJsonObject {
                                                    put("id", "ultrafast")
                                                    put("name", "Ultrafast")
                                                    put("description", "Up to 4.5x speed")
                                                },
                                            )
                                        },
                                    )
                                },
                            )
                        },
                    )
                    put("nextCursor", JsonNull)
                }
            } else {
                null
            }
        }

        val models = client.listModels(providerId = "deepseek")

        assertEquals("deepseek", sentParams(transport, 0).string("modelProvider"))
        assertEquals(listOf("fast", "ultrafast"), models.single().serviceTiers.map { it.id })
        assertEquals("Fast", models.single().serviceTiers.first().name)
        assertEquals("default", models.single().defaultServiceTier)
        assertEquals("deepseek", models.single().providerId)
    }

    @Test
    fun list_plugins_uses_lightweight_installed_endpoint() = runTest {
        val transport = FakeTransport()
        val client = clientWith(transport) { obj ->
            if (obj.string("method") == "plugin/installed") {
                buildJsonObject { put("marketplaces", buildJsonArray {}) }
            } else {
                null
            }
        }

        client.listPlugins()

        assertEquals("plugin/installed", sentRequest(transport, 0).string("method"))
        assertEquals("[\"/root/workspace\"]", sentParams(transport, 0)["cwds"].toString())
    }

    @Test
    fun speed_tier_and_provider_are_forwarded_to_thread_and_turn_requests() = runTest {
        val transport = FakeTransport()
        val client = clientWith(transport) { obj ->
            when (obj.string("method")) {
                "thread/start" -> buildJsonObject { put("thread", buildJsonObject { put("id", "th1") }) }
                "thread/resume" -> buildJsonObject {}
                "turn/start" -> buildJsonObject { put("turn", buildJsonObject { put("id", "tu1") }) }
                else -> null
            }
        }

        client.startThread(
            "gpt-6-sol",
            "/root/workspace",
            modelProvider = "deepseek",
            serviceTier = "fast",
        )
        assertEquals("deepseek", sentParams(transport, 0).string("modelProvider"))
        assertEquals("fast", sentParams(transport, 0).string("serviceTier"))

        client.resumeThread("th1", "deepseek-flash", null, modelProvider = "deepseek", serviceTier = "fast")
        assertEquals("deepseek", sentParams(transport, 1).string("modelProvider"))
        assertEquals("fast", sentParams(transport, 1).string("serviceTier"))

        client.startTurn("th1", "hello", serviceTierForTurn = "fast")
        assertEquals("fast", sentParams(transport, 2).string("serviceTierForTurn"))

        client.startTurn("th1", "standard")
        assertEquals("default", sentParams(transport, 3).string("serviceTierForTurn"))
    }

    @Test
    fun read_account_returns_null_when_logged_out() = runTest {
        val transport = FakeTransport()
        val client = clientWith(transport) { obj ->
            if (obj.string("method") == "account/read") {
                buildJsonObject {
                    put("account", JsonNull)
                    put("requiresOpenaiAuth", true)
                }
            } else {
                null
            }
        }

        assertNull(client.readAccount())
    }
}
