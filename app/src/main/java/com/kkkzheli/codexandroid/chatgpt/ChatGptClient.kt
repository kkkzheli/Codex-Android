// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.chatgpt

import com.kkkzheli.codexandroid.app.L10n
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.InetSocketAddress
import java.net.URLEncoder
import java.net.URL
import java.util.TimeZone
import java.util.UUID
import com.kkkzheli.codexandroid.usage.AccountProfile
import com.kkkzheli.codexandroid.usage.UsageParsing
import com.kkkzheli.codexandroid.usage.UsageSnapshot
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

class ChatGptApiException(
    val status: Int,
    val code: String?,
    message: String,
) : IOException(message)

/**
 * Native client for the chatgpt.com backend used by the desktop app's ChatGPT mode:
 * sentinel chat-requirements (prepare -> proof-of-work -> finalize) followed by the SSE
 * conversation stream, plus conversation list/detail/rename/delete and the model catalog.
 */
class ChatGptClient(
    private val credentials: () -> ChatGptAuth.Credentials?,
    private val proxy: () -> Proxy?,
    private val baseUrl: String = "https://chatgpt.com",
    private val language: String = "zh-CN",
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val deviceId = UUID.randomUUID().toString()
    private val clientVersion = "prod-2025-12-20"
    private val userAgent =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/142.0.0.0 Safari/537.36"

    private fun requireCredentials(): ChatGptAuth.Credentials =
        credentials() ?: throw ChatGptApiException(401, "unauthorized", L10n.t("未找到 ChatGPT 登录凭据，请先登录", "找不到 ChatGPT 登入憑據，請先登入", "ChatGPT credentials not found. Please sign in first."))

    private fun baseHeaders(creds: ChatGptAuth.Credentials): MutableMap<String, String> = mutableMapOf(
        "Authorization" to "Bearer ${creds.accessToken}",
        "chatgpt-account-id" to creds.accountId,
        "User-Agent" to userAgent,
        "oai-language" to language,
        "oai-device-id" to deviceId,
        "oai-client-version" to clientVersion,
        "Origin" to "https://chatgpt.com",
        "Referer" to "https://chatgpt.com/",
    )

    private fun open(
        path: String,
        method: String,
        body: String?,
        headers: Map<String, String>,
        connectTimeoutMs: Int = 20_000,
        readTimeoutMs: Int = 40_000,
    ): HttpURLConnection {
        val creds = requireCredentials()
        val url = URL(baseUrl + path)
        val connection = (if (proxy() != null) url.openConnection(proxy()) else url.openConnection()) as HttpURLConnection
        connection.requestMethod = method
        connection.connectTimeout = connectTimeoutMs
        connection.readTimeout = readTimeoutMs
        connection.instanceFollowRedirects = false
        connection.useCaches = false
        for ((key, value) in baseHeaders(creds)) connection.setRequestProperty(key, value)
        for ((key, value) in headers) connection.setRequestProperty(key, value)
        if (body != null) {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        }
        return connection
    }

    private fun errorFrom(connection: HttpURLConnection): ChatGptApiException {
        val status = connection.responseCode
        val raw = runCatching { connection.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull().orEmpty()
        val parsed = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
        val detail = (parsed?.get("detail") as? JsonPrimitive)?.takeIf { it.isString }?.content
            ?: (parsed?.get("detail") as? JsonObject)?.let { (it["message"] as? JsonPrimitive)?.content }
            ?: (parsed?.get("error") as? JsonObject)?.let { (it["message"] as? JsonPrimitive)?.content }
            ?: (parsed?.get("message") as? JsonPrimitive)?.content
        val code = (parsed?.get("error") as? JsonObject)?.let { (it["code"] as? JsonPrimitive)?.content }
            ?: (parsed?.get("detail") as? JsonObject)?.let { (it["code"] as? JsonPrimitive)?.content }
        val message = when {
            detail != null -> detail
            status == 401 -> L10n.t("ChatGPT 登录状态已失效，请重新登录", "ChatGPT 登入狀態已失效，請重新登入", "Your ChatGPT session has expired. Please sign in again.")
            status == 403 -> L10n.t("ChatGPT 拒绝了该请求（HTTP 403）", "ChatGPT 拒絕了該請求（HTTP 403）", "ChatGPT rejected the request (HTTP 403)")
            status == 429 -> L10n.t("请求过于频繁，请稍后再试", "請求過於頻繁，請稍後再試", "Too many requests. Please try again later.")
            else -> L10n.t("ChatGPT 请求失败（HTTP $status）", "ChatGPT 請求失敗（HTTP $status）", "ChatGPT request failed (HTTP $status)")
        }
        return ChatGptApiException(status, code, message)
    }

    private fun requestText(
        path: String,
        method: String,
        body: String? = null,
        headers: Map<String, String> = emptyMap(),
    ): String {
        val connection = open(path, method, body, headers)
        try {
            val status = connection.responseCode
            if (status >= 400) throw errorFrom(connection)
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    // ---- sentinel chat-requirements -------------------------------------------------------

    private fun fingerprintBase(): MutableList<JsonElement> {
        val now = java.util.Date().toString()
        return mutableListOf<JsonElement>(
            JsonPrimitive(3000),
            JsonPrimitive(now),
            JsonNull,
            JsonPrimitive(0.5),
            JsonPrimitive(userAgent),
            JsonPrimitive("/assets/index.js"),
            JsonPrimitive(clientVersion),
            JsonPrimitive(language),
            JsonPrimitive("$language,zh,en"),
            JsonPrimitive(0.5),
            JsonPrimitive("webkitTemporaryStorage−[object DeprecatedStorageQuota]"),
            JsonPrimitive("title"),
            JsonPrimitive("onload"),
            JsonPrimitive(123.456),
            JsonPrimitive("x"),
            JsonPrimitive(""),
            JsonPrimitive("32"),
            JsonPrimitive(System.currentTimeMillis().toDouble()),
            JsonPrimitive(0),
            JsonPrimitive(0),
            JsonPrimitive(0),
            JsonPrimitive(0),
            JsonPrimitive(0),
            JsonPrimitive(0),
            JsonPrimitive(0),
        )
    }

    private fun fingerprintPayload(iteration: Int, elapsedMs: Int): String {
        val base = fingerprintBase()
        base[3] = JsonPrimitive(iteration)
        base[9] = JsonPrimitive(elapsedMs)
        return base.toString()
    }

    // Sentinel tokens are single-use: reusing one for a second conversation request fails with
    // 403 "Unusual activity has been detected from your device", so every send runs the full
    // prepare -> proof-of-work -> finalize handshake.
    private fun freshSentinelHeaders(): Map<String, String> {
        val p = "gAAAAAC" + ChatGptPow.base64Json(fingerprintPayload(0, 0))
        val prepareBody = buildJsonObject { put("p", p) }.toString()
        val prepareRaw = requestText(
            "/backend-api/sentinel/chat-requirements/prepare",
            "POST",
            prepareBody,
            mapOf("Accept" to "*/*"),
        )
        val prepare = json.parseToJsonElement(prepareRaw).jsonObject
        val chatReq = (prepare["chatRequirements"] as? JsonObject) ?: prepare
        val headers = LinkedHashMap<String, String>()
        val token = (chatReq["token"] as? JsonPrimitive)?.content
        if (!token.isNullOrBlank()) {
            headers["openai-sentinel-chat-requirements-token"] = token
            return headers
        }
        val pow = chatReq["proofofwork"] as? JsonObject
        val powRequired = (pow?.get("required") as? JsonPrimitive)?.content == "true"
        val prepareToken = (chatReq["prepare_token"] as? JsonPrimitive)?.content
            ?: throw ChatGptApiException(500, "sentinel", L10n.t("无法获取 ChatGPT 会话校验令牌", "無法取得 ChatGPT 工作階段校驗權杖", "Could not obtain the ChatGPT sentinel token"))
        var proofToken: String? = null
        if (powRequired && pow != null) {
            val seed = (pow["seed"] as? JsonPrimitive)?.content.orEmpty()
            val difficulty = (pow["difficulty"] as? JsonPrimitive)?.content.orEmpty()
            proofToken = ChatGptPow.solvePow(
                seed = seed,
                difficulty = difficulty,
                baseJson = { iteration, elapsedMs -> fingerprintPayload(iteration, elapsedMs) },
            ) ?: throw ChatGptApiException(500, "pow", L10n.t("ChatGPT 校验计算失败", "ChatGPT 校驗計算失敗", "ChatGPT proof-of-work failed"))
        }
        val finalizeBody = buildJsonObject {
            put("prepare_token", prepareToken)
            if (proofToken != null) put("proofofwork", proofToken)
        }.toString()
        val finalizeRaw = requestText(
            "/backend-api/sentinel/chat-requirements/finalize",
            "POST",
            finalizeBody,
            mapOf("Accept" to "*/*"),
        )
        val finalize = json.parseToJsonElement(finalizeRaw).jsonObject
        val finalToken = (finalize["token"] as? JsonPrimitive)?.content
            ?: throw ChatGptApiException(500, "sentinel", L10n.t("ChatGPT 会话校验失败", "ChatGPT 工作階段校驗失敗", "ChatGPT session verification failed"))
        headers["openai-sentinel-chat-requirements-token"] = finalToken
        if (proofToken != null) headers["openai-sentinel-proof-token"] = proofToken
        return headers
    }

    // ---- public api -----------------------------------------------------------------------

    suspend fun listConversations(limit: Int = 28): List<ChatGptConversation> = flowOnIo {
        val raw = requestText("/backend-api/conversations?offset=0&limit=$limit", "GET", headers = mapOf("Accept" to "application/json"))
        ChatGptParsing.parseConversations(raw)
    }

    suspend fun getConversation(id: String): ChatGptConversationDetail = flowOnIo {
        val raw = requestText("/backend-api/conversation/$id", "GET", headers = mapOf("Accept" to "application/json"))
        ChatGptParsing.parseConversationDetail(raw)
    }

    suspend fun getModels(): List<ChatGptModelOption> = flowOnIo {
        val raw = requestText(
            "/backend-api/models?history_and_training_disabled=false",
            "GET",
            headers = mapOf("Accept" to "application/json"),
        )
        ChatGptParsing.parseModels(raw)
    }

    suspend fun renameConversation(id: String, title: String) = flowOnIo {
        val body = buildJsonObject { put("title", title) }.toString()
        requestText("/backend-api/conversation/id/$id/rename", "POST", body, mapOf("Accept" to "*/*"))
        Unit
    }

    suspend fun transcribe(audio: ByteArray): String = flowOnIo {
        if (audio.isEmpty()) throw ChatGptApiException(400, "empty_audio", L10n.t("录音为空", "錄音為空", "The recording is empty"))
        val creds = requireCredentials()
        val boundary = "----kkkzheliCodexAndroid${System.currentTimeMillis()}"
        val url = URL(baseUrl + "/backend-api/transcribe")
        val connection = (if (proxy() != null) url.openConnection(proxy()) else url.openConnection()) as HttpURLConnection
        connection.requestMethod = "POST"
        connection.connectTimeout = 20_000
        connection.readTimeout = 90_000
        connection.instanceFollowRedirects = false
        connection.useCaches = false
        connection.doOutput = true
        for ((key, value) in baseHeaders(creds)) connection.setRequestProperty(key, value)
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("originator", "codex_cli_rs")
        connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        try {
            connection.outputStream.use { out ->
                val head = "--$boundary\r\n" +
                    "Content-Disposition: form-data; name=\"file\"; filename=\"speech.wav\"\r\n" +
                    "Content-Type: audio/wav\r\n\r\n"
                out.write(head.toByteArray(Charsets.UTF_8))
                out.write(audio)
                out.write("\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8))
            }
            val status = connection.responseCode
            if (status >= 400) throw errorFrom(connection)
            val raw = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val text = runCatching { (json.parseToJsonElement(raw).jsonObject["text"] as? JsonPrimitive)?.content }.getOrNull()
            text?.trim().orEmpty()
        } finally {
            connection.disconnect()
        }
    }

    suspend fun getMe(): AccountProfile = flowOnIo {
        val raw = requestText("/backend-api/me", "GET", headers = mapOf("Accept" to "application/json"))
        UsageParsing.parseProfile(raw) ?: throw ChatGptApiException(500, "profile", L10n.t("无法读取 ChatGPT 账户资料", "無法讀取 ChatGPT 帳戶資料", "Could not read the ChatGPT profile"))
    }

    suspend fun getUsage(): UsageSnapshot = flowOnIo {
        val raw = requestText("/backend-api/wham/usage", "GET", headers = mapOf("Accept" to "application/json"))
        UsageParsing.parseWhamUsage(raw) ?: throw ChatGptApiException(500, "usage", L10n.t("无法读取 ChatGPT 用量信息", "無法讀取 ChatGPT 用量資訊", "Could not read ChatGPT usage"))
    }

    suspend fun downloadAvatar(url: String): ByteArray = flowOnIo {
        val target = URL(url)
        val connection = (if (proxy() != null) target.openConnection(proxy()) else target.openConnection()) as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 20_000
        connection.setRequestProperty("User-Agent", userAgent)
        try {
            val status = connection.responseCode
            if (status >= 400) throw ChatGptApiException(status, "avatar", L10n.t("头像下载失败（HTTP $status）", "頭像下載失敗（HTTP $status）", "Avatar download failed (HTTP $status)"))
            connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }

    suspend fun deleteConversation(id: String) = flowOnIo {
        requestText("/backend-api/conversation/id/$id", "DELETE", null, mapOf("Accept" to "*/*"))
        Unit
    }

    /**
     * Generates an image through ChatGPT's web image pipeline (`/backend-api/f/conversation`
     * with `system_hints: ["picture_v2"]`, which is what ChatGPT's Images 2.6 web UI uses and
     * works for Free accounts where the Codex images endpoint returns 403). Returns the image
     * bytes (PNG/JPEG/WebP).
     */
    suspend fun generateImageViaWeb(prompt: String): ByteArray = flowOnIo {
        if (prompt.isBlank()) throw ChatGptApiException(400, "empty_prompt", L10n.t("提示词为空", "提示詞為空", "Prompt is empty"))
        val creds = requireCredentials()
        val sentinel = freshSentinelHeaders()
        val nowSeconds = System.currentTimeMillis() / 1000.0
        val timezone = TimeZone.getDefault()
        val timezoneName = timezone.getID()
        val timezoneOffsetMin = -timezone.getOffset(System.currentTimeMillis()) / 60000
        val promptId = UUID.randomUUID().toString()
        val turnTraceId = UUID.randomUUID().toString()
        val webHeaders = mapOf(
            "originator" to "Codex Browser",
            "x-openai-web-frontend" to "codex_webview",
            "x-openai-codex-window-type" to "browser",
            "x-oai-mcp-form-version" to "2",
            "x-oai-turn-trace-id" to turnTraceId,
            "x-openai-rate-limit-join-workspace" to "1",
            "x-openai-rejoin-pro-cta" to "1",
        )

        val prepareBody = buildJsonObject {
            put("client_prepare_state", "sent")
            put("action", "next")
            put("model", "auto")
            put("parent_message_id", "client-created-root")
            put("timezone", timezoneName)
            put("timezone_offset_min", timezoneOffsetMin)
            put("is_do_not_remember", false)
            putJsonArray("system_hints") { add("picture_v2") }
            putJsonArray("local_function_names") { add("local.continue_in_work") }
            put("client_prepare_dispatch", "debounced")
            put("client_prepare_source", "composer_editor_state")
        }.toString()
        val prepareRaw = requestText(
            "/backend-api/f/conversation/prepare",
            "POST",
            prepareBody,
            sentinel + webHeaders + mapOf("Accept" to "*/*"),
        )
        val conduitToken = runCatching {
            (json.parseToJsonElement(prepareRaw).jsonObject["conduit_token"] as? JsonPrimitive)?.content
        }.getOrNull().orEmpty()

        val conversationBody = buildJsonObject {
            putJsonObject("turn_attribution") { put("turn_trigger", "composer") }
            put("action", "next")
            putJsonArray("messages") {
                addJsonObject {
                    put("id", promptId)
                    putJsonObject("author") { put("role", "user") }
                    put("create_time", nowSeconds)
                    putJsonObject("content") {
                        put("content_type", "text")
                        putJsonArray("parts") { add(prompt) }
                    }
                    putJsonObject("metadata") {
                        putJsonObject("automation_creation_attribution") {
                            put("origin", "conversation")
                            put("flow_id", promptId)
                        }
                        putJsonArray("system_hints") { add("picture_v2") }
                    }
                    put("channel", JsonNull)
                    put("recipient", "all")
                    put("status", "finished_successfully")
                    put("end_turn", JsonNull)
                    put("update_time", JsonNull)
                    put("weight", 1)
                }
            }
            put("model", "auto")
            put("parent_message_id", "client-created-root")
            put("timezone", timezoneName)
            put("timezone_offset_min", timezoneOffsetMin)
            put("is_do_not_remember", false)
            putJsonArray("system_hints") { add("picture_v2") }
            putJsonArray("local_function_names") { add("local.continue_in_work") }
            putJsonArray("supported_encodings") { add("v1") }
            putJsonArray("genui_state_snapshots") {}
            put("client_prepare_state", "success")
            put("stream", true)
            putJsonObject("client_contextual_info") {
                put("app_name", "chatgpt.com")
                put("app_surface", "codex_browser")
                put("has_web_push_capabilities", true)
                put("web_push_notification_permission", "default")
            }
        }.toString()
        val streamHeaders = LinkedHashMap<String, String>().apply {
            putAll(sentinel)
            putAll(webHeaders)
            put("Accept", "text/event-stream")
            put("x-openai-web-sse-compression", "identity")
            if (conduitToken.isNotBlank()) put("x-conduit-token", conduitToken)
        }
        val connection = open(
            "/backend-api/f/conversation",
            "POST",
            conversationBody,
            streamHeaders,
            connectTimeoutMs = 20_000,
            readTimeoutMs = 120_000,
        )
        var conversationId: String? = null
        val pointers = LinkedHashSet<String>()
        val assistantText = StringBuilder()
        try {
            val status = connection.responseCode
            if (status >= 400) throw errorFrom(connection)
            val reader = BufferedReader(InputStreamReader(connection.inputStream, Charsets.UTF_8))
            val data = StringBuilder()
            var hasData = false
            fun consume(payload: String) {
                val trimmed = payload.trim()
                if (trimmed.isEmpty() || trimmed == "v1") return
                runCatching { json.parseToJsonElement(trimmed).jsonObject }.getOrNull()?.let { root ->
                    if (conversationId == null) {
                        conversationId = (root["conversation_id"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                            ?: ((root["v"] as? JsonObject)?.get("conversation_id") as? JsonPrimitive)?.takeIf { it.isString }?.content
                    }
                    if (conversationId == null) {
                        conversationId = Regex("\"conversation_id\"\\s*:\\s*\"([^\"]+)\"").find(trimmed)?.groupValues?.get(1)
                    }
                    val message = root["message"] as? JsonObject
                    if (message != null) {
                        val role = ((message["author"] as? JsonObject)?.get("role") as? JsonPrimitive)?.content
                        if (role == "assistant") {
                            val parts = (message["content"] as? JsonObject)?.get("parts") as? JsonArray
                            val text = parts?.joinToString("") { part ->
                                (part as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()
                            }.orEmpty()
                            if (text.isNotBlank() && !assistantText.endsWith(text)) assistantText.append(text)
                        }
                    }
                    val op = (root["o"] as? JsonPrimitive)?.content
                    val path = (root["p"] as? JsonPrimitive)?.content.orEmpty()
                    val value = (root["v"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                    if (op == "append" && path.startsWith("/message/content/parts/") && value != null) {
                        assistantText.append(value)
                    }
                }
                ChatGptParsing.findGeneratedImagePointers(trimmed, requireGeneration = true).forEach(pointers::add)
            }
            while (true) {
                coroutineContext.ensureActive()
                val line = reader.readLine() ?: break
                when {
                    line.isEmpty() -> if (hasData) {
                        consume(data.toString())
                        data.setLength(0)
                        hasData = false
                    }
                    line.startsWith(":") -> Unit
                    line.startsWith("data:") -> {
                        if (hasData) data.append('\n')
                        data.append(line.removePrefix("data:").removePrefix(" "))
                        hasData = true
                    }
                    else -> Unit
                }
            }
            if (hasData) consume(data.toString())
        } finally {
            connection.disconnect()
        }

        // Some image turns finish asynchronously; poll the conversation for the tool image message.
        if (pointers.isEmpty() && conversationId != null) {
            repeat(20) { attempt ->
                if (pointers.isNotEmpty()) return@repeat
                if (attempt > 0) kotlinx.coroutines.delay(1_500)
                runCatching {
                    val raw = requestText(
                        "/backend-api/conversations/$conversationId?num_turns=10&include_has_versions=true",
                        "GET",
                        headers = webHeaders + mapOf("Accept" to "application/json"),
                    )
                    ChatGptParsing.findGeneratedImagePointers(raw, requireGeneration = true).forEach(pointers::add)
                }
            }
        }
        val pointer = pointers.firstOrNull() ?: run {
            val reply = assistantText.toString().trim().take(500)
            val message = if (reply.isNotEmpty()) {
                L10n.t(
                    "ChatGPT 没有返回图片，回复内容：$reply",
                    "ChatGPT 沒有回傳圖片，回覆內容：$reply",
                    "ChatGPT did not return an image. Reply: $reply",
                )
            } else {
                L10n.t("ChatGPT 没有返回图片（可能需要稍后再试或额度已用完）", "ChatGPT 沒有回傳圖片（可能需要稍後再試或額度已用完）", "ChatGPT returned no image (try again later or your image quota may be used up)")
            }
            throw ChatGptApiException(502, "no_image", message)
        }
        downloadGeneratedAsset(pointer, conversationId, webHeaders)
    }

    private fun downloadGeneratedAsset(pointer: String, conversationId: String?, extraHeaders: Map<String, String>): ByteArray {
        val fileId = ChatGptParsing.assetFileId(pointer)
            ?: throw ChatGptApiException(502, "bad_pointer", L10n.t("图片资源标识无效", "圖片資源識別無效", "Generated image pointer is invalid"))
        val encoded = URLEncoder.encode(fileId, "UTF-8")
        val query = if (conversationId.isNullOrBlank()) "" else "&conversation_id=${URLEncoder.encode(conversationId, "UTF-8")}"
        val raw = requestText(
            "/backend-api/files/download/$encoded?download_intent=false&inline=true$query",
            "GET",
            headers = extraHeaders + mapOf("Accept" to "*/*"),
        )
        val parsed = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
        val downloadUrl = (parsed?.get("download_url") as? JsonPrimitive)?.takeIf { it.isString }?.content
            ?: (parsed?.get("url") as? JsonPrimitive)?.takeIf { it.isString }?.content
            ?: throw ChatGptApiException(502, "no_download_url", L10n.t("无法获取生成图片的下载地址", "無法取得生成圖片的下载位址", "Could not get the generated image download URL"))
        val target = if (downloadUrl.startsWith("http://") || downloadUrl.startsWith("https://")) downloadUrl else baseUrl + downloadUrl
        val connection = openAbsolute(target, extraHeaders + mapOf("Accept" to "image/*,*/*"))
        try {
            val status = connection.responseCode
            if (status >= 400) throw errorFrom(connection)
            return connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }

    private fun openAbsolute(url: String, headers: Map<String, String>): HttpURLConnection {
        val creds = requireCredentials()
        val target = URL(url)
        val connection = (if (proxy() != null) target.openConnection(proxy()) else target.openConnection()) as HttpURLConnection
        connection.requestMethod = "GET"
        connection.connectTimeout = 30_000
        connection.readTimeout = 120_000
        connection.instanceFollowRedirects = false
        connection.useCaches = false
        for ((key, value) in baseHeaders(creds)) connection.setRequestProperty(key, value)
        for ((key, value) in headers) connection.setRequestProperty(key, value)
        return connection
    }

    fun streamConversation(
        conversationId: String?,
        parentMessageId: String?,
        prompt: String,
        model: String,
        historyDisabled: Boolean = false,
        history: List<ChatGptMessage> = emptyList(),
    ): Flow<ChatGptStreamEvent> = flow {
        val sentinel = freshSentinelHeaders()
        val nowSeconds = System.currentTimeMillis() / 1000.0
        val timezoneOffsetMin = -TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60000
        val historyIds = history.map { UUID.randomUUID().toString() }
        val promptId = UUID.randomUUID().toString()
        val body = buildJsonObject {
            put("action", "next")
            putJsonArray("messages") {
                if (historyDisabled) {
                    history.forEachIndexed { index, message ->
                        addJsonObject {
                            put("id", historyIds[index])
                            putJsonObject("author") { put("role", message.role) }
                            put("create_time", nowSeconds - (history.size - index))
                            putJsonObject("content") {
                                put("content_type", "text")
                                putJsonArray("parts") { add(message.text) }
                            }
                            putJsonObject("metadata") {}
                            put("status", "finished_successfully")
                        }
                    }
                }
                addJsonObject {
                    put("id", promptId)
                    putJsonObject("author") { put("role", "user") }
                    put("create_time", nowSeconds)
                    putJsonObject("content") {
                        put("content_type", "text")
                        putJsonArray("parts") { add(prompt) }
                    }
                    putJsonObject("metadata") {}
                    put("status", "finished_successfully")
                }
            }
            if (historyDisabled) {
                // Temporary chats are never persisted: follow-ups reuse the ephemeral
                // conversation_id + parent id with history_and_training_disabled=true.
                put("parent_message_id", historyIds.lastOrNull() ?: parentMessageId ?: "client-created-root")
                if (!conversationId.isNullOrBlank()) put("conversation_id", conversationId)
            } else {
                put("parent_message_id", parentMessageId ?: "client-created-root")
                if (!conversationId.isNullOrBlank()) put("conversation_id", conversationId)
            }
            put("model", model)
            put("timezone_offset_min", timezoneOffsetMin)
            put("history_and_training_disabled", historyDisabled)
            putJsonObject("conversation_mode") { put("kind", "primary_assistant") }
            put("force_paragen", false)
            put("force_rate_limit", false)
            put("websocket_request_id", UUID.randomUUID().toString())
            put("stream", true)
            putJsonObject("client_contextual_info") {
                put("is_dark_mode", true)
                put("time_since_loaded", 50)
                put("page_height", 950)
                put("page_width", 1600)
                put("pixel_ratio", 1.25)
                put("screen_height", 1080)
                put("screen_width", 1920)
                put("app_name", "chatgpt.com")
            }
        }.toString()
        val connection = open(
            "/backend-api/conversation",
            "POST",
            body,
            sentinel + mapOf("Accept" to "text/event-stream"),
            connectTimeoutMs = 20_000,
            readTimeoutMs = 120_000,
        )
        try {
            val status = connection.responseCode
            if (status >= 400) throw errorFrom(connection)
            val reader = BufferedReader(InputStreamReader(connection.inputStream, Charsets.UTF_8))
            val data = StringBuilder()
            var hasData = false
            while (true) {
                coroutineContext.ensureActive()
                val line = reader.readLine() ?: break
                when {
                    line.isEmpty() -> {
                        if (hasData) {
                            val event = ChatGptParsing.parseSsePayload(data.toString().trim())
                            if (event != ChatGptStreamEvent.Ignore) emit(event)
                            data.setLength(0)
                            hasData = false
                            if (event == ChatGptStreamEvent.Done) break
                        }
                    }

                    line.startsWith(":") -> Unit
                    line.startsWith("data:") -> {
                        if (hasData) data.append('\n')
                        data.append(line.removePrefix("data:").removePrefix(" "))
                        hasData = true
                    }

                    else -> Unit
                }
            }
            if (hasData) {
                val event = ChatGptParsing.parseSsePayload(data.toString().trim())
                if (event != ChatGptStreamEvent.Ignore) emit(event)
            }
        } finally {
            connection.disconnect()
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun <T> flowOnIo(block: suspend () -> T): T = kotlinx.coroutines.withContext(Dispatchers.IO) { block() }
}
