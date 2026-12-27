// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.phone

import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageGenerationClientTest {

    @Test
    fun modelAliasesMapToGptImage26Variants() {
        assertEquals("gpt-image-2.6-sunburst", ImageGenerationClient.normalizeModel(null))
        assertEquals("gpt-image-2.6-sunburst", ImageGenerationClient.normalizeModel(""))
        assertEquals("gpt-image-2.6-sunburst", ImageGenerationClient.normalizeModel("gpt-image-2-6"))
        assertEquals("gpt-image-2.6-sunburst", ImageGenerationClient.normalizeModel("gpt-image-2.6"))
        assertEquals("gpt-image-2.6-sunburst", ImageGenerationClient.normalizeModel("gpt-image-2.6-sunburst"))
        assertEquals("gpt-image-2.6-flare", ImageGenerationClient.normalizeModel("gpt-image-2.6-flare"))
        assertEquals("gpt-image-2.6-flare", ImageGenerationClient.normalizeModel(" flare "))
        assertEquals("gpt-image-2", ImageGenerationClient.normalizeModel("gpt-image-2"))
    }

    @Test
    fun requestBodyContainsModelAndPrompt() {
        val body = ImageGenerationClient.buildRequestBody(
            prompt = "a corgi astronaut",
            model = ImageGenerationClient.normalizeModel("gpt-image-2-6"),
            size = ImageGenerationClient.normalizeSize("1024x1024"),
            quality = ImageGenerationClient.normalizeQuality("high"),
            background = ImageGenerationClient.normalizeBackground("transparent"),
        )
        assertEquals("a corgi astronaut", body["prompt"]!!.jsonPrimitive.content)
        assertEquals("gpt-image-2.6-sunburst", body["model"]!!.jsonPrimitive.content)
        assertEquals("1024x1024", body["size"]!!.jsonPrimitive.content)
        assertEquals("high", body["quality"]!!.jsonPrimitive.content)
        assertEquals("transparent", body["background"]!!.jsonPrimitive.content)
    }

    @Test
    fun normalizationDefaultsAreSafe() {
        assertEquals("auto", ImageGenerationClient.normalizeSize(" "))
        assertEquals("auto", ImageGenerationClient.normalizeQuality("bogus"))
        assertEquals("max", ImageGenerationClient.normalizeQuality("MAX"))
        assertEquals("opaque", ImageGenerationClient.normalizeBackground(null))
        assertEquals("opaque", ImageGenerationClient.normalizeBackground("weird"))
    }

    @Test
    fun redactHidesTokenAndAccount() {
        val redacted = ImageGenerationClient.redact("token=secret-token acct=acct-123", "secret-token", "acct-123")
        assertFalse(redacted.contains("secret-token"))
        assertFalse(redacted.contains("acct-123"))
        assertTrue(redacted.contains("***"))
    }

    @Test
    fun mcpScriptExposesGenerateImageWithImageContent() {
        val script = AndroidPhoneMcp.TOOL_SCRIPT
        assertTrue(script.contains("\"generate_image\""))
        assertTrue(script.contains("gpt-image-2.6-sunburst"))
        assertTrue(script.contains("image_base64"))
        assertTrue(AndroidPhoneMcp.AGENTS_GUIDANCE.contains("generate_image"))
    }
}
