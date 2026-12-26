package com.kkkzheli.codexandroid.protocol

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

class AppServerClient(private val rpc: JsonRpcClient) {

    suspend fun initialize(): JsonObject {
        val params = buildJsonObject {
            put(
                "clientInfo",
                buildJsonObject {
                    put("name", "codex_android")
                    put("title", "Codex Android")
                    put("version", "0.1.0")
                },
            )
            put(
                "capabilities",
                buildJsonObject {
                    put("experimentalApi", true)
                },
            )
        }
        val result = rpc.request("initialize", params)
        rpc.notify("initialized")
        return result
    }

    suspend fun readAccount(): JsonObject? {
        val result = rpc.request("account/read")
        return result["account"] as? JsonObject
    }

    suspend fun startChatGptLogin(): BrowserLogin {
        val result = rpc.request(
            "account/login/start",
            buildJsonObject { put("type", "chatgpt") },
        )
        return BrowserLogin(
            loginId = result.string("loginId") ?: error("account/login/start: missing loginId"),
            authUrl = result.string("authUrl") ?: error("account/login/start: missing authUrl"),
        )
    }

    suspend fun startDeviceCodeLogin(): DeviceCodeLogin {
        val result = rpc.request(
            "account/login/start",
            buildJsonObject { put("type", "chatgptDeviceCode") },
        )
        return DeviceCodeLogin(
            loginId = result.string("loginId") ?: error("account/login/start: missing loginId"),
            verificationUrl = result.string("verificationUrl")
                ?: error("account/login/start: missing verificationUrl"),
            userCode = result.string("userCode") ?: error("account/login/start: missing userCode"),
        )
    }

    suspend fun listModels(): List<ModelInfo> {
        val result = rpc.request("model/list")
        val data = result["data"] as? JsonArray ?: return emptyList()
        return data.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            if (obj.bool("hidden") == true) return@mapNotNull null
            val slug = obj.string("model") ?: obj.string("id") ?: return@mapNotNull null
            ModelInfo(
                id = obj.string("id") ?: slug,
                model = slug,
                displayName = obj.string("displayName") ?: slug,
                isDefault = obj.bool("isDefault") ?: false,
                hidden = false,
                defaultReasoningEffort = obj.string("defaultReasoningEffort") ?: "",
            )
        }
    }

    suspend fun startThread(model: String?, cwd: String): String {
        val params = buildJsonObject {
            if (model != null) put("model", model)
            put("cwd", cwd)
            put("approvalPolicy", "untrusted")
            put("sandbox", "danger-full-access")
        }
        val result = rpc.request("thread/start", params)
        return result["thread"]?.jsonObject?.string("id")
            ?: error("thread/start: missing thread.id")
    }

    suspend fun startTurn(threadId: String, text: String): String {
        val params = buildJsonObject {
            put("threadId", threadId)
            put(
                "input",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("type", "text")
                            put("text", text)
                        },
                    )
                },
            )
        }
        val result = rpc.request("turn/start", params)
        return result["turn"]?.jsonObject?.string("id")
            ?: error("turn/start: missing turn.id")
    }
}
