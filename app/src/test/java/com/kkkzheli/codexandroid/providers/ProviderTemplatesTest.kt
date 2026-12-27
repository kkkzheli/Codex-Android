// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.providers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderTemplatesTest {
    @Test
    fun mainstream_templates_are_complete_and_unique() {
        val main = ProviderTemplates.all.filter { !it.isCustom }
        assertTrue(main.size >= 10)
        assertEquals(main.size, main.map { it.key }.distinct().size)
        assertEquals(main.size, main.map { it.id }.distinct().size)
        for (template in main) {
            assertTrue(template.title.isNotBlank())
            assertTrue(template.displayName.isNotBlank())
            assertFalse("reserved id: ${template.id}", ModelProviders.isReserved(template.id))
            assertTrue(template.baseUrl.startsWith("https://"))
            assertTrue(template.models.isNotEmpty())
            assertTrue(template.defaultEffort in template.efforts)
            assertTrue(template.efforts.all { it in KNOWN_PROVIDER_EFFORTS })
            assertFalse("removed reasoning-off level: ${template.key}", "none" in template.efforts)
            assertTrue(template.note().isNotBlank())
            val provider = CustomModelProvider(
                id = template.id,
                name = template.displayName,
                baseUrl = template.baseUrl,
                models = template.models,
                format = template.format,
                efforts = template.efforts,
                defaultEffort = template.defaultEffort,
                contextWindow = template.contextWindow,
            )
            assertEquals(template.id, ModelProviders.normalizeId(template.id))
            assertEquals(null, ModelProviders.validate(provider.id, provider.name, provider.baseUrl, provider.models))
        }
    }

    @Test
    fun anthropic_template_uses_messages_bridge_and_known_claude_models() {
        val anthropic = ProviderTemplates.all.first { it.key == "anthropic" }
        assertEquals(ProviderFormat.ANTHROPIC, anthropic.format)
        assertEquals("https://api.anthropic.com", anthropic.baseUrl)
        assertEquals("anthropic", anthropic.id)
        assertTrue(anthropic.models.any { it.startsWith("claude-") })
        assertTrue("medium" in anthropic.efforts)
        assertTrue(anthropic.contextWindow >= 200_000)
        assertTrue(anthropic.note().contains("Anthropic"))
    }

    @Test
    fun templates_match_each_vendors_official_reasoning_levels() {
        fun template(key: String) = ProviderTemplates.all.first { it.key == key }
        assertEquals(listOf("low", "medium", "high", "xhigh", "max"), template("openai-api").efforts)
        assertEquals("medium", template("openai-api").defaultEffort)
        assertEquals(listOf("low", "medium", "high", "xhigh", "max"), template("anthropic").efforts)
        assertEquals("medium", template("anthropic").defaultEffort)
        assertEquals(listOf("low", "high", "max"), template("deepseek").efforts)
        assertEquals("high", template("deepseek").defaultEffort)
        assertEquals(listOf("minimal", "low", "medium", "high"), template("gemini").efforts)
        assertEquals("medium", template("gemini").defaultEffort)
        assertEquals(listOf("low", "high", "max"), template("kimi").efforts)
        assertEquals("max", template("kimi").defaultEffort)
        assertEquals(listOf("low", "medium", "xhigh"), template("qwen").efforts)
        assertEquals("xhigh", template("qwen").defaultEffort)
        assertEquals(listOf("low", "high", "max"), template("zhipu-glm").efforts)
        assertEquals("max", template("zhipu-glm").defaultEffort)
        assertEquals(listOf("low", "medium", "high", "xhigh", "max"), template("minimax").efforts)
        assertEquals("max", template("minimax").defaultEffort)
        assertEquals(listOf("low", "medium", "high", "xhigh"), template("xai").efforts)
        assertEquals("high", template("xai").defaultEffort)
        assertEquals(listOf("low", "medium", "high", "xhigh", "max"), template("openrouter").efforts)
        assertEquals("medium", template("openrouter").defaultEffort)
        assertEquals(listOf("low", "medium", "high"), template("mistral").efforts)
        assertEquals("high", template("mistral").defaultEffort)
    }

    @Test
    fun templates_cover_major_formats_and_vendors() {
        val formats = ProviderTemplates.all.map { it.format }.toSet()
        assertTrue(formats.containsAll(listOf(ProviderFormat.RESPONSES, ProviderFormat.ANTHROPIC, ProviderFormat.OPENAI_CHAT)))
        val keys = ProviderTemplates.all.map { it.key }.toSet()
        assertTrue(keys.containsAll(listOf("openai-api", "anthropic", "deepseek", "gemini", "kimi", "qwen", "zhipu-glm", "minimax", "xai", "openrouter", "mistral")))
        val custom = ProviderTemplates.all.filter { it.isCustom }
        assertEquals(3, custom.size)
        assertTrue(custom.all { it.baseUrl.isEmpty() && it.models.isEmpty() })
        assertEquals(setOf(ProviderFormat.RESPONSES, ProviderFormat.ANTHROPIC, ProviderFormat.OPENAI_CHAT), custom.map { it.format }.toSet())
    }

    @Test
    fun one_million_context_toggle_enables_at_least_1m_for_all_templates() {
        for (template in ProviderTemplates.all) {
            val enabled = ProviderTemplates.effectiveContextWindow(template.contextWindow, support1m = true)
            assertTrue("${template.key} should support 1M", enabled >= 1_000_000)
            assertEquals(
                "unchecked keeps template default for ${template.key}",
                template.contextWindow,
                ProviderTemplates.effectiveContextWindow(template.contextWindow, support1m = false),
            )
        }
        assertEquals(1_000_000, ProviderTemplates.effectiveContextWindow(272_000, support1m = true))
        assertEquals(1_048_576, ProviderTemplates.effectiveContextWindow(1_048_576, support1m = true))
        assertTrue(ProviderTemplates.supports1m(1_000_000))
        assertTrue(ProviderTemplates.supports1m(1_048_576))
        assertTrue(!ProviderTemplates.supports1m(950_000))
    }
}
