// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.app

import com.kkkzheli.codexandroid.providers.ModelProviders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LoginFlowPolicyTest {
    @Test
    fun enters_app_directly_with_saved_login_or_skip_login() {
        assertTrue(LoginFlowPolicy.shouldEnterWithoutLogin(hasSavedLogin = true, skipLogin = false))
        assertTrue(LoginFlowPolicy.shouldEnterWithoutLogin(hasSavedLogin = false, skipLogin = true))
        assertFalse(LoginFlowPolicy.shouldEnterWithoutLogin(hasSavedLogin = false, skipLogin = false))
    }

    @Test
    fun signed_out_skip_mode_stays_out_of_onboarding() {
        assertTrue(LoginFlowPolicy.shouldReturnToOnboarding(accountReadSucceeded = true, loggedIn = false, skipLogin = false))
        assertFalse(LoginFlowPolicy.shouldReturnToOnboarding(accountReadSucceeded = true, loggedIn = false, skipLogin = true))
        assertFalse(LoginFlowPolicy.shouldReturnToOnboarding(accountReadSucceeded = true, loggedIn = true, skipLogin = false))
        assertFalse(LoginFlowPolicy.shouldReturnToOnboarding(accountReadSucceeded = false, loggedIn = false, skipLogin = false))
    }

    @Test
    fun preferred_custom_provider_keeps_active_custom_or_picks_first() {
        assertNull(LoginFlowPolicy.preferredCustomProviderId(emptyList(), ModelProviders.OPENAI))
        assertEquals("deepseek", LoginFlowPolicy.preferredCustomProviderId(listOf("deepseek", "claude"), ModelProviders.OPENAI))
        assertEquals("claude", LoginFlowPolicy.preferredCustomProviderId(listOf("deepseek", "claude"), "claude"))
        assertEquals("deepseek", LoginFlowPolicy.preferredCustomProviderId(listOf("deepseek", "claude"), "removed-id"))
    }

    @Test
    fun saving_provider_selects_it_for_custom_only_mode() {
        assertEquals(
            "deepseek",
            LoginFlowPolicy.activeProviderAfterSave(
                currentSelected = ModelProviders.OPENAI,
                editingId = null,
                desiredId = "deepseek",
                customProviderIds = listOf("deepseek"),
                preferCustom = true,
            ),
        )
        assertEquals(
            ModelProviders.OPENAI,
            LoginFlowPolicy.activeProviderAfterSave(
                currentSelected = ModelProviders.OPENAI,
                editingId = null,
                desiredId = "deepseek",
                customProviderIds = listOf("deepseek"),
                preferCustom = false,
            ),
        )
        assertEquals(
            "deepseek",
            LoginFlowPolicy.activeProviderAfterSave(
                currentSelected = "deepseek",
                editingId = null,
                desiredId = "claude",
                customProviderIds = listOf("deepseek", "claude"),
                preferCustom = true,
            ),
        )
        assertEquals(
            "deepseek-new",
            LoginFlowPolicy.activeProviderAfterSave(
                currentSelected = "deepseek-old",
                editingId = "deepseek-old",
                desiredId = "deepseek-new",
                customProviderIds = listOf("deepseek-new"),
                preferCustom = true,
            ),
        )
    }

    @Test
    fun chatgpt_mode_requires_login() {
        assertFalse(LoginFlowPolicy.canEnableChatGptMode(loggedIn = false))
        assertTrue(LoginFlowPolicy.canEnableChatGptMode(loggedIn = true))
    }
}
