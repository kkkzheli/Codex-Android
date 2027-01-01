// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kkkzheli.codexandroid.app.AppMode
import com.kkkzheli.codexandroid.app.AppUiState
import com.kkkzheli.codexandroid.app.ChatGptTab
import com.kkkzheli.codexandroid.app.CodexAppViewModel
import com.kkkzheli.codexandroid.ui.theme.CodexColors
import kotlinx.coroutines.launch

private val SidebarWidth = 300.dp

@Composable
fun AppRoot(state: AppUiState, viewModel: CodexAppViewModel) {
    val sessionThreadId = (state.screen as? Screen.Session)?.threadId
    val chatGptConversationOpen = state.appMode == AppMode.CHATGPT &&
        state.chatGptTab == ChatGptTab.CHAT &&
        state.chatGptSelectedId != null &&
        state.threadView == null &&
        sessionThreadId == null
    BackHandler(enabled = state.canGoBack || chatGptConversationOpen) {
        if (chatGptConversationOpen && !state.canGoBack) viewModel.newChatGpt() else viewModel.back()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (state.screen) {
            Screen.Onboarding -> OnboardingScreen(
                state = state,
                onBrowserLogin = viewModel::loginWithBrowser,
                onDeviceCodeLogin = viewModel::loginWithDeviceCode,
                onSkipLogin = viewModel::skipLogin,
                onReopenUrl = viewModel::reopenLoginUrl,
                onRetryBoot = viewModel::recheck,
                onStartEngine = viewModel::startEngine,
            )

            Screen.Threads, is Screen.Session -> CodexShell(state = state, viewModel = viewModel)

            Screen.Settings -> SettingsScreen(
                state = state,
                onBack = { viewModel.back() },
                onLogout = viewModel::logout,
                onOpenLogin = viewModel::openSignIn,
                onRetry = viewModel::recheck,
                onClear = viewModel::clearAndRetry,
                onStartEngine = viewModel::startEngine,
                onStopEngine = viewModel::stopEngine,
                onBrowserLogin = viewModel::loginWithBrowser,
                onDeviceCodeLogin = viewModel::loginWithDeviceCode,
                onReopenUrl = viewModel::reopenLoginUrl,
                onSendTest = viewModel::sendTestMessage,
                onSaveProvider = viewModel::saveProvider,
                onDeleteProvider = viewModel::deleteProvider,
            )

            Screen.Providers -> ProviderSettingsScreen(
                state = state,
                onBack = { viewModel.back() },
                onSaveProvider = viewModel::saveProvider,
                onDeleteProvider = viewModel::deleteProvider,
            )
        }
        // Startup transition: covers the chat UI while the runtime/engine is still booting so
        // the disabled composer never looks frozen.
        AnimatedVisibility(
            visible = shouldShowStartupTransition(state),
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(320)),
            modifier = Modifier.fillMaxSize(),
        ) {
            StartupTransitionScreen(state)
        }
    }
}

