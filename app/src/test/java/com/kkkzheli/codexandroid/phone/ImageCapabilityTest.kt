// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.phone

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageCapabilityTest {

    @Test
    fun openAiGptModelsSupportImageGeneration() {
        assertTrue(ImageCapability.evaluate("openai", "gpt-6-luna").supported)
        assertTrue(ImageCapability.evaluate("openai", "gpt-5.6-luna").supported)
        assertTrue(ImageCapability.evaluate("openai", null).supported)
        assertNull(ImageCapability.evaluate("openai", "gpt-6-luna").reason)
    }

    @Test
    fun customProvidersAreRejectedWithReason() {
        val deepseek = ImageCapability.evaluate("deepseek", "deepseek-flash")
        assertFalse(deepseek.supported)
        assertNotNull(deepseek.reason)

        val anthropic = ImageCapability.evaluate("anthropic", "claude-sonnet-5-5")
        assertFalse(anthropic.supported)
        assertNotNull(anthropic.reason)
    }

    @Test
    fun nonGptModelOnOpenAiIsRejected() {
        val result = ImageCapability.evaluate("openai", "deepseek-flash")
        assertFalse(result.supported)
        assertNotNull(result.reason)
    }
}
