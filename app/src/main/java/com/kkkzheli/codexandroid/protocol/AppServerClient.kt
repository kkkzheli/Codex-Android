// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.protocol

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import com.kkkzheli.codexandroid.usage.TokenUsageSummary
import com.kkkzheli.codexandroid.usage.UsageParsing
import com.kkkzheli.codexandroid.usage.UsageSnapshot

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

    suspend fun listModels(providerId: String? = null): List<ModelInfo> {
        val models = mutableListOf<ModelInfo>()
        var cursor: String? = null
        var pages = 0
        while (pages < MAX_MODEL_PAGES) {
            pages++
            val params = buildJsonObject {
                if (cursor != null) put("cursor", cursor)
                if (providerId != null) put("modelProvider", providerId)
            }
            val result = rpc.request("model/list", params)
            val data = result["data"] as? JsonArray ?: break
            for (element in data) {
                val obj = element as? JsonObject ?: continue
                if (obj.bool("hidden") == true) continue
                val slug = obj.string("model") ?: obj.string("id") ?: continue
                val efforts = (obj["supportedReasoningEfforts"] as? JsonArray)
                    ?.mapNotNull { (it as? JsonObject)?.string("reasoningEffort") }
                    ?: emptyList()
                val tiers = (obj["serviceTiers"] as? JsonArray)
                    ?.mapNotNull { el ->
                        val tier = el as? JsonObject ?: return@mapNotNull null
                        val tierId = tier.string("id") ?: return@mapNotNull null
                        ModelServiceTier(
                            id = tierId,
                            name = tier.string("name") ?: tierId,
                            description = tier.string("description") ?: "",
                        )
                    }
                    ?: emptyList()
                models += ModelInfo(
                    id = obj.string("id") ?: slug,
                    model = slug,
                    displayName = obj.string("displayName") ?: slug,
                    isDefault = obj.bool("isDefault") ?: false,
                    hidden = false,
                    defaultReasoningEffort = obj.string("defaultReasoningEffort") ?: "",
                    supportedReasoningEfforts = efforts,
                    serviceTiers = tiers,
                    defaultServiceTier = obj.string("defaultServiceTier"),
                    providerId = providerId,
                )
            }
            val next = result.string("nextCursor") ?: break
            if (next == cursor) break
            cursor = next
        }
        return models
    }

    suspend fun listThreads(
        limit: Int = 30,
        cursor: String? = null,
        archived: Boolean = false,
        searchTerm: String? = null,
    ): ThreadPage {
        val params = buildJsonObject {
            put("limit", limit)
            put("archived", archived)
            put("modelProviders", buildJsonArray {})
            if (cursor != null) put("cursor", cursor)
            if (searchTerm != null) put("searchTerm", searchTerm)
        }
        val result = rpc.request("thread/list", params)
        val threads = (result["data"] as? JsonArray).orEmpty().mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val id = obj.string("id") ?: return@mapNotNull null
            ThreadSummary(
                id = id,
                name = obj.string("name"),
                preview = obj.string("preview") ?: "",
                cwd = obj.string("cwd") ?: "",
                model = obj.string("model"),
                updatedAt = obj.long("updatedAt") ?: 0L,
                createdAt = obj.long("createdAt") ?: 0L,
                statusType = (obj["status"] as? JsonObject)?.string("type") ?: "",
            )
        }
        return ThreadPage(threads, result.string("nextCursor"))
    }

    suspend fun readThread(threadId: String, includeTurns: Boolean = true): JsonObject {
        val result = rpc.request(
            "thread/read",
            buildJsonObject {
                put("threadId", threadId)
                put("includeTurns", includeTurns)
            },
        )
        return result["thread"] as? JsonObject ?: error("thread/read: missing thread")
    }

    suspend fun resumeThread(
        threadId: String,
        model: String?,
        effort: String?,
        approvalPolicy: String = "untrusted",
        modelProvider: String? = null,
        serviceTier: String? = null,
    ): JsonObject {
        val params = buildJsonObject {
            put("threadId", threadId)
            put("approvalPolicy", approvalPolicy)
            put("sandbox", "danger-full-access")
            if (model != null) put("model", model)
            if (effort != null) put("effort", effort)
            if (modelProvider != null) put("modelProvider", modelProvider)
            if (serviceTier != null) put("serviceTier", serviceTier)
        }
        return rpc.request("thread/resume", params)
    }

    suspend fun renameThread(threadId: String, name: String) {
        rpc.request(
            "thread/name/set",
            buildJsonObject {
                put("threadId", threadId)
                put("name", name)
            },
        )
    }

    suspend fun archiveThread(threadId: String) {
        rpc.request("thread/archive", buildJsonObject { put("threadId", threadId) })
    }

    suspend fun unarchiveThread(threadId: String) {
        rpc.request("thread/unarchive", buildJsonObject { put("threadId", threadId) })
    }

    suspend fun deleteThread(threadId: String) {
        rpc.request("thread/delete", buildJsonObject { put("threadId", threadId) })
    }

    suspend fun startThread(
        model: String?,
        cwd: String,
        effort: String? = null,
        approvalPolicy: String = "untrusted",
        modelProvider: String? = null,
        serviceTier: String? = null,
    ): String {
        val params = buildJsonObject {
            if (model != null) put("model", model)
            if (effort != null) put("effort", effort)
            put("cwd", cwd)
            put("approvalPolicy", approvalPolicy)
            put("sandbox", "danger-full-access")
            if (modelProvider != null) put("modelProvider", modelProvider)
            if (serviceTier != null) put("serviceTier", serviceTier)
        }
        val result = rpc.request("thread/start", params)
        return result["thread"]?.jsonObject?.string("id")
            ?: error("thread/start: missing thread.id")
    }

    suspend fun startTurn(
        threadId: String,
        text: String,
        model: String? = null,
        effort: String? = null,
        approvalPolicy: String? = null,
        serviceTierForTurn: String? = null,
        collaborationMode: CollaborationModePayload? = null,
    ): String {
        val params = buildJsonObject {
            put("threadId", threadId)
            put("input", textInput(text))
            put("summary", "auto")
            if (model != null) put("model", model)
            if (effort != null) put("effort", effort)
            if (approvalPolicy != null) put("approvalPolicy", approvalPolicy)
            put("serviceTierForTurn", serviceTierForTurn ?: "default")
            if (collaborationMode != null) put("collaborationMode", collaborationMode.toJson())
        }
        val result = rpc.request("turn/start", params)
        return result["turn"]?.jsonObject?.string("id")
            ?: error("turn/start: missing turn.id")
    }

    suspend fun updateThreadSettings(
        threadId: String,
        collaborationMode: CollaborationModePayload,
    ) {
        rpc.request(
            "thread/settings/update",
            buildJsonObject {
                put("threadId", threadId)
                put("collaborationMode", collaborationMode.toJson())
            },
        )
    }

    suspend fun steerTurn(threadId: String, expectedTurnId: String, text: String): String {
        val params = buildJsonObject {
            put("threadId", threadId)
            put("expectedTurnId", expectedTurnId)
            put("input", textInput(text))
        }
        val result = rpc.request("turn/steer", params)
        return result.string("turnId") ?: error("turn/steer: missing turnId")
    }

    suspend fun interruptTurn(threadId: String, turnId: String) {
        rpc.request(
            "turn/interrupt",
            buildJsonObject {
                put("threadId", threadId)
                put("turnId", turnId)
            },
        )
    }

    suspend fun logout() {
        rpc.request("account/logout", buildJsonObject { })
    }

    suspend fun readRateLimits(): UsageSnapshot? {
        val result = rpc.request("account/rateLimits/read")
        return UsageParsing.parseRateLimits(result.toString())
    }

    suspend fun readTokenUsage(threadId: String? = null): TokenUsageSummary? {
        val params = if (threadId != null) buildJsonObject { put("threadId", threadId) } else null
        val result = rpc.request("account/usage/read", params)
        return UsageParsing.parseTokenUsage(result.toString())
    }

    suspend fun startReview(threadId: String, target: JsonObject): JsonObject {
        val params = buildJsonObject {
            put("threadId", threadId)
            put("target", target)
        }
        return rpc.request("review/start", params)
    }

    suspend fun listPlugins(): JsonObject {
        val params = buildJsonObject {
            put("cwds", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive("/root/workspace")) })
        }
        // plugin/list returns the entire remote catalog (hundreds of MB on 0.180.0), which OOMs the
        // app; plugin/installed only returns installed plugins and is all the UI needs.
        return rpc.request("plugin/installed", params)
    }

    suspend fun readThreadTokenUsage(threadId: String): com.kkkzheli.codexandroid.usage.ThreadTokenUsage? {
        val result = rpc.request("account/usage/read", buildJsonObject { put("threadId", threadId) })
        return UsageParsing.parseThreadUsage(result.toString())
    }

    suspend fun compactThread(threadId: String) {
        rpc.request("thread/compact/start", buildJsonObject { put("threadId", threadId) })
    }

    suspend fun setThreadGoal(threadId: String, objective: String): JsonObject =
        rpc.request(
            "thread/goal/set",
            buildJsonObject {
                put("threadId", threadId)
                put("objective", objective)
            },
        )

    suspend fun listMcpServers(threadId: String? = null): JsonObject =
        if (threadId == null) {
            rpc.request("mcpServerStatus/list", buildJsonObject { })
        } else {
            rpc.request(
                "mcpServerStatus/list",
                buildJsonObject {
                    put("threadId", threadId)
                },
            )
        }

    suspend fun mcpOauthLogin(name: String, threadId: String? = null): JsonObject {
        val params = buildJsonObject {
            put("name", name)
            if (threadId != null) put("threadId", threadId)
        }
        return rpc.request("mcpServer/oauth/login", params)
    }

    /** Lists Codex skills known to the engine (user / repo / system scopes, plus bundled skills). */
    suspend fun listSkills(forceReload: Boolean = true): List<SkillInfo> {
        val params = buildJsonObject {
            put("cwds", buildJsonArray { add(JsonPrimitive("/root/workspace")) })
            put("forceReload", forceReload)
        }
        val result = rpc.request("skills/list", params)
        return SkillParsing.parse(result)
    }

    /** Forks an existing thread into a new branch thread and returns the new thread id. */
    suspend fun forkThread(threadId: String): String {
        val result = rpc.request("thread/fork", buildJsonObject { put("threadId", threadId) })
        return result["thread"]?.jsonObject?.string("id") ?: error("thread/fork: missing thread.id")
    }

    private fun textInput(text: String): JsonArray = buildJsonArray {
        add(
            buildJsonObject {
                put("type", "text")
                put("text", text)
            },
        )
    }

    private companion object {
        const val MAX_MODEL_PAGES = 10
    }
}