@Composable
private fun CodexShell(state: AppUiState, viewModel: CodexAppViewModel) {
    val layout = layoutClass(LocalConfiguration.current.screenWidthDp)
    val sessionThreadId = (state.screen as? Screen.Session)?.threadId
    val activeThreadId = state.threadView?.threadId ?: sessionThreadId
    val context = LocalContext.current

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
                MainPane(state = state, viewModel = viewModel, compact = false, onOpenDrawer = {})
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
                if (drawerState.isOpen) {
                    viewModel.refreshThreads()
                    viewModel.refreshModels()
                    viewModel.refreshUsage()
                    if (state.appMode == AppMode.CHATGPT) viewModel.refreshChatGpt()
                }
            }
            MainPane(
                state = state,
                viewModel = viewModel,
                compact = true,
                onOpenDrawer = { scope.launch { drawerState.open() } },
            )
        }
    }

    if (state.usageDialogOpen) {
        UsageDialog(
            state = state,
            onDismiss = viewModel::closeUsageDialog,
            onUpgrade = { openExternalUrl(context, CHATGPT_PRICING_URL) },
            onLearnMore = { openExternalUrl(context, CODEX_USAGE_HELP_URL) },
            onRefreshProviderBalances = { viewModel.refreshProviderBalances() },
            onOpenRequestLogs = viewModel::openRequestLogDialog,
        )
    }
    if (state.requestLogDialogOpen) {
        RequestLogDialog(
            state = state,
            onDismiss = viewModel::closeRequestLogDialog,
            onClear = viewModel::clearRequestLogs,
        )
    }
    if (state.profileDialogOpen) {
        ProfileDialog(
            state = state,
            onDismiss = viewModel::closeProfileDialog,
            onUpgrade = { openExternalUrl(context, CHATGPT_PRICING_URL) },
            onLearnMore = { openExternalUrl(context, CODEX_USAGE_HELP_URL) },
        )
    }
    if (state.reviewDialogOpen) {
        ReviewDialog(
            state = state,
            onDismiss = viewModel::closeReviewDialog,
            onStart = viewModel::startCodeReview,
        )
    }
    if (state.pluginsDialogOpen) {
        PluginsDialog(
            state = state,
            onDismiss = viewModel::closePluginsDialog,
            onRefresh = viewModel::refreshPlugins,
        )
    }
    if (state.libraryDialogOpen) {
        LibraryDialog(
            state = state,
            onDismiss = viewModel::closeLibraryDialog,
            onQueryChange = viewModel::updateLibraryQuery,
            onOpenThread = viewModel::openThreadFromLibrary,
            onOpenChatGpt = viewModel::openChatGptFromLibrary,
        )
    }
    if (state.moreDialogOpen) {
        MoreDialog(
            state = state,
            onDismiss = viewModel::closeMoreDialog,
            onOpenSettings = {
                viewModel.closeMoreDialog()
                viewModel.openSettings()
            },
            onLogout = viewModel::logout,
            onCheckUpdate = { viewModel.checkForUpdates(manual = true) },
        )
    }
    if (state.updateDialogOpen) {
        UpdateDialog(
            state = state,
            onDismiss = viewModel::dismissUpdateDialog,
            onDownload = viewModel::downloadAppUpdate,
            onInstall = viewModel::installDownloadedUpdate,
            onOpenUrl = { url -> openExternalUrl(context, url) },
            onRetryCheck = { viewModel.checkForUpdates(manual = true) },
        )
    }
    if (state.contextDialogOpen) {
        ContextDialog(
            state = state,
            onDismiss = viewModel::closeContextDialog,
            onCompact = viewModel::compactCurrentThread,
        )
    }
    if (state.statusDialogOpen) {
        StatusDialog(
            state = state,
            onDismiss = viewModel::closeStatusDialog,
            onCompact = viewModel::compactCurrentThread,
            onUpgrade = { openExternalUrl(context, CHATGPT_PRICING_URL) },
            onLearnMore = { openExternalUrl(context, CODEX_USAGE_HELP_URL) },
        )
    }
    if (state.mcpDialogOpen) {
        McpDialog(
            state = state,
            onDismiss = viewModel::closeMcpDialog,
            onRefresh = viewModel::refreshMcpServers,
            onReauth = viewModel::reauthMcpServer,
        )
    }
    if (state.slashHelpOpen) {
        SlashHelpDialog(onDismiss = viewModel::closeSlashHelp)
    }
    if (state.skillsDialogOpen) {
        SkillsDialog(
            state = state,
            onDismiss = viewModel::closeSkillsDialog,
            onRefresh = viewModel::refreshSkills,
            onInstall = viewModel::installSkillFromGithub,
            onUseTemplate = viewModel::useSkillTemplate,
        )
    }
    val accessibilityEnabled = rememberAccessibilityEnabled()
    LaunchedEffect(accessibilityEnabled) {
        // Close the on-demand guide as soon as the service is bound (e.g. returning from settings).
        if (accessibilityEnabled) viewModel.dismissAccessibilityGuide()
    }
    if (state.accessibilityGuideOpen && !accessibilityEnabled) {
        AccessibilityGuideDialog(onDismiss = viewModel::dismissAccessibilityGuide)
    }
}

