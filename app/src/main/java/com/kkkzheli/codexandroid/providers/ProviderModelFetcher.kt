// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.providers

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URI
import java.net.URL
import java.net.URLEncoder

data class RemoteModelInfo(
    val id: String,
    val displayName: String? = null,
    val efforts: List<String> = emptyList(),
    val defaultEffort: String? = null,
    val contextWindow: Int? = null,
    val outputModalities: List<String> = emptyList(),
)

class ProviderModelFetchException(message: String, val statusCode: Int? = null) : Exception(message)

internal data class ModelFetchHttpResult(val status: Int, val body: String)

/**
 * Queries the vendor's model-list endpoint so the editor can fill current chat model IDs.
 * Works for Anthropic Messages (`GET /v1/models`, paginated), OpenAI-compatible endpoints
 * (`GET {base}/models`), Zhipu (`models[].slug`), DashScope (`output.models[].model`) and
 * OpenRouter (`data[].id` plus modality metadata).
 */
object ProviderModelFetcher {
    const val ANTHROPIC_VERSION = "2023-06-01"
    const val MAX_FILL_MODELS = 30
    private const val MAX_ANTHROPIC_PAGES = 8

    private val EXCLUDED_MODEL_TOKENS = setOf(
        "embed", "embedding", "embeddings", "tts", "asr", "whisper", "speech", "audio",
        "realtime", "transcribe", "transcription", "moderation", "rerank", "image", "images",
        "imagen", "video", "videos", "veo", "sora", "dall", "dalle", "music", "voice", "ocr",
        "guard", "safety", "classifier",
    )

    internal fun modelsEndpoint(format: ProviderFormat, baseUrl: String): String {
        val raw = baseUrl.trim().trimEnd('/')
        if (raw.isEmpty()) throw ProviderModelFetchException("Base URL is empty")
        if (format == ProviderFormat.ANTHROPIC) {
            var root = raw
            for (suffix in listOf("/v1/messages", "/messages", "/v1")) {
                if (root.endsWith(suffix)) {
                    root = root.dropLast(suffix.length).trimEnd('/')
                    break
                }
            }
            return "$root/v1/models"
        }
        var root = raw
        for (suffix in listOf("/chat/completions", "/responses")) {
            if (root.endsWith(suffix)) {
                root = root.dropLast(suffix.length).trimEnd('/')
                break
            }
        }
        return "$root/models"
    }

    internal fun headers(format: ProviderFormat, apiKey: String): Map<String, String> = buildMap {
        put("Accept", "application/json")
        put("User-Agent", "kkkzheli-codex-android-models")
        if (format == ProviderFormat.ANTHROPIC) {
            if (apiKey.isNotBlank()) put("x-api-key", apiKey)
            put("anthropic-version", ANTHROPIC_VERSION)
        } else if (apiKey.isNotBlank()) {
            put("Authorization", "Bearer $apiKey")
        }
    }

    fun fetch(
        format: ProviderFormat,
        baseUrl: String,
        apiKey: String,
        proxyUrl: String? = null,
        connectTimeoutMs: Int = 15_000,
        readTimeoutMs: Int = 30_000,
    ): List<RemoteModelInfo> = try {
        fetchWith(format, baseUrl, apiKey) { url, requestHeaders ->
            defaultGet(url, requestHeaders, proxyUrl, apiKey, connectTimeoutMs, readTimeoutMs)
        }
    } catch (e: ProviderModelFetchException) {
        throw e
    } catch (t: Throwable) {
        throw ProviderModelFetchException(redact("Network error: ${t.message ?: t.javaClass.simpleName}", apiKey))
    }

    /**
     * Merges a remote model list into a provider's configured models: still-available existing
     * models stay first (preserving the user's default), then new remote chat models, then any
     * manual IDs the endpoint did not list (kept last so nothing the user typed disappears).
     */
    fun mergeForSync(
        existingIds: List<String>,
        remote: List<RemoteModelInfo>,
        max: Int = 40,
    ): List<String> {
        if (max <= 0) return emptyList()
        val selected = selectForFill(remote, existingIds, emptyList(), max)
        val merged = LinkedHashSet<String>()
        selected.forEach { merged += it.id }
        existingIds.forEach { id -> if (id.isNotBlank() && merged.size < max) merged += id.trim() }
        return merged.toList()
    }

