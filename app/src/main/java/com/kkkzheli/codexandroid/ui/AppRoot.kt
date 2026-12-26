package com.kkkzheli.codexandroid.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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

        is Screen.Session -> SessionScreen(
            state = state,
            onBack = { viewModel.back() },
            onInputChange = viewModel::updateInput,
            onSend = viewModel::send,
            onStop = viewModel::stop,
            onSteer = viewModel::steer,
            onRetry = viewModel::reloadCurrentThread,
            onDismissError = viewModel::dismissThreadError,
            onRestartEngine = viewModel::restartEngine,
            onSelectModel = viewModel::selectModel,
            onSelectEffort = viewModel::selectEffort,
            onSelectRunMode = viewModel::selectRunMode,
            onRename = viewModel::renameCurrentThread,
            onArchive = viewModel::archiveCurrentThread,
            onApprove = viewModel::respondApproval,
            onReject = viewModel::rejectApproval,
        )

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
