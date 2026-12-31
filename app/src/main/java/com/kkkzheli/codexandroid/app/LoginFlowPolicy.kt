// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.app

import com.kkkzheli.codexandroid.providers.ModelProviders

object LoginFlowPolicy {
    fun shouldEnterWithoutLogin(hasSavedLogin: Boolean, skipLogin: Boolean): Boolean =
        hasSavedLogin || skipLogin

    fun shouldReturnToOnboarding(
        accountReadSucceeded: Boolean,
        loggedIn: Boolean,
        skipLogin: Boolean,
    ): Boolean = accountReadSucceeded && !loggedIn && !skipLogin

    fun preferredCustomProviderId(providerIds: List<String>, selectedProviderId: String): String? =
        selectedProviderId.takeIf { it in providerIds } ?: providerIds.firstOrNull()

    fun activeProviderAfterSave(
        currentSelected: String,
        editingId: String?,
        desiredId: String,
        customProviderIds: List<String>,
        preferCustom: Boolean,
        openAiId: String = ModelProviders.OPENAI,
    ): String {
        if (editingId != null && currentSelected == editingId) return desiredId
        if (preferCustom && currentSelected == openAiId && desiredId in customProviderIds) return desiredId
        return currentSelected
    }

    fun canEnableChatGptMode(loggedIn: Boolean): Boolean = loggedIn
}
