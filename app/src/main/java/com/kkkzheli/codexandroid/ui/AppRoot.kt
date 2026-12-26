package com.kkkzheli.codexandroid.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.kkkzheli.codexandroid.R
import com.kkkzheli.codexandroid.app.AppUiState
import com.kkkzheli.codexandroid.app.CodexAppViewModel

@Composable
fun AppRoot(state: AppUiState, viewModel: CodexAppViewModel) {
    BackHandler(enabled = state.canGoBack) { viewModel.back() }

    when (val screen = state.screen) {
        Screen.Onboarding -> OnboardingScreen(
            state = state,
            onBrowserLogin = viewModel::loginWithBrowser,
            onDeviceCodeLogin = viewModel::loginWithDeviceCode,
            onReopenUrl = viewModel::reopenLoginUrl,
            onRetryBoot = viewModel::recheck,
            onStartEngine = viewModel::startEngine,
        )

        Screen.Threads -> ThreadsScreen(
            state = state,
            onNewThread = viewModel::newThread,
            onOpenThread = viewModel::openThread,
            onSearchChange = viewModel::updateSearch,
            onRefresh = viewModel::refreshThreads,
            onRename = viewModel::renameThread,
            onArchive = viewModel::archiveThread,
            onDelete = viewModel::deleteThread,
            onOpenSettings = viewModel::openSettings,
        )

        is Screen.Session -> SessionPlaceholder(threadId = screen.threadId, onBack = viewModel::back)

        Screen.Settings -> SettingsScreen(
            state = state,
            onBack = { viewModel.back() },
            onLogout = viewModel::logout,
            onRetry = viewModel::recheck,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SessionPlaceholder(threadId: String?, onBack: () -> Unit) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(
                            if (threadId == null) R.string.session_title_new else R.string.session_title,
                        ),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.session_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.session_placeholder),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
