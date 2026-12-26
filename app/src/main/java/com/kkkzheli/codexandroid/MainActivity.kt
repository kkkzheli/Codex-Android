package com.kkkzheli.codexandroid

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kkkzheli.codexandroid.app.CodexAppViewModel
import com.kkkzheli.codexandroid.ui.AppRoot
import com.kkkzheli.codexandroid.ui.theme.CodexTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val viewModel: CodexAppViewModel = viewModel()
            val state by viewModel.state.collectAsStateWithLifecycle()
            CodexTheme {
                AppRoot(state = state, viewModel = viewModel)
            }
        }
    }
}
