// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.providers

import com.kkkzheli.codexandroid.protocol.ModelInfo
import java.io.File
import java.util.zip.GZIPInputStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/** Wire format used by a custom provider. Non-Responses formats are translated by ProviderBridgeServer. */
enum class ProviderFormat(val storageKey: String) {
    RESPONSES("responses"),
    ANTHROPIC("anthropic"),
    OPENAI_CHAT("openai-chat");

    companion object {
        fun fromKey(key: String?): ProviderFormat =
            entries.firstOrNull { it.storageKey == key?.trim()?.lowercase() } ?: RESPONSES
    }
}

val DEFAULT_PROVIDER_EFFORTS = listOf("low", "medium", "high")
const val DEFAULT_PROVIDER_EFFORT = "medium"
val KNOWN_PROVIDER_EFFORTS = listOf("minimal", "low", "medium", "high", "xhigh", "max")

/** User-defined model endpoint (Responses direct, Anthropic Messages, or OpenAI-compatible chat). */
data class CustomModelProvider(
    val id: String,
    val name: String,
    val baseUrl: String,
    val apiKey: String = "",
    val models: List<String> = emptyList(),
    val format: ProviderFormat = ProviderFormat.RESPONSES,
    val efforts: List<String> = DEFAULT_PROVIDER_EFFORTS,
    val defaultEffort: String = DEFAULT_PROVIDER_EFFORT,
    val contextWindow: Int = 0,
)

/** Everything the provider editor submits. */
data class ProviderDraft(
    val editingId: String? = null,
    val name: String = "",
    val id: String = "",
    val baseUrl: String = "",
    val apiKey: String = "",
    val modelsText: String = "",
    val format: ProviderFormat = ProviderFormat.RESPONSES,
    val efforts: List<String> = DEFAULT_PROVIDER_EFFORTS,
    val defaultEffort: String = DEFAULT_PROVIDER_EFFORT,
    val contextWindow: Int = 0,
)

object ModelProviders {
    const val OPENAI = "openai"
    const val CATALOG_FILE = "kkkzheli-model-catalog.json"
    const val CATALOG_GUEST_PATH = "/root/.codex/$CATALOG_FILE"
    private const val CATALOG_BEGIN = "# kkkzheli-model-catalog begin"
    private const val CATALOG_END = "# kkkzheli-model-catalog end"
    private val RESERVED_IDS = setOf(
        OPENAI, "ollama", "lmstudio", "amazon-bedrock", "amazon-bedrock-runtime", "gcp",
    )
    private const val CONFIG_BEGIN = "# kkkzheli-model-providers begin"
    private const val CONFIG_END = "# kkkzheli-model-providers end"

    fun normalizeId(input: String): String = input.trim().lowercase()
        .replace(Regex("[^a-z0-9_-]+"), "-")
        .trim('-')
        .take(32)

    fun isReserved(id: String): Boolean = id in RESERVED_IDS

    fun envKey(id: String): String =
        "KKKZHELI_PROVIDER_" + id.uppercase().replace(Regex("[^A-Z0-9]+"), "_") + "_API_KEY"

    fun parseModels(text: String): List<String> = text.split(',', '，', '\n', '\r')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()

    fun normalizedEfforts(provider: CustomModelProvider): List<String> {
        val filtered = provider.efforts.map { it.trim().lowercase() }
            .filter { it in KNOWN_PROVIDER_EFFORTS }
            .distinct()
        return filtered.ifEmpty { DEFAULT_PROVIDER_EFFORTS }
    }

    fun normalizedDefaultEffort(provider: CustomModelProvider): String {
        val efforts = normalizedEfforts(provider)
        val wanted = provider.defaultEffort.trim().lowercase()
        if (wanted in efforts) return wanted
        if (DEFAULT_PROVIDER_EFFORT in efforts) return DEFAULT_PROVIDER_EFFORT
        return efforts.first()
    }

    /** Returns a stable error code, or null when the provider is valid. */
    fun validate(id: String, name: String, baseUrl: String, models: List<String>): String? {
        if (name.trim().isEmpty()) return "name_empty"
        if (id.isEmpty() || !id.matches(Regex("[a-z0-9][a-z0-9_-]{0,31}"))) return "id_invalid"
        if (isReserved(id)) return "id_reserved"
        val url = baseUrl.trim()
        if (!url.startsWith("https://", ignoreCase = true) && !url.startsWith("http://", ignoreCase = true)) {
            return "base_url_invalid"
        }
        if (url.any { it.isWhitespace() }) return "base_url_invalid"
        if (models.isEmpty()) return "models_empty"
        return null
    }

