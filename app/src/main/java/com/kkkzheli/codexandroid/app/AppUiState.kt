package com.kkkzheli.codexandroid.app

import com.kkkzheli.codexandroid.chatgpt.ChatGptConversation
import com.kkkzheli.codexandroid.chatgpt.ChatGptMessage
import com.kkkzheli.codexandroid.chatgpt.ChatGptModelOption
import com.kkkzheli.codexandroid.protocol.ModelInfo
import com.kkkzheli.codexandroid.protocol.RunMode
import com.kkkzheli.codexandroid.protocol.ThreadSummary
import com.kkkzheli.codexandroid.protocol.ThreadView
import com.kkkzheli.codexandroid.runtime.PendingApproval
import com.kkkzheli.codexandroid.ui.Screen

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
    val engineState: String = "未启动",
    val engineReady: Boolean = false,
    val engineBusy: Boolean = false,
    val systemProxyEnabled: Boolean = false,
    val accountLabel: String = "未登录",
    val loggedIn: Boolean = false,
    val loginPending: Boolean = false,
    val loginHint: String? = null,
    val loginUrl: String? = null,
    val deviceCode: DeviceCodeInfo? = null,
    val models: List<ModelInfo> = emptyList(),
    val modelsSummary: String? = null,
    val selectedModel: String? = null,
    val selectedEffort: String? = null,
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
)
