// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.providers

import com.kkkzheli.codexandroid.protocol.ModelInfo
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/** User-defined OpenAI Responses-compatible model endpoint (e.g. DeepSeek, gateways). */
data class CustomModelProvider(
    val id: String,
    val name: String,
    val baseUrl: String,
    val apiKey: String = "",
    val models: List<String> = emptyList(),
)

object ModelProviders {
    const val OPENAI = "openai"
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

    fun mergeConfig(existing: String?, providers: List<CustomModelProvider>): String {
        val base = stripBlock(existing, CONFIG_BEGIN, CONFIG_END)
        if (providers.isEmpty()) return base.trimEnd().let { if (it.isEmpty()) "" else it + "\n" }
        val block = buildString {
            append(CONFIG_BEGIN).append('\n')
            for (provider in providers) {
                append("[model_providers.${provider.id}]\n")
                append("name = ").append(tomlString(provider.name.trim())).append('\n')
                append("base_url = ").append(tomlString(provider.baseUrl.trim())).append('\n')
                append("env_key = ").append(tomlString(envKey(provider.id))).append('\n')
                append("wire_api = \"responses\"\n")
                append("requires_openai_auth = false\n")
            }
            append(CONFIG_END).append('\n')
        }
        return if (base.isBlank()) block else base.trimEnd() + "\n\n" + block
    }

    fun install(rootfs: File, providers: List<CustomModelProvider>): Result<Unit> = runCatching {
        val dir = File(rootfs, "root/.codex")
        if (!dir.isDirectory && !dir.mkdirs()) error("cannot create ${dir.absolutePath}")
        val file = File(dir, "config.toml")
        val existing = if (file.isFile) runCatching { file.readText(Charsets.UTF_8) }.getOrNull() else null
        file.writeText(mergeConfig(existing, providers), Charsets.UTF_8)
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
                CustomModelProvider(id = id, name = name, baseUrl = str("baseUrl"), apiKey = str("apiKey"), models = models)
            }
        }.getOrDefault(emptyList())
    }

    fun syntheticModels(provider: CustomModelProvider): List<ModelInfo> = provider.models.mapIndexed { index, slug ->
        ModelInfo(
            id = "custom:${provider.id}:$slug",
            model = slug,
            displayName = slug,
            isDefault = index == 0,
            hidden = false,
            defaultReasoningEffort = "",
            supportedReasoningEfforts = emptyList(),
            providerId = provider.id,
        )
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
        val start = existing.indexOf(begin)
        if (start < 0) return existing
        val endIdx = existing.indexOf(end, start)
        if (endIdx < 0) return existing.substring(0, start)
        var after = endIdx + end.length
        while (after < existing.length && (existing[after] == '\r' || existing[after] == '\n')) after++
        return existing.substring(0, start) + existing.substring(after)
    }
}