    fun envFor(providers: List<CustomModelProvider>): Map<String, String> = buildMap {
        for (provider in providers) {
            if (provider.apiKey.isNotBlank()) put(envKey(provider.id), provider.apiKey)
        }
    }

    // Codex appends "/responses" to the provider base_url, matching a prefixed base URL like /v1.
    fun bridgePath(providerId: String): String = "/proxy/$providerId"

    fun configBaseUrl(provider: CustomModelProvider, bridgePort: Int?): String {
        if (provider.format == ProviderFormat.RESPONSES) return provider.baseUrl.trim()
        require(bridgePort != null && bridgePort in 1..65535) { "bridge port required for ${provider.format.storageKey} provider" }
        return "http://127.0.0.1:$bridgePort${bridgePath(provider.id)}"
    }

    fun mergeConfig(
        existing: String?,
        providers: List<CustomModelProvider>,
        bridgePort: Int? = null,
        includeCatalog: Boolean = providers.isNotEmpty(),
    ): String {
        var base = stripBlock(existing, CATALOG_BEGIN, CATALOG_END)
        base = stripBlock(base, CONFIG_BEGIN, CONFIG_END)
        base = base.lines().filterNot { line ->
            line.trimStart().startsWith("model_catalog_json") && line.contains(CATALOG_FILE)
        }.joinToString("\n").trim()
        if (providers.isEmpty()) return if (base.isBlank()) "" else base + "\n"
        val catalogBlock = if (includeCatalog) buildString {
            append(CATALOG_BEGIN).append('\n')
            append("model_catalog_json = ").append(tomlString(CATALOG_GUEST_PATH)).append('\n')
            append(CATALOG_END).append('\n')
        } else {
            ""
        }
        val providerBlock = buildString {
            append(CONFIG_BEGIN).append('\n')
            for (provider in providers) {
                append("[model_providers.${provider.id}]\n")
                append("name = ").append(tomlString(provider.name.trim())).append('\n')
                append("base_url = ").append(tomlString(configBaseUrl(provider, bridgePort))).append('\n')
                append("env_key = ").append(tomlString(envKey(provider.id))).append('\n')
                append("wire_api = \"responses\"\n")
                append("supports_websockets = false\n")
                append("requires_openai_auth = false\n")
            }
            append(CONFIG_END).append('\n')
        }
        return buildString {
            if (catalogBlock.isNotEmpty()) {
                append(catalogBlock)
                if (base.isNotBlank()) append('\n')
            }
            if (base.isNotBlank()) {
                append(base)
                append("\n\n")
            }
            append(providerBlock)
        }
    }