    internal fun fetchWith(
        format: ProviderFormat,
        baseUrl: String,
        apiKey: String,
        get: (String, Map<String, String>) -> ModelFetchHttpResult,
    ): List<RemoteModelInfo> {
        val endpoint = modelsEndpoint(format, baseUrl)
        val requestHeaders = headers(format, apiKey)
        if (format == ProviderFormat.ANTHROPIC) {
            val collected = mutableListOf<RemoteModelInfo>()
            var afterId: String? = null
            var pages = 0
            while (pages < MAX_ANTHROPIC_PAGES) {
                val url = buildString {
                    append(endpoint)
                    append(if ('?' in endpoint) '&' else '?')
                    append("limit=1000")
                    if (afterId != null) append("&after_id=").append(URLEncoder.encode(afterId, "UTF-8"))
                }
                val result = get(url, requestHeaders)
                val root = parseObject(result.body)
                    ?: throw ProviderModelFetchException("Invalid JSON response from provider")
                val pageModels = parseModelsFromRoot(root)
                collected += pageModels
                val hasMore = (root["has_more"] as? JsonPrimitive)?.booleanOrNull == true
                val lastId = root.str("last_id")?.trim()?.takeIf { it.isNotEmpty() }
                    ?: pageModels.lastOrNull()?.id
                if (!hasMore || lastId == null || lastId == afterId) break
                afterId = lastId
                pages += 1
            }
            return collected.distinctBy { it.id }
        }
        val result = get(endpoint, requestHeaders)
        if (parseObject(result.body) == null) {
            throw ProviderModelFetchException("Invalid JSON response from provider")
        }
        return parseModels(format, result.body).distinctBy { it.id }
    }

    internal fun parseModels(format: ProviderFormat, body: String): List<RemoteModelInfo> {
        val root = parseObject(body) ?: return emptyList()
        return parseModelsFromRoot(root)
    }