@Composable
private fun MainPane(
    state: AppUiState,
    viewModel: CodexAppViewModel,
    compact: Boolean,
    onOpenDrawer: () -> Unit,
) {
    val sessionThreadId = (state.screen as? Screen.Session)?.threadId
    val activeThreadId = state.threadView?.threadId ?: sessionThreadId
    val chatGptMode = state.appMode == AppMode.CHATGPT
    when {
        // Codex mode, or a Codex thread opened from the ChatGPT-mode sidebar.
        !chatGptMode -> SessionPane(state, viewModel, compact, onOpenDrawer, placeholderOverride = null)

        activeThreadId != null -> SessionPane(
            state = state,
            viewModel = viewModel,
            compact = compact,
            onOpenDrawer = onOpenDrawer,
            placeholderOverride = workPlaceholder(),
        )

        state.chatGptTab == ChatGptTab.WORK -> SessionPane(
            state = state,
            viewModel = viewModel,
            compact = compact,
            onOpenDrawer = onOpenDrawer,
            workTab = true,
            placeholderOverride = workPlaceholder(),
            onSelectTab = viewModel::setChatGptTab,
        )

        else -> ChatGptScreen(
            state = state,
            compact = compact,
            onOpenDrawer = onOpenDrawer,
            onSelectTab = viewModel::setChatGptTab,
            onInputChange = viewModel::updateChatGptInput,
            onSend = viewModel::sendChatGpt,
            onStop = viewModel::stopChatGpt,
            onSelectModel = viewModel::selectChatGptModel,
            onNewChat = viewModel::newChatGpt,
            onRename = { title -> state.chatGptSelectedId?.let { viewModel.renameChatGpt(it, title) } },
            onDelete = { state.chatGptSelectedId?.let { viewModel.deleteChatGpt(it) } },
            onToggleIncognito = viewModel::toggleChatGptIncognito,
            onConfirmIncognito = viewModel::confirmChatGptIncognitoIntro,
            onDismissIncognitoIntro = viewModel::dismissChatGptIncognitoIntro,
            transcribeAudio = viewModel::transcribeAudio,
        )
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
        onRefresh = {
            viewModel.refreshThreads()
            viewModel.refreshModels()
            viewModel.refreshUsage()
            if (state.appMode == AppMode.CHATGPT) viewModel.refreshChatGpt()
        },
        onRename = viewModel::renameThread,
        onArchive = viewModel::archiveThread,
        onDelete = viewModel::deleteThread,
        onOpenSettings = viewModel::openSettings,
        onLogout = viewModel::logout,
        onSelectMode = viewModel::setAppMode,
        onNewChatGpt = {
            viewModel.setChatGptTab(ChatGptTab.CHAT)
            viewModel.newChatGpt()
            viewModel.newThread()
            onAfterSelect()
        },
        onOpenChatGpt = { id ->
            viewModel.setChatGptTab(ChatGptTab.CHAT)
            viewModel.newThread()
            viewModel.openChatGpt(id)
            onAfterSelect()
        },
        onRenameChatGpt = viewModel::renameChatGpt,
        onDeleteChatGpt = viewModel::deleteChatGpt,
        onOpenLibrary = viewModel::openLibraryDialog,
        onOpenReview = viewModel::openReviewDialog,
        onOpenPlugins = viewModel::openPluginsDialog,
        onOpenFinance = viewModel::openUsageDialog,
        onOpenMore = viewModel::openMoreDialog,
        onOpenProfile = viewModel::openProfileDialog,
    )
}

@Composable
private fun SessionPane(
    state: AppUiState,
    viewModel: CodexAppViewModel,
    compact: Boolean,
    onOpenDrawer: () -> Unit,
    workTab: Boolean = false,
    placeholderOverride: String? = null,
    onSelectTab: ((ChatGptTab) -> Unit)? = null,
) {
    LaunchedEffect(state.engineReady) {
        if (state.engineReady && state.plugins.isEmpty() && !state.pluginsLoading) viewModel.refreshPlugins()
    }
    SessionScreen(
        state = state,
        compact = compact,
        onOpenDrawer = onOpenDrawer,
        onInputChange = viewModel::updateInput,
        onSend = viewModel::send,
        onStop = viewModel::stop,
        onSteer = viewModel::steer,
        onRetry = viewModel::reloadCurrentThread,
        onDismissError = viewModel::dismissThreadError,
        onRestartEngine = viewModel::restartEngine,
        onSelectModel = viewModel::selectModel,
        onSelectEffort = viewModel::selectEffort,
        onSelectServiceTier = viewModel::selectServiceTier,
        onSelectProvider = viewModel::selectProvider,
        onRefreshModels = { viewModel.refreshModels() },
        onRefreshProviderBalances = { viewModel.refreshProviderBalances() },
        onSelectRunMode = viewModel::selectRunMode,
        onRename = viewModel::renameCurrentThread,
        onArchive = viewModel::archiveCurrentThread,
        onDelete = viewModel::deleteCurrentThread,
        onApprove = viewModel::respondApproval,
        onReject = viewModel::rejectApproval,
        workTab = workTab,
        placeholderOverride = placeholderOverride,
        onSelectTab = onSelectTab,
        onAttachFile = viewModel::attachWorkspaceFile,
        onRemoveAttachment = viewModel::removeAttachment,
        onOpenFinance = viewModel::openUsageDialog,
        onWorkIncognito = {
            viewModel.setChatGptTab(ChatGptTab.CHAT)
            viewModel.toggleChatGptIncognito()
        },
        onOpenContext = viewModel::openContextDialog,
        onSlashCommand = viewModel::executeSlashCommand,
        onPlanModeClick = viewModel::togglePlanMode,
        onReauthMcp = viewModel::reauthMcpServer,
        onDismissNotice = viewModel::dismissNotice,
        transcribeAudio = viewModel::transcribeAudio,
    )
}
