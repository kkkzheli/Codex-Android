// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.app

import android.graphics.Bitmap
import com.kkkzheli.codexandroid.chatgpt.ChatGptConversation
import com.kkkzheli.codexandroid.chatgpt.ChatGptMessage
import com.kkkzheli.codexandroid.chatgpt.ChatGptModelOption
import com.kkkzheli.codexandroid.protocol.ModelInfo
import com.kkkzheli.codexandroid.protocol.RunMode
import com.kkkzheli.codexandroid.protocol.SkillInfo
import com.kkkzheli.codexandroid.providers.CustomModelProvider
import com.kkkzheli.codexandroid.providers.ModelProviders
import com.kkkzheli.codexandroid.providers.ProviderBalance
import com.kkkzheli.codexandroid.protocol.ThreadSummary
import com.kkkzheli.codexandroid.protocol.ThreadView
import com.kkkzheli.codexandroid.runtime.PendingApproval
import com.kkkzheli.codexandroid.ui.Screen
import com.kkkzheli.codexandroid.usage.AccountProfile
import com.kkkzheli.codexandroid.usage.ThreadTokenUsage
import com.kkkzheli.codexandroid.usage.RequestLogEntry
import com.kkkzheli.codexandroid.usage.TokenUsageSummary
import com.kkkzheli.codexandroid.usage.UsageSnapshot

data class DeviceCodeInfo(
    val verificationUrl: String,
    val userCode: String,
)

enum class BootStage { Checking, Extracting, CheckingPr10Root, EngineStarting, Ready, Failed }

