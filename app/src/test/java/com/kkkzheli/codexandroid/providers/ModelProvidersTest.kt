// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.providers

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.GZIPOutputStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelProvidersTest {

    @Test
    fun merge_config_writes_responses_provider_and_is_idempotent() {
        val provider = CustomModelProvider(
            id = "deepseek",
            name = "DeepSeek",
            baseUrl = "https://api.deepseek.com/",
            apiKey = "secret-value",
            models = listOf("deepseek-flash", "deepseek-v4-pro"),
        )
        val existing = "# user comment\n[features]\nfoo = true\n"
        val first = ModelProviders.mergeConfig(existing, listOf(provider))
        val second = ModelProviders.mergeConfig(first, listOf(provider))

        assertEquals(first, second)
        assertTrue(first.contains("# user comment"))
        assertTrue(first.contains("[features]"))
        assertEquals(1, Regex("\\[model_providers\\.deepseek]").findAll(first).count())
        assertTrue(first.contains("name = \"DeepSeek\""))
        assertTrue(first.contains("base_url = \"https://api.deepseek.com/\""))
        assertTrue(first.contains("env_key = \"KKKZHELI_PROVIDER_DEEPSEEK_API_KEY\""))
        assertTrue(first.contains("wire_api = \"responses\""))
        // API keys never go into config.toml.
        assertTrue(!first.contains("secret-value"))
    }

    @Test
    fun merge_config_removes_block_when_last_provider_deleted() {
        val provider = CustomModelProvider("deepseek", "DeepSeek", "https://api.deepseek.com/", "k", listOf("m"))
        val withBlock = ModelProviders.mergeConfig("[features]\nfoo = true\n", listOf(provider))
        val removed = ModelProviders.mergeConfig(withBlock, emptyList())
        assertTrue(removed.contains("[features]"))
        assertTrue(!removed.contains("model_providers"))
        assertTrue(!removed.contains("kkkzheli-model-providers"))
    }

    @Test
    fun merge_config_escapes_quotes_and_backslashes() {
        val provider = CustomModelProvider("a", "A \"quoted\" \\ name", "https://x.test/", "", listOf("m"))
        val merged = ModelProviders.mergeConfig(null, listOf(provider))
        assertTrue(merged.contains("name = \"A \\\"quoted\\\" \\\\ name\""))
    }

    @Test
    fun validate_reports_expected_error_codes() {
        assertEquals("name_empty", ModelProviders.validate("deepseek", " ", "https://x.test", listOf("m")))
        assertEquals("id_invalid", ModelProviders.validate("Bad ID", "X", "https://x.test", listOf("m")))
        assertEquals("id_reserved", ModelProviders.validate("openai", "X", "https://x.test", listOf("m")))
        assertEquals("id_reserved", ModelProviders.validate("lmstudio", "X", "https://x.test", listOf("m")))
        assertEquals("base_url_invalid", ModelProviders.validate("x", "X", "ftp://x.test", listOf("m")))
        assertEquals("base_url_invalid", ModelProviders.validate("x", "X", "https://x.test/a b", listOf("m")))
        assertEquals("models_empty", ModelProviders.validate("x", "X", "https://x.test", emptyList()))
        assertNull(ModelProviders.validate("deepseek", "DeepSeek", "https://api.deepseek.com/", listOf("m")))
    }

    @Test
    fun normalize_id_and_parse_models() {
        assertEquals("my-vendor_1", ModelProviders.normalizeId("  My Vendor_1  "))
        assertEquals(listOf("a", "b", "c"), ModelProviders.parseModels(" a, b\nc，a "))
        assertEquals("KKKZHELI_PROVIDER_MY_VENDOR_1_API_KEY", ModelProviders.envKey("my-vendor_1"))
    }

    @Test
    fun env_only_contains_non_blank_keys() {
        val withKey = CustomModelProvider("a", "A", "https://a.test", "k1", listOf("m"))
        val noKey = CustomModelProvider("b", "B", "https://b.test", "", listOf("m"))
        assertEquals(mapOf("KKKZHELI_PROVIDER_A_API_KEY" to "k1"), ModelProviders.envFor(listOf(withKey, noKey)))
    }

    @Test
    fun encode_decode_round_trip() {
        val providers = listOf(
            CustomModelProvider("deepseek", "DeepSeek", "https://api.deepseek.com/", "k", listOf("m1", "m2")),
            CustomModelProvider("gw", "Gateway", "https://gw.test/", "", listOf("m3")),
        )
        assertEquals(providers, ModelProviders.decode(ModelProviders.encode(providers)))
        assertEquals(emptyList<CustomModelProvider>(), ModelProviders.decode("not json"))
        assertEquals(emptyList<CustomModelProvider>(), ModelProviders.decode(null))
    }

    @Test
    fun synthetic_models_are_scoped_to_provider() {
        val provider = CustomModelProvider("deepseek", "DeepSeek", "https://api.deepseek.com/", "", listOf("m1", "m2"))
        val models = ModelProviders.syntheticModels(provider)
        assertEquals(listOf("m1", "m2"), models.map { it.model })
        assertTrue(models.all { it.providerId == "deepseek" })
        assertTrue(models.first().isDefault)
        assertTrue(models.none { it.supportServiceTierForTest() })
    }

    private fun com.kkkzheli.codexandroid.protocol.ModelInfo.supportServiceTierForTest(): Boolean = serviceTiers.isNotEmpty()

    @Test
    fun merge_config_places_catalog_before_all_tables_and_uses_bridge_url_for_anthropic() {
        val anthropic = CustomModelProvider(
            id = "anthropic",
            name = "Anthropic Claude",
            baseUrl = "https://api.anthropic.com",
            apiKey = "secret",
            models = listOf("claude-sonnet-5-6"),
            format = ProviderFormat.ANTHROPIC,
            efforts = listOf("low", "medium", "high", "max"),
            defaultEffort = "high",
            contextWindow = 1_000_000,
        )
        val existing = "# phone block\n[mcp_servers.android_phone]\ncommand = \"/usr/bin/python3\"\n"
        val merged = ModelProviders.mergeConfig(existing, listOf(anthropic), bridgePort = 43123)
        val catalogLine = merged.indexOf("model_catalog_json")
        val firstTable = merged.indexOf("[")
        assertTrue(catalogLine in 1 until firstTable)
        assertTrue(merged.contains("model_catalog_json = \"/root/.codex/${ModelProviders.CATALOG_FILE}\""))
        assertTrue(merged.contains("base_url = \"http://127.0.0.1:43123/proxy/anthropic\""))
        assertTrue(merged.contains("supports_websockets = false"))
        assertTrue(merged.contains("wire_api = \"responses\""))
        assertFalse(merged.contains("secret"))
        assertEquals(merged, ModelProviders.mergeConfig(merged, listOf(anthropic), bridgePort = 43123))
    }

    @Test
    fun parse_model_efforts_and_context_round_trip_and_legacy_defaults() {
        val provider = CustomModelProvider(
            id = "gemini",
            name = "Google Gemini",
            baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
            apiKey = "k",
            models = listOf("gemini-3.5-flash"),
            format = ProviderFormat.OPENAI_CHAT,
            efforts = listOf("minimal", "low", "medium", "high"),
            defaultEffort = "high",
            contextWindow = 1_048_576,
        )
        assertEquals(listOf(provider), ModelProviders.decode(ModelProviders.encode(listOf(provider))))
        val legacy = ModelProviders.decode("[{\"id\":\"old\",\"name\":\"Old\",\"baseUrl\":\"https://old.test\",\"apiKey\":\"\",\"models\":[\"m\"]}]")
        assertEquals(1, legacy.size)
        assertEquals(ProviderFormat.RESPONSES, legacy[0].format)
        assertEquals(DEFAULT_PROVIDER_EFFORTS, legacy[0].efforts)
        assertEquals("medium", legacy[0].defaultEffort)
        assertEquals(0, legacy[0].contextWindow)
        val legacyNone = ModelProviders.decode("[{\"id\":\"deepseek\",\"name\":\"DeepSeek\",\"baseUrl\":\"https://api.deepseek.com\",\"apiKey\":\"\",\"models\":[\"deepseek-flash\"],\"format\":\"responses\",\"efforts\":[\"none\",\"low\",\"high\",\"max\"],\"defaultEffort\":\"high\"}]")
        assertEquals(listOf("low", "high", "max"), legacyNone[0].efforts)
        assertEquals("high", legacyNone[0].defaultEffort)
    }

    @Test
    fun synthetic_models_carry_provider_reasoning_efforts() {
        val provider = CustomModelProvider(
            id = "deepseek",
            name = "DeepSeek",
            baseUrl = "https://api.deepseek.com",
            models = listOf("deepseek-flash", "deepseek-v4-pro"),
            efforts = listOf("none", "low", "high", "max"),
            defaultEffort = "high",
        )
        val models = ModelProviders.syntheticModels(provider)
        assertEquals(listOf("low", "high", "max"), models[0].supportedReasoningEfforts)
        assertEquals("high", models[0].defaultReasoningEffort)
        assertEquals("high", models[1].defaultReasoningEffort)
        assertTrue(models[0].isDefault)
        assertFalse(models[1].isDefault)
    }

    @Test
    fun catalog_merges_official_models_with_hidden_custom_metadata() {
        val base = """{"models":[{"slug":"gpt-6-luna","display_name":"GPT-6-Luna","supported_reasoning_levels":[],"shell_type":"unified_exec","visibility":"list","supported_in_api":true,"priority":1,"support_verbosity":false,"default_verbosity":null,"apply_patch_tool_type":null,"truncation_policy":{"mode":"tokens","limit":10000},"experimental_supported_tools":[],"model_messages":{"instructions_template":"official prompt"}}]}"""
        val provider = CustomModelProvider(
            id = "deepseek",
            name = "DeepSeek",
            baseUrl = "https://api.deepseek.com",
            models = listOf("deepseek-flash", "gpt-6-luna"),
            efforts = listOf("low", "high"),
            defaultEffort = "high",
            contextWindow = 1_000_000,
        )
        val catalog = ModelProviders.buildCatalog(base, """{"models":[{"slug":"bundled"}]}""", "fallback prompt", listOf(provider))
        val root = Json.parseToJsonElement(catalog!!) as JsonObject
        val models = root["models"] as JsonArray
        assertEquals(2, models.size)
        val slugs = models.map { ((it as JsonObject)["slug"] as JsonPrimitive).content }
        assertEquals(listOf("gpt-6-luna", "deepseek-flash"), slugs)
        val custom = models[1] as JsonObject
        assertEquals("none", (custom["visibility"] as JsonPrimitive).content)
        assertEquals(true, (custom["supported_in_api"] as JsonPrimitive).content.toBoolean())
        assertEquals("unified_exec", (custom["shell_type"] as JsonPrimitive).content)
        assertEquals("freeform", (custom["apply_patch_tool_type"] as JsonPrimitive).content)
        assertEquals("high", (custom["default_reasoning_level"] as JsonPrimitive).content)
        assertEquals(listOf("low", "high"), (custom["supported_reasoning_levels"] as JsonArray).map { (((it as JsonObject)["effort"]) as JsonPrimitive).content })
        assertEquals(1_000_000L, (custom["context_window"] as JsonPrimitive).content.toLong())
        val messages = custom["model_messages"] as JsonObject
        assertEquals("fallback prompt", (messages["instructions_template"] as JsonPrimitive).content)
        assertTrue(catalog.contains("official prompt"))
    }

    @Test
    fun catalog_falls_back_to_bundled_when_cache_missing_and_extracts_legacy_instructions() {
        val bundled = """{"models":[{"slug":"gpt-bundled","display_name":"Bundled","base_instructions":"legacy prompt","supported_reasoning_levels":[],"shell_type":"unified_exec","visibility":"list","supported_in_api":true,"priority":1,"support_verbosity":false,"default_verbosity":null,"apply_patch_tool_type":null,"truncation_policy":{"mode":"tokens","limit":10000},"experimental_supported_tools":[]}]}"""
        val provider = CustomModelProvider("kimi", "Kimi", "https://api.moonshot.cn/v1", models = listOf("kimi-k3"))
        val catalog = ModelProviders.buildCatalog("not json", bundled, null, listOf(provider))!!
        val root = Json.parseToJsonElement(catalog) as JsonObject
        val models = root["models"] as JsonArray
        val custom = models[1] as JsonObject
        assertEquals("kimi-k3", (custom["slug"] as JsonPrimitive).contentOrNull)
        assertEquals("legacy prompt", (((custom["model_messages"] as JsonObject)["instructions_template"]) as JsonPrimitive).content)
        assertNull(ModelProviders.buildCatalog(null, null, "prompt", emptyList()))
    }

    @Test
    fun install_writes_catalog_file_and_config_without_api_key() {
        val rootfs = Files.createTempDirectory("codex-rootfs").toFile()
        try {
            val codexDir = File(rootfs, "root/.codex").apply { mkdirs() }
            File(codexDir, "models_cache.json").writeText("""{"models":[{"slug":"gpt-6-luna","display_name":"GPT-6-Luna","model_messages":{"instructions_template":"official"},"supported_reasoning_levels":[],"shell_type":"unified_exec","visibility":"list","supported_in_api":true,"priority":1,"support_verbosity":false,"default_verbosity":null,"apply_patch_tool_type":null,"truncation_policy":{"mode":"tokens","limit":10000},"experimental_supported_tools":[]}]}""")
            val provider = CustomModelProvider("anthropic", "Anthropic", "https://api.anthropic.com", "sk-secret", listOf("claude-sonnet-5-6"), ProviderFormat.ANTHROPIC)
            ModelProviders.install(
                rootfs,
                listOf(provider),
                bridgePort = 40123,
                baseInstructions = "instructions",
                activeProviderId = "anthropic",
            ).getOrThrow()
            val catalog = File(codexDir, ModelProviders.CATALOG_FILE).readText()
            assertTrue(catalog.contains("claude-sonnet-5-6"))
            assertTrue(catalog.contains("instructions"))
            val config = File(codexDir, "config.toml").readText()
            assertTrue(config.contains("model_catalog_json = \"/root/.codex/kkkzheli-model-catalog.json\""))
            assertTrue(config.contains("http://127.0.0.1:40123/proxy/anthropic"))
            assertFalse(config.contains("sk-secret"))
            // Removing all providers clears the catalog reference.
            ModelProviders.install(rootfs, emptyList(), bridgePort = 40123, activeProviderId = ModelProviders.OPENAI).getOrThrow()
            val cleared = File(codexDir, "config.toml").readText()
            assertFalse(cleared.contains("model_catalog_json"))
            assertFalse(cleared.contains("model_providers"))
        } finally {
            rootfs.deleteRecursively()
        }
    }

    @Test
    fun install_omits_static_catalog_when_chatgpt_is_active() {
        val rootfs = Files.createTempDirectory("codex-rootfs").toFile()
        try {
            val codexDir = File(rootfs, "root/.codex").apply { mkdirs() }
            File(codexDir, ModelProviders.CATALOG_FILE).writeText("""{"models":[{"slug":"deepseek-flash"}]}""")
            val provider = CustomModelProvider("deepseek", "DeepSeek", "https://api.deepseek.com/", models = listOf("deepseek-flash"))
            ModelProviders.install(
                rootfs,
                listOf(provider),
                bridgePort = 40123,
                bundledModelsJson = """{"models":[{"slug":"gpt-6-luna"}]}""",
                baseInstructions = "instructions",
                activeProviderId = ModelProviders.OPENAI,
            ).getOrThrow()
            val config = File(codexDir, "config.toml").readText()
            assertFalse(config.contains("model_catalog_json"))
            assertTrue(config.contains("[model_providers.deepseek]"))
            assertFalse(File(codexDir, ModelProviders.CATALOG_FILE).exists())
        } finally {
            rootfs.deleteRecursively()
        }
    }

    @Test
    fun gzip_compressed_bundled_catalog_is_decoded() {
        val json = """{"models":[{"slug":"gpt-bundled"}]}"""
        val compressed = ByteArrayOutputStream().also { out ->
            GZIPOutputStream(out).use { gz -> gz.write(json.toByteArray(Charsets.UTF_8)) }
        }.toByteArray()
        val decoded = ModelProviders.decodeAssetText(compressed)
        assertEquals(json, decoded)
        assertEquals("plain text", ModelProviders.decodeAssetText("plain text".toByteArray(Charsets.UTF_8)))
    }
}
