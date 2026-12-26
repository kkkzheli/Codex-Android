package com.kkkzheli.codexandroid.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.kkkzheli.codexandroid.app.AppUiState
import com.kkkzheli.codexandroid.app.CodexAppViewModel
import com.kkkzheli.codexandroid.ui.theme.CodexColors
import kotlinx.coroutines.launch

private val SidebarWidth = 300.dp

@Composable
fun AppRoot(state: AppUiState, viewModel: CodexAppViewModel) {
    BackHandler(enabled = state.canGoBack) { viewModel.back() }

    when (state.screen) {
        Screen.Onboarding -> OnboardingScreen(
            state = state,
            onBrowserLogin = viewModel::loginWithBrowser,
            onDeviceCodeLogin = viewModel::loginWithDeviceCode,
            onReopenUrl = viewModel::reopenLoginUrl,
            onRetryBoot = viewModel::recheck,
            onStartEngine = viewModel::startEngine,
        )

        Screen.Threads, is Screen.Session -> CodexShell(state = state, viewModel = viewModel)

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

@Composable
private fun CodexShell(state: AppUiState, viewModel: CodexAppViewModel) {
    val layout = layoutClass(LocalConfiguration.current.screenWidthDp)
    val sessionThreadId = (state.screen as? Screen.Session)?.threadId
    val activeThreadId = state.threadView?.threadId ?: sessionThreadId

    if (layout == LayoutClass.Expanded) {
        Row(modifier = Modifier.fillMaxSize().background(CodexColors.Main)) {
            Box(
                modifier = Modifier
                    .width(SidebarWidth)
                    .fillMaxHeight()
                    .background(CodexColors.Sidebar),
            ) {
                SidebarHost(
                    state = state,
                    viewModel = viewModel,
                    activeThreadId = activeThreadId,
                    onAfterSelect = {},
                )
            }
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                SessionPane(state = state, viewModel = viewModel, compact = false, onOpenDrawer = {})
            }
        }
    } else {
        val drawerState = rememberDrawerState(DrawerValue.Closed)
        val scope = rememberCoroutineScope()
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ModalDrawerSheet(
                    modifier = Modifier.width(SidebarWidth),
                    drawerShape = RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp),
                    drawerContainerColor = CodexColors.Sidebar,
                    drawerContentColor = CodexColors.TextPrimary,
                    windowInsets = WindowInsets(0, 0, 0, 0),
                ) {
                    SidebarHost(
                        state = state,
                        viewModel = viewModel,
                        activeThreadId = activeThreadId,
                        onAfterSelect = { scope.launch { drawerState.close() } },
                    )
                }
            },
        ) {
            LaunchedEffect(drawerState.isOpen) {
                if (drawerState.isOpen) viewModel.refreshThreads()
            }
            SessionPane(
                state = state,
                viewModel = viewModel,
                compact = true,
                onOpenDrawer = { scope.launch { drawerState.open() } },
            )
        }
    }
}

@Composable
private fun SidebarHost(
    state: AppUiState,
    viewModel: CodexAppViewModel,
    activeThreadId: String?,
    onAfterSelect: () -> Unit,
) {
    CodexSidebar(
        state = state,
        activeThreadId = activeThreadId,
        onNewThread = {
            viewModel.newThread()
            onAfterSelect()
        },
        onOpenThread = { threadId ->
            viewModel.openThread(threadId)
            onAfterSelect()
        },
        onSearchChange = viewModel::updateSearch,
        onRefresh = viewModel::refreshThreads,
        onRename = viewModel::renameThread,
        onArchive = viewModel::archiveThread,
        onDelete = viewModel::deleteThread,
        onOpenSettings = viewModel::openSettings,
        onLogout = viewModel::logout,
    )
}

@Composable
private fun SessionPane(
    state: AppUiState,
    viewModel: CodexAppViewModel,
    compact: Boolean,
    onOpenDrawer: () -> Unit,
) {
    SessionScreen(
        state = state,
        compact = compact,
        onOpenDrawer = onOpenDrawer,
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
        onDelete = viewModel::deleteCurrentThread,
        onApprove = viewModel::respondApproval,
        onReject = viewModel::rejectApproval,
    )
}
