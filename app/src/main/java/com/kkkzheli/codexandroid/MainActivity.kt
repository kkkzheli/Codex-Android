// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kkkzheli.codexandroid.app.CodexAppViewModel
import com.kkkzheli.codexandroid.app.KkkzheliIntegrity
import com.kkkzheli.codexandroid.ui.AppRoot
import com.kkkzheli.codexandroid.ui.KkkzheliTamperedScreen
import com.kkkzheli.codexandroid.ui.KzlDiveConsentHost
import com.kkkzheli.codexandroid.ui.theme.CodexTheme

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalFoundationApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val intact = remember { KkkzheliIntegrity.isIntact(applicationContext) }
            if (!intact) {
                KkkzheliTamperedScreen()
                return@setContent
            }
            val viewModel: CodexAppViewModel = viewModel()
            val state by viewModel.state.collectAsStateWithLifecycle()
            // Re-sync the account and the cloud model catalog on every resume so plan changes
            // made outside the app (browser, another device) reach the picker immediately.
            DisposableEffect(viewModel) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        com.kkkzheli.codexandroid.phone.AccessibilityKeeper.onForeground(applicationContext)
                        viewModel.onAppForegrounded()
                    }
                }
                lifecycle.addObserver(observer)
                onDispose { lifecycle.removeObserver(observer) }
            }
            // Desktop Codex has no Android overscroll glow/stretch; CodexScrollbarBox draws the thumb.
            @Suppress("DEPRECATION")
            CompositionLocalProvider(LocalOverscrollConfiguration provides null) {
                CodexTheme {
                    KzlDiveConsentHost()
                    AppRoot(state = state, viewModel = viewModel)
                }
            }
        }
    }
}
