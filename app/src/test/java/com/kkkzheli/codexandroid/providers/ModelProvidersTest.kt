// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.providers

import org.junit.Assert.assertEquals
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
}