    private fun parseModelsFromRoot(root: JsonObject): List<RemoteModelInfo> {
        val arrays = mutableListOf<JsonArray>()
        (root["data"] as? JsonArray)?.let { arrays += it }
        (root["models"] as? JsonArray)?.let { arrays += it }
        ((root["output"] as? JsonObject)?.get("models") as? JsonArray)?.let { arrays += it }
        ((root["result"] as? JsonObject)?.get("models") as? JsonArray)?.let { arrays += it }
        val models = mutableListOf<RemoteModelInfo>()
        for (element in arrays.flatten()) {
            val obj = element as? JsonObject ?: continue
            val rawId = obj.str("id")?.trim()?.takeIf { it.isNotEmpty() }
                ?: obj.str("slug")?.trim()?.takeIf { it.isNotEmpty() }
                ?: obj.str("model")?.trim()?.takeIf { it.isNotEmpty() }
                ?: obj.str("name")?.trim()?.takeIf { it.isNotEmpty() && !it.contains(' ') }
                ?: continue
            val id = rawId.removePrefix("models/").trim()
            if (id.isEmpty()) continue
            val display = obj.str("display_name")?.trim()?.takeIf { it.isNotEmpty() }
                ?: obj.str("name")?.trim()?.takeIf { it.isNotEmpty() && it != id }
            val effort = obj["effort"] as? JsonObject
            val effortLevels = (effort?.get("supported_levels") as? JsonArray)
                ?: (obj["supported_efforts"] as? JsonArray)
                ?: ((obj["reasoning"] as? JsonObject)?.get("supported_efforts") as? JsonArray)
            val efforts = effortLevels?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.lowercase() }
                ?.filter { it.isNotBlank() }
                .orEmpty()
            val defaultEffort = effort?.str("default_level")?.lowercase()
                ?: obj.str("default_effort")?.lowercase()
            val contextWindow = intField(obj, "context_window")
                ?: intField(obj, "context_length")
                ?: intField(obj, "max_input_tokens")
            val architecture = obj["architecture"] as? JsonObject
            val modalities = ((architecture?.get("output_modalities") as? JsonArray)
                ?: (obj["output_modalities"] as? JsonArray))
                ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.lowercase() }
                .orEmpty()
            models += RemoteModelInfo(
                id = id,
                displayName = display,
                efforts = efforts.distinct(),
                defaultEffort = defaultEffort,
                contextWindow = contextWindow,
                outputModalities = modalities.distinct(),
            )
        }
        return models.distinctBy { it.id }
    }

    fun isChatModel(model: RemoteModelInfo): Boolean {
        if (model.outputModalities.isNotEmpty() && "text" !in model.outputModalities) return false
        val id = model.id.lowercase()
        val tokens = id.split('/', ':', '-', '_', '.', ' ')
        if (tokens.any { token -> token in EXCLUDED_MODEL_TOKENS || token.startsWith("embed") }) return false
        return !id.contains("embed") &&
            !id.contains("dall-e") &&
            !id.contains("gpt-image") &&
            !id.contains("imagen") &&
            !id.contains("whisper") &&
            !id.contains("moderation") &&
            !id.contains("rerank") &&
            !id.contains("-tts") &&
            !id.contains("tts-") &&
            !id.contains("sora") &&
            !id.contains("veo-")
    }

    /** Keeps template/current IDs first when the vendor still offers them, then adds new chat models. */
    fun selectForFill(
        remote: List<RemoteModelInfo>,
        existingIds: List<String>,
        templateIds: List<String>,
        max: Int = MAX_FILL_MODELS,
    ): List<RemoteModelInfo> {
        val chat = remote.filter { isChatModel(it) }.distinctBy { it.id }
        if (chat.isEmpty() || max <= 0) return emptyList()
        val byId = chat.associateBy { it.id }
        val ordered = LinkedHashSet<String>()
        templateIds.forEach { id -> if (id in byId) ordered += id }
        existingIds.forEach { id -> if (id in byId) ordered += id }
        chat.forEach { ordered += it.id }
        return ordered.take(max).mapNotNull { byId[it] }
    }

    internal fun redact(text: String, apiKey: String): String {
        if (apiKey.isBlank() || apiKey.length < 4) return text
        return text.replace(apiKey, "***")
    }

    private fun defaultGet(
        url: String,
        requestHeaders: Map<String, String>,
        proxyUrl: String?,
        apiKey: String,
        connectTimeoutMs: Int = 15_000,
        readTimeoutMs: Int = 30_000,
    ): ModelFetchHttpResult {
        val host = runCatching { URI(url).host }.getOrNull()?.lowercase()
        val loopback = host == "127.0.0.1" || host == "localhost" || host == "::1" || host == "[::1]"
        val proxy = if (loopback) Proxy.NO_PROXY else parseProxy(proxyUrl)
        val connection = (URL(url).openConnection(proxy) as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            instanceFollowRedirects = false
            requestHeaders.forEach { (key, value) -> setRequestProperty(key, value) }
        }
        return try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.use { it.readBytes().toString(Charsets.UTF_8) }
                ?: connection.errorStream?.use { it.readBytes().toString(Charsets.UTF_8) }
                ?: ""
            if (status !in 200..299) {
                throw ProviderModelFetchException(errorMessage(status, body, apiKey), status)
            }
            ModelFetchHttpResult(status, body)
        } finally {
            runCatching { connection.disconnect() }
        }
    }

    private fun errorMessage(status: Int, body: String, apiKey: String): String {
        val parsed = parseObject(body)
        val error = parsed?.get("error")
        val detail = when (error) {
            is JsonObject -> error.str("message") ?: error.str("msg") ?: error.str("type")
            is JsonPrimitive -> error.contentOrNull
            else -> parsed?.str("message") ?: parsed?.str("msg") ?: parsed?.str("detail")
        }?.trim()?.takeIf { it.isNotEmpty() }
            ?: body.trim().replace(Regex("\\s+"), " ").take(300).takeIf { it.isNotEmpty() }
        val text = if (detail != null) "HTTP $status: $detail" else "HTTP $status"
        return redact(text.take(360), apiKey)
    }

    private fun parseObject(body: String): JsonObject? = runCatching {
        Json.parseToJsonElement(body) as? JsonObject
    }.getOrNull()

    private fun intField(obj: JsonObject, key: String): Int? {
        val primitive = obj[key] as? JsonPrimitive ?: return null
        return primitive.intOrNull ?: primitive.contentOrNull?.toDoubleOrNull()?.toInt()
    }

    private fun parseProxy(raw: String?): Proxy {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return Proxy.NO_PROXY
        return runCatching {
            val uri = URI(value)
            val host = uri.host ?: return Proxy.NO_PROXY
            val port = if (uri.port > 0) uri.port else 80
            Proxy(Proxy.Type.HTTP, InetSocketAddress(host, port))
        }.getOrDefault(Proxy.NO_PROXY)
    }
}

private fun JsonObject.str(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