data class AppUiState(
    val bootStage: BootStage = BootStage.Checking,
    val bootSteps: List<String> = emptyList(),
    val bootError: String? = null,
    val busy: Boolean = false,
    val smokeOutput: String? = null,
    val smokePassed: Boolean = false,
    val engineState: String = L10n.t("未启动", "未啟動", "Not started"),
    val engineReady: Boolean = false,
    val engineBusy: Boolean = false,
    /** Engine restart triggered from an active session (provider switch); suppresses boot overlay. */
    val silentEngineRestart: Boolean = false,
    val systemProxyEnabled: Boolean = false,
    val accountLabel: String = L10n.t("未登录", "未登入", "Signed out"),
    val accountPlanType: String? = null,
    val loggedIn: Boolean = false,
    /** User chose to skip ChatGPT sign-in and use only custom model providers. */
    val skipLogin: Boolean = false,
    val loginPending: Boolean = false,
    val loginHint: String? = null,
    val loginUrl: String? = null,
    val deviceCode: DeviceCodeInfo? = null,
    val models: List<ModelInfo> = emptyList(),
    val modelsSummary: String? = null,
    val modelsRefreshing: Boolean = false,
    val modelsUpdatedAt: Long = 0L,
    val selectedModel: String? = null,
    val selectedEffort: String? = null,
    val selectedServiceTier: String? = null,
    val providers: List<CustomModelProvider> = emptyList(),
    val selectedProvider: String = ModelProviders.OPENAI,
    /** Latest balance/quota snapshot per custom provider id (queried with the provider's own API key). */
    val providerBalances: Map<String, ProviderBalance> = emptyMap(),
    val providerBalancesLoading: Boolean = false,
    val runMode: RunMode = RunMode.MANUAL,
    val threads: List<ThreadSummary> = emptyList(),
    val threadsLoading: Boolean = false,
    val threadsError: String? = null,
    val search: String = "",
    val screen: Screen = Screen.Onboarding,
    val canGoBack: Boolean = false,
    val pendingApprovals: List<PendingApproval> = emptyList(),
    val threadView: ThreadView? = null,
    val threadLoading: Boolean = false,
    val threadError: String? = null,
    val sending: Boolean = false,
    val input: String = "",
    /** Native app-server collaboration mode for the current conversation. */
    val planMode: Boolean = false,
    val attachments: List<ComposerAttachment> = emptyList(),
    val turnRunning: Boolean = false,
    val streamingText: String = "",
    val turnResult: String? = null,
    val turnError: String? = null,
    val logs: List<String> = emptyList(),
    // ChatGPT / Codex mode (merged desktop app parity)
    val appMode: AppMode = AppMode.CODEX,
    val chatGptTab: ChatGptTab = ChatGptTab.CHAT,
    val chatGptModel: String = "auto",
    val chatGptModels: List<ChatGptModelOption> = emptyList(),
    val chatGptConversations: List<ChatGptConversation> = emptyList(),
    val chatGptListLoading: Boolean = false,
    val chatGptListError: String? = null,
    val chatGptSelectedId: String? = null,
    val chatGptTitle: String? = null,
    val chatGptMessages: List<ChatGptMessage> = emptyList(),
    val chatGptStreamingText: String = "",
    val chatGptLoading: Boolean = false,
    val chatGptSending: Boolean = false,
    val chatGptError: String? = null,
    val chatGptInput: String = "",
    val chatGptParentId: String? = null,
    val chatGptIncognito: Boolean = false,
    val chatGptShowIncognitoIntro: Boolean = false,
    val chatGptStreamingThinkingSummary: String? = null,
    val chatGptStreamingThinkingText: String = "",
    val chatGptStreamingRecap: String? = null,
    // Account profile, quotas and token usage (desktop parity)
    val profile: AccountProfile? = null,
    val avatarBitmap: Bitmap? = null,
    val avatarLoadedUrl: String? = null,
    val chatGptUsage: UsageSnapshot? = null,
    val codexUsage: UsageSnapshot? = null,
    val tokenUsage: TokenUsageSummary? = null,
    val threadTokenUsage: ThreadTokenUsage? = null,
    val usageLoading: Boolean = false,
    val usageUpdatedAt: Long = 0L,
    // Library / review / plugins screens
    val libraryThreads: List<ThreadSummary> = emptyList(),
    val libraryQuery: String = "",
    val libraryLoading: Boolean = false,
    val libraryError: String? = null,
    val reviewRunning: Boolean = false,
    val reviewError: String? = null,
    val plugins: List<PluginEntry> = emptyList(),
    val pluginsLoading: Boolean = false,
    val pluginsError: String? = null,
    val usageDialogOpen: Boolean = false,
    val requestLogDialogOpen: Boolean = false,
    val requestLogs: List<RequestLogEntry> = emptyList(),
    val reviewDialogOpen: Boolean = false,
    val pluginsDialogOpen: Boolean = false,
    val libraryDialogOpen: Boolean = false,
    val moreDialogOpen: Boolean = false,
    val profileDialogOpen: Boolean = false,
    // Update checks against GitHub releases and the npm registry (@openai/codex)
    val updateChecking: Boolean = false,
    val pendingAppUpdate: AppUpdate? = null,
    val pendingCodexUpdate: String? = null,
    val pendingCommitUpdate: CommitUpdate? = null,
    val updateDialogOpen: Boolean = false,
    val updateMessage: String? = null,
    val updateDownloading: Boolean = false,
    val updateDownloadedBytes: Long = 0L,
    val updateDownloadTotalBytes: Long = 0L,
    val updateDownloadedApk: String? = null,
    val updateDownloadError: String? = null,
    // Context usage / status / MCP / slash help dialogs
    val contextDialogOpen: Boolean = false,
    val statusDialogOpen: Boolean = false,
    val mcpDialogOpen: Boolean = false,
    val slashHelpOpen: Boolean = false,
    val mcpServers: List<McpServerEntry> = emptyList(),
    val mcpLoading: Boolean = false,
    val mcpError: String? = null,
    val mcpMessage: String? = null,
    val mcpAuthPending: String? = null,
    val notice: String? = null,
    // On-demand accessibility guide: only shown when kzlphoneuse / kzldive is invoked.
    val accessibilityGuideOpen: Boolean = false,
    // Skills (Codex skills: list / install / create).
    val skillsDialogOpen: Boolean = false,
    val skills: List<SkillInfo> = emptyList(),
    val skillsLoading: Boolean = false,
    val skillsError: String? = null,
    val skillsMessage: String? = null,
    // /loop recurring prompt execution.
    val loopRunning: Boolean = false,
    val loopPrompt: String? = null,
    val loopIntervalMs: Long = 0L,
    val loopNextRunAt: Long = 0L,
) {
    /** Clears per-conversation view state so a new chat never shows the previous thread's stats. */
    fun withoutActiveThread(): AppUiState = copy(
        threadView = null,
        threadLoading = false,
        threadError = null,
        pendingApprovals = emptyList(),
        threadTokenUsage = null,
        planMode = false,
    )
}
