// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import com.kkkzheli.codexandroid.app.AppUiState
import com.kkkzheli.codexandroid.app.BootStage
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StartupBootTest {

    @Test
    fun showsWhileSignedInSessionIsStillBooting() {
        assertTrue(shouldShowStartupTransition(AppUiState(screen = Screen.Session(null))))
        assertTrue(
            shouldShowStartupTransition(
                AppUiState(screen = Screen.Session(null), busy = true, bootStage = BootStage.Extracting),
            ),
        )
        assertTrue(
            shouldShowStartupTransition(
                AppUiState(screen = Screen.Session(null), engineBusy = true, bootStage = BootStage.EngineStarting),
            ),
        )
        assertTrue(
            shouldShowStartupTransition(
                AppUiState(screen = Screen.Session("t1"), bootStage = BootStage.CheckingPr10Root),
            ),
        )
    }

    @Test
    fun hidesWhenReadyOnboardingOrFailed() {
        assertFalse(shouldShowStartupTransition(AppUiState(screen = Screen.Onboarding, busy = true)))
        assertFalse(
            shouldShowStartupTransition(
                AppUiState(screen = Screen.Session(null), engineReady = true, bootStage = BootStage.Ready),
            ),
        )
        assertFalse(
            shouldShowStartupTransition(
                AppUiState(screen = Screen.Session(null), bootStage = BootStage.Failed, bootError = "boom"),
            ),
        )
        assertFalse(
            shouldShowStartupTransition(
                AppUiState(screen = Screen.Settings, engineReady = true, bootStage = BootStage.Ready),
            ),
        )
    }

    @Test
    fun hidesDuringSilentEngineRestart() {
        // Switching the model source restarts the engine in the background; the full-screen
        // startup transition must not pop up again over the chat/settings UI.
        assertFalse(
            shouldShowStartupTransition(
                AppUiState(
                    screen = Screen.Session("t1"),
                    engineBusy = true,
                    bootStage = BootStage.EngineStarting,
                    silentEngineRestart = true,
                ),
            ),
        )
    }
}