    fun decodeAssetText(bytes: ByteArray): String {
        val stream = if (bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()) {
            GZIPInputStream(bytes.inputStream())
        } else {
            bytes.inputStream()
        }
        return stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    fun install(
        rootfs: File,
        providers: List<CustomModelProvider>,
        bridgePort: Int? = null,
        bundledModelsJson: String? = null,
        baseInstructions: String? = null,
        activeProviderId: String,
    ): Result<Unit> = runCatching {
        val dir = File(rootfs, "root/.codex")
        if (!dir.isDirectory && !dir.mkdirs()) error("cannot create ${dir.absolutePath}")
        val file = File(dir, "config.toml")
        val existing = if (file.isFile) runCatching { file.readText(Charsets.UTF_8) }.getOrNull() else null
        // model_catalog_json replaces Codex's live cloud catalog for every provider. Keep it
        // only while a custom provider is active; ChatGPT/OpenAI must use the cloud catalog
        // so plan-scoped model additions/removals arrive in real time.
        val usingCustomProvider = activeProviderId != OPENAI && providers.any { it.id == activeProviderId }
        var catalogReady = false
        if (usingCustomProvider) {
            val cacheFile = File(dir, "models_cache.json")
            val cacheText = if (cacheFile.isFile) runCatching { cacheFile.readText(Charsets.UTF_8) }.getOrNull() else null
            val catalog = buildCatalog(cacheText, bundledModelsJson, baseInstructions, providers)
            if (catalog != null) {
                File(dir, CATALOG_FILE).writeText(catalog, Charsets.UTF_8)
                catalogReady = true
            }
        } else {
            runCatching { File(dir, CATALOG_FILE).delete() }
        }
        file.writeText(
            mergeConfig(existing, providers, bridgePort, includeCatalog = catalogReady && usingCustomProvider),
            Charsets.UTF_8,
        )
    }

    /**
     * Builds the static Codex model catalog: official models from the engine cache (or bundled
     * snapshot) plus hidden metadata-only entries for every custom provider model. Because the
     * catalog comes from explicit config, Codex uses it for custom slugs instead of synthetic
     * fallback metadata (which triggered the yellow warning banner).
     */
    fun buildCatalog(
        cacheText: String?,
        bundledJson: String?,
        baseInstructions: String?,
        providers: List<CustomModelProvider>,
    ): String? {
        val baseModels = parseModelArray(cacheText)?.takeIf { it.isNotEmpty() }
            ?: parseModelArray(bundledJson)?.takeIf { it.isNotEmpty() }
            ?: emptyList()
        if (baseModels.isEmpty() && providers.isEmpty()) return null
        val instruction = baseInstructions?.takeIf { it.isNotBlank() }
            ?: extractInstructions(baseModels)
            ?: "You are a coding agent running in the Codex CLI."
        val officialSlugs = baseModels.mapNotNull { (it["slug"] as? JsonPrimitive)?.contentOrNull }.toMutableSet()
        val custom = mutableListOf<JsonObject>()
        var order = 0
        for (provider in providers) {
            val efforts = normalizedEfforts(provider)
            val defaultEffort = normalizedDefaultEffort(provider)
            for (slug in provider.models) {
                val clean = slug.trim()
                if (clean.isEmpty() || !officialSlugs.add(clean)) continue
                custom += customModelInfo(clean, provider, efforts, defaultEffort, instruction, 1000 + order)
                order++
            }
        }
        return buildJsonObject {
            put("models", JsonArray(baseModels + custom))
        }.toString()
    }

    private fun parseModelArray(text: String?): List<JsonObject>? {
        if (text.isNullOrBlank()) return null
        return runCatching {
            val root = Json.parseToJsonElement(text) as? JsonObject ?: return null
            (root["models"] as? JsonArray)?.mapNotNull { it as? JsonObject } ?: return null
        }.getOrNull()
    }

    private fun extractInstructions(models: List<JsonObject>): String? {
        for (model in models) {
            val messages = model["model_messages"] as? JsonObject
            val template = (messages?.get("instructions_template") as? JsonPrimitive)?.contentOrNull
            if (!template.isNullOrBlank()) return template
            val legacy = (model["base_instructions"] as? JsonPrimitive)?.contentOrNull
            if (!legacy.isNullOrBlank()) return legacy
        }
        return null
    }

    private fun customModelInfo(
        slug: String,
        provider: CustomModelProvider,
        efforts: List<String>,
        defaultEffort: String,
        instructions: String,
        priority: Int,
    ): JsonObject = buildJsonObject {
        put("slug", slug)
        put("display_name", slug)
        put("description", "Custom provider: ${provider.name}")
        put("default_reasoning_level", defaultEffort)
        put(
            "supported_reasoning_levels",
            buildJsonArray {
                for (effort in efforts) {
                    add(
                        buildJsonObject {
                            put("effort", effort)
                            put("description", effortDescription(effort))
                        },
                    )
                }
            },
        )
        put("shell_type", "unified_exec")
        put("visibility", "none")
        put("supported_in_api", true)
        put("priority", priority)
        put("availability_nux", JsonNull)
        put("upgrade", JsonNull)
        put("support_verbosity", false)
        put("default_verbosity", JsonNull)
        put("apply_patch_tool_type", "freeform")
        put("web_search_tool_type", "text")
        put("truncation_policy", buildJsonObject { put("mode", "tokens"); put("limit", 10000) })
        put("experimental_supported_tools", JsonArray(emptyList()))
        put("additional_speed_tiers", JsonArray(emptyList()))
        put("service_tiers", JsonArray(emptyList()))
        put("default_reasoning_summary", "auto")
        put("supports_reasoning_summary_parameter", true)
        put("input_modalities", buildJsonArray { add(JsonPrimitive("text")); add(JsonPrimitive("image")) })
        put("use_responses_lite", false)
        if (provider.contextWindow > 0) {
            put("context_window", provider.contextWindow.toLong())
            put("max_context_window", provider.contextWindow.toLong())
        }
        put(
            "model_messages",
            buildJsonObject { put("instructions_template", instructions) },
        )
    }

    fun effortDescription(effort: String): String = when (effort) {
        "none" -> "Disable reasoning"
        "minimal" -> "Fastest responses with minimal reasoning"
        "low" -> "Fast responses with lighter reasoning"
        "medium" -> "Balances speed and reasoning depth for everyday tasks"
        "high" -> "Greater reasoning depth for complex problems"
        "xhigh" -> "Extra high reasoning depth for complex problems"
        "max" -> "Maximum reasoning depth for the hardest problems"
        else -> "$effort reasoning effort"
    }

    fun encode(providers: List<CustomModelProvider>): String = buildJsonArray {
        for (provider in providers) {
            add(
                buildJsonObject {
                    put("id", provider.id)
                    put("name", provider.name)
                    put("baseUrl", provider.baseUrl)
                    put("apiKey", provider.apiKey)
                    put("models", JsonArray(provider.models.map { JsonPrimitive(it) }))
                    put("format", provider.format.storageKey)
                    put("efforts", JsonArray(normalizedEfforts(provider).map { JsonPrimitive(it) }))
                    put("defaultEffort", normalizedDefaultEffort(provider))
                    if (provider.contextWindow > 0) put("contextWindow", provider.contextWindow)
                },
            )
        }
    }.toString()

    fun decode(text: String?): List<CustomModelProvider> {
        if (text.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = Json.parseToJsonElement(text) as? JsonArray ?: return emptyList()
            array.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                fun str(key: String): String = (obj[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
                val id = str("id")
                val name = str("name")
                if (id.isBlank() || name.isBlank()) return@mapNotNull null
                val models = (obj["models"] as? JsonArray)
                    ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                    ?.filter { it.isNotBlank() }
                    ?: emptyList()
                val baseUrl = str("baseUrl")
                val savedFormat = str("format").takeIf { it.isNotBlank() }
                val format = ProviderFormat.fromKey(savedFormat)
                val legacyMatch = if (obj["efforts"] == null && savedFormat == null && format == ProviderFormat.RESPONSES) {
                    ProviderTemplates.all.firstOrNull {
                        !it.isCustom && it.format == ProviderFormat.RESPONSES && it.id == id &&
                            it.baseUrl.trimEnd('/').equals(baseUrl.trim().trimEnd('/'), ignoreCase = true)
                    }
                } else {
                    null
                }
                val efforts = (obj["efforts"] as? JsonArray)
                    ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                    ?.map { it.trim().lowercase() }
                    ?.filter { it in KNOWN_PROVIDER_EFFORTS }
                    ?.distinct()
                    ?.takeIf { it.isNotEmpty() }
                    ?: legacyMatch?.efforts
                    ?: DEFAULT_PROVIDER_EFFORTS
                val defaultEffort = str("defaultEffort").trim().lowercase()
                    .takeIf { it in efforts }
                    ?: legacyMatch?.defaultEffort?.takeIf { it in efforts }
                    ?: DEFAULT_PROVIDER_EFFORT.takeIf { it in efforts }
                    ?: efforts.first()
                CustomModelProvider(
                    id = id,
                    name = name,
                    baseUrl = baseUrl,
                    apiKey = str("apiKey"),
                    models = models,
                    format = format,
                    efforts = efforts,
                    defaultEffort = defaultEffort,
                    contextWindow = (obj["contextWindow"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()?.coerceAtLeast(0)
                        ?: legacyMatch?.contextWindow
                        ?: 0,
                )
            }
        }.getOrDefault(emptyList())
    }

    fun syntheticModels(provider: CustomModelProvider): List<ModelInfo> {
        val efforts = normalizedEfforts(provider)
        val defaultEffort = normalizedDefaultEffort(provider)
        return provider.models.mapIndexed { index, slug ->
            ModelInfo(
                id = "custom:${provider.id}:$slug",
                model = slug,
                displayName = slug,
                isDefault = index == 0,
                hidden = false,
                defaultReasoningEffort = defaultEffort,
                supportedReasoningEfforts = efforts,
                providerId = provider.id,
            )
        }
    }

    fun providerName(providers: List<CustomModelProvider>, id: String): String =
        if (id == OPENAI) "ChatGPT / OpenAI" else providers.firstOrNull { it.id == id }?.name ?: id

    private fun tomlString(value: String): String = buildString {
        append('"')
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
        append('"')
    }

    private fun stripBlock(existing: String?, begin: String, end: String): String {
        if (existing == null) return ""
        var text: String = existing
        while (true) {
            val start = text.indexOf(begin)
            if (start < 0) return text
            val endIdx = text.indexOf(end, start)
            if (endIdx < 0) {
                text = text.substring(0, start)
                continue
            }
            var after = endIdx + end.length
            while (after < text.length && (text[after] == '\r' || text[after] == '\n')) after++
            text = text.substring(0, start) + text.substring(after)
        }
    }
}
