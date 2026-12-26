package com.kkkzheli.codexandroid

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kkkzheli.codexandroid.diag.DiagnosticsViewModel
import com.kkkzheli.codexandroid.ui.DiagnosticsScreen
import com.kkkzheli.codexandroid.ui.theme.CodexTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val viewModel: DiagnosticsViewModel = viewModel()
            val state by viewModel.state.collectAsStateWithLifecycle()
            CodexTheme {
                DiagnosticsScreen(
                    state = state,
                    onRetry = viewModel::prepareAndCheck,
                    onClear = viewModel::clearAndRetry,
                    onStartEngine = viewModel::startEngine,
                    onStopEngine = viewModel::stopEngine,
                    onBrowserLogin = viewModel::loginWithBrowser,
                    onDeviceCodeLogin = viewModel::loginWithDeviceCode,
                    onReopenUrl = viewModel::reopenLoginUrl,
                    onSendTest = viewModel::sendTestMessage,
                )
            }
        }
    }
}
