// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.app

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kkkzheli.codexandroid.BuildConfig
import com.kkkzheli.codexandroid.R
import com.kkkzheli.codexandroid.chatgpt.ChatGptApiException
import com.kkkzheli.codexandroid.chatgpt.ChatGptAuth
import com.kkkzheli.codexandroid.chatgpt.ChatGptClient
import com.kkkzheli.codexandroid.chatgpt.ChatGptMessage
import com.kkkzheli.codexandroid.chatgpt.ChatGptStreamEvent
import com.kkkzheli.codexandroid.logs.AppLog
import com.kkkzheli.codexandroid.protocol.ChatItem
import com.kkkzheli.codexandroid.protocol.CollaborationModePayload
import com.kkkzheli.codexandroid.protocol.ModelInfo
import com.kkkzheli.codexandroid.protocol.RunMode
import com.kkkzheli.codexandroid.protocol.SkillInfo
import com.kkkzheli.codexandroid.protocol.ThreadEventReducer
import com.kkkzheli.codexandroid.protocol.ThreadView
import com.kkkzheli.codexandroid.protocol.TurnView
import com.kkkzheli.codexandroid.protocol.autoApprovalResult
import com.kkkzheli.codexandroid.protocol.planModeFromResume
import com.kkkzheli.codexandroid.protocol.planModeFromThreadSettingsNotification
import com.kkkzheli.codexandroid.protocol.string
import com.kkkzheli.codexandroid.runtime.CodexEngine
import com.kkkzheli.codexandroid.runtime.PendingApproval
import com.kkkzheli.codexandroid.runtime.ProcessRunner
import com.kkkzheli.codexandroid.runtime.ProotCommand
import com.kkkzheli.codexandroid.runtime.RuntimeBootstrap
import com.kkkzheli.codexandroid.phone.AccessibilityStatus
import com.kkkzheli.codexandroid.phone.ImageCapability
import com.kkkzheli.codexandroid.phone.PhoneBridgeServer
import com.kkkzheli.codexandroid.dive.KzlDiveService
import com.kkkzheli.codexandroid.dive.OverlayTaskStage
import com.kkkzheli.codexandroid.dive.OverlayWorkPolicy
import com.kkkzheli.codexandroid.dive.KzlDiveState
import com.kkkzheli.codexandroid.dive.KzlOverlayCoordinator
import com.kkkzheli.codexandroid.bridge.ProviderBridgeServer
import com.kkkzheli.codexandroid.providers.CustomModelProvider
import com.kkkzheli.codexandroid.providers.ModelProviders
import com.kkkzheli.codexandroid.providers.ModelSyncRules
import com.kkkzheli.codexandroid.providers.ProviderBalance
import com.kkkzheli.codexandroid.providers.ProviderBalanceFetcher
import com.kkkzheli.codexandroid.providers.ProviderBalanceKind
import com.kkkzheli.codexandroid.providers.ProviderDraft
import com.kkkzheli.codexandroid.providers.ProviderFormat
import com.kkkzheli.codexandroid.providers.ProviderModelFetcher
import com.kkkzheli.codexandroid.runtime.RuntimePaths
import com.kkkzheli.codexandroid.runtime.SystemProxy
import com.kkkzheli.codexandroid.skills.SkillInstaller
import com.kkkzheli.codexandroid.ui.AppNavigator
import com.kkkzheli.codexandroid.ui.Screen
import com.kkkzheli.codexandroid.ui.accessModeTitle
import com.kkkzheli.codexandroid.usage.RequestLogBuilder
import com.kkkzheli.codexandroid.usage.RequestLogStore
import com.kkkzheli.codexandroid.usage.UsageParsing
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URI
import java.net.URL
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull

class CodexAppViewModel(application: Application) : AndroidViewModel(application) {
    private val _state = MutableStateFlow(AppUiState())
    val state: StateFlow<AppUiState> = _state.asStateFlow()

    private val phoneBridge = PhoneBridgeServer(
        application,
        imageCapability = { ImageCapability.evaluate(_state.value.selectedProvider, _state.value.selectedModel) },
    )
    private val providerBridge = ProviderBridgeServer(
        proxyUrl = { SystemProxy.detect(getApplication()) },
        logger = { level, message -> AppLog.log(level, "bridge", message) },
    )
    private val engine = CodexEngine(RuntimePaths.from(application), viewModelScope, phoneBridge = phoneBridge)
    private val bundledModelsJson: String? by lazy {
        loadAssetText("model_catalog/codex-models-0.180.0.json")
    }
    private val bundledBaseInstructions: String? by lazy {
        loadAssetText("model_catalog/base-instructions-0.180.0.md")
    }
    private val navigator = AppNavigator(Screen.Onboarding)
    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val threadsRequestId = AtomicInteger(0)
    private var pendingLoginId: String? = null
    private var searchJob: Job? = null
    private val chatGptAuth = ChatGptAuth(File(RuntimePaths.from(application).rootfs, "root/.codex/auth.json"))
    private val chatGptClient = ChatGptClient(
        credentials = { chatGptAuth.read() },
        proxy = { systemProxy() },
    )
    private var chatGptStreamJob: Job? = null
    private var chatGptListJob: Job? = null
    private var chatGptDetailJob: Job? = null
    private var compactPendingThreadId: String? = null
    private val phoneUseTurnIds = mutableSetOf<String>()
    private val emergencyStoppedTurnIds = mutableSetOf<String>()
    private var pendingPhoneUsePrompt = false
    private var pendingDivePrompt = false
    private var pendingDiveGoal: String? = null
    private var pendingPhoneUseTask: String? = null
    private var pendingDiveInstruction: String? = null
    /** Thread/turn that currently owns the system overlay bubble, tracked across chat switches. */
    private var overlayThreadId: String? = null
    private var overlayTurnId: String? = null
    private var bypassNaturalTriggers = false
    private var overlayReminderTurnId: String? = null
    private val emergencyStopCallback: () -> Unit = { emergencyStop() }
    private val chatGptStreamGen = AtomicInteger(0)
    private var usageJob: Job? = null
    private var librarySearchJob: Job? = null
    private var autoUpdateChecked = false
    private var modelsRefreshJob: Job? = null
    private var modelsAutoRefreshJob: Job? = null
    private var loopJob: Job? = null
    private var providerBalancesJob: Job? = null
    private var updatePollJob: Job? = null
    private var updateDownloadJob: Job? = null
    private var installAfterUnknownSources = false
    private var requestTimerStartMs: Long = 0L
    private var requestTimerTurnId: String? = null
    private var requestTimerThreadId: String? = null
    private var lastRequestLogSignature: String? = null
    @Volatile private var lastProviderBalancesAt: Long = 0L
    @Volatile private var lastAutoModelsRefreshAt: Long = 0L
    @Volatile private var lastUpdateCheckAt: Long = 0L

    init {
        AppLog.install(application.filesDir)
        KzlOverlayCoordinator.start(application)
        KzlDiveState.onEmergencyStop = emergencyStopCallback
        val hasSavedLogin = chatGptAuth.read() != null
        val skipLogin = !hasSavedLogin && prefs.getBoolean(KEY_SKIP_LOGIN, false)
        if (LoginFlowPolicy.shouldEnterWithoutLogin(hasSavedLogin, skipLogin)) {
            navigator.reset(Screen.Session(null))
            _state.update { it.copy(screen = navigator.current, canGoBack = false, skipLogin = skipLogin) }
            if (hasSavedLogin) {
                AppLog.log("INFO", "app", "Found saved login credentials; opening session directly")
            } else {
                AppLog.log("INFO", "app", "Skipped ChatGPT sign-in mode enabled; opening session directly")
            }
        } else {
            AppLog.log("INFO", "app", "No saved login credentials; showing onboarding")
        }
        viewModelScope.launch {
            engine.state.collect { engineState ->
                _state.update {
                    it.copy(
                        engineState = describeEngineState(engineState),
                        engineReady = engineState is CodexEngine.State.Ready,
                    )
                }
            }
        }
        viewModelScope.launch {
            engine.logs.collect { logs -> _state.update { it.copy(logs = logs) } }
        }
        viewModelScope.launch {
            engine.approvals.collect { approvals ->
                _state.update { it.copy(pendingApprovals = approvals) }
                autoApprovePending(approvals)
            }
        }
        viewModelScope.launch {
            engine.notifications.collect { message -> handleNotification(message) }
        }
        val savedModel = prefs.getString(KEY_MODEL, null)
        val savedEffort = prefs.getString(KEY_EFFORT, null)
        val savedServiceTier = prefs.getString(KEY_SERVICE_TIER, null)
        val savedRunMode = RunMode.fromStored(prefs.getString(KEY_RUN_MODE, null))
        val savedProviders = ModelProviders.decode(prefs.getString(KEY_PROVIDERS, null))
        val savedProvider = prefs.getString(KEY_PROVIDER, null)
            ?.takeIf { it == ModelProviders.OPENAI || savedProviders.any { provider -> provider.id == it } }
            ?: ModelProviders.OPENAI
        if (savedModel != null || savedEffort != null || savedServiceTier != null ||
            savedProviders.isNotEmpty() || savedProvider != ModelProviders.OPENAI || savedRunMode != RunMode.MANUAL
        ) {
            _state.update {
                it.copy(
                    selectedModel = savedModel,
                    selectedEffort = savedEffort,
                    selectedServiceTier = savedServiceTier,
                    selectedProvider = savedProvider,
                    providers = savedProviders,
                    runMode = savedRunMode,
                )
            }
        }
        val savedModeRaw = AppMode.fromStored(prefs.getString(KEY_APP_MODE, null))
        val savedMode = if (skipLogin) AppMode.CODEX else savedModeRaw
        val savedChatGptModel = prefs.getString(KEY_CHATGPT_MODEL, null) ?: "auto"
        val savedRequestLogs = RequestLogStore.decode(prefs.getString(KEY_REQUEST_LOGS, null))
        if (skipLogin && savedModeRaw != AppMode.CODEX) {
            prefs.edit().putString(KEY_APP_MODE, AppMode.CODEX.stored).apply()
        }
        if (savedMode != AppMode.CODEX || savedChatGptModel != "auto" || savedRequestLogs.isNotEmpty()) {
            _state.update {
                it.copy(
                    appMode = savedMode,
                    chatGptModel = savedChatGptModel,
                    requestLogs = savedRequestLogs,
                )
            }
        }
        bootstrapAndCheck()
        startModelsAutoRefresh()
        startUpdateAutoRefresh()
        checkForUpdatesOnStart()
    }

    private fun handleNotification(message: JsonObject) {
        val method = message.string("method")
        if (method == "turn/started") {
            val params = message["params"] as? JsonObject
            val turnId = (params?.get("turn") as? JsonObject)?.string("id")
            requestTimerStartMs = System.currentTimeMillis()
            requestTimerTurnId = turnId
            requestTimerThreadId = params?.string("threadId")
        } else if (method == "item/completed") {
            val itemType = ((message["params"] as? JsonObject)?.get("item") as? JsonObject)?.string("type")
            if (itemType == "commandExecution" || itemType == "mcpToolCall" || itemType == "dynamicToolCall" ||
                itemType == "webSearch" || itemType == "fileChange"
            ) {
                // The next model request starts after the tool call finishes; reset the speed timer.
                requestTimerStartMs = System.currentTimeMillis()
            }
        }
        when (method) {
            "account/login/completed" -> {
                val params = message["params"] as? JsonObject ?: return
                val loginId = params.string("loginId")
                if (loginId != null && pendingLoginId != null && loginId != pendingLoginId) return
                val success = params["success"]?.toString() == "true"
                if (success) {
                    pendingLoginId = null
                    _state.update {
                        it.copy(
                            loginPending = false,
                            loginHint = L10n.t("登录成功，正在刷新账号…", "登入成功，正在重新整理帳號…", "Signed in. Refreshing account…"),
                            loginUrl = null,
                            deviceCode = null,
                        )
                    }
                    refreshAccount()
                    refreshModels()
                    refreshThreads()
                    if (_state.value.appMode == AppMode.CHATGPT) refreshChatGpt()
                } else {
                    val error = params.string("error") ?: L10n.t("未知错误", "未知錯誤", "Unknown error")
                    _state.update {
                        it.copy(loginPending = false, loginHint = L10n.t("登录失败：$error", "登入失敗：$error", "Sign-in failed: $error"))
                    }
                }
            }

            "account/updated" -> {
                // Plan/workspace changes arrive here while signed in (e.g. an upgrade made on
                // another device); the model catalog is plan-scoped, so refresh both.
                if (_state.value.engineReady) {
                    refreshAccount()
                    refreshModelsThrottled()
                    if (_state.value.appMode == AppMode.CHATGPT) refreshChatGptModelsOnly()
                }
            }

            "model/rerouted" -> {
                AppLog.log("WARN", "model", "Engine rerouted the turn; refreshing cloud model catalog")
                refreshModelsThrottled()
            }

            "thread/tokenUsage/updated" -> {
                val params = message["params"] as? JsonObject ?: return
                val usage = UsageParsing.parseThreadTokenUsage(params) ?: return
                val threadId = params.string("threadId")
                AppLog.log("INFO", "usage", "tokenUsage/updated thread=$threadId context=${usage.contextTokens} last=${usage.lastTotalTokens} total=${usage.totalTokens} window=${usage.contextWindow}")
                captureRequestLog(params, usage)
                val activeThreadId = _state.value.threadView?.threadId ?: currentSessionThreadId()
                if (threadId == null || threadId == activeThreadId) {
                    _state.update { current ->
                        val view = current.threadView
                        val updated = if (view != null) ThreadEventReducer.apply(view, message) else null
                        current.copy(
                            threadTokenUsage = usage,
                            threadView = if (updated !== view) updated else view,
                        )
                    }
                    persistTurnMetrics(_state.value.threadView)
                    syncOverlayTokens()
                }
            }

            "account/rateLimits/updated" -> refreshUsage()

            "mcpServer/oauthLogin/completed" -> {
                val params = message["params"] as? JsonObject ?: return
                val name = params.string("name").orEmpty()
                val success = params["success"]?.toString() == "true"
                val error = params.string("error")
                _state.update {
                    it.copy(
                        mcpAuthPending = null,
                        mcpMessage = if (success) {
                            L10n.t("${name} 已重新认证", "${name} 已重新認證", "$name reauthorized")
                        } else {
                            null
                        },
                        mcpError = if (success) {
                            null
                        } else {
                            error ?: L10n.t("${name} 认证失败", "${name} 認證失敗", "$name authorization failed")
                        },
                    )
                }
                if (success) refreshMcpServers()
            }

            "mcpServer/startupStatus/updated" -> {
                if (_state.value.mcpDialogOpen) refreshMcpServers()
            }

            "thread/compacted" -> {
                val params = message["params"] as? JsonObject
                AppLog.log("INFO", "compact", "thread/compacted keys=${params?.keys?.joinToString(",")}")
                compactPendingThreadId = null
                _state.update { current ->
                    val updated = current.threadView?.let { ThreadEventReducer.markCompactionsCompleted(it) }
                    current.copy(
                        threadView = updated ?: current.threadView,
                        notice = L10n.t("上下文压缩完成", "上下文壓縮完成", "Context compacted"),
                    )
                }
                refreshCurrentThreadUsage()
            }

            "thread/goal/updated" -> {
                val params = message["params"] as? JsonObject ?: return
                val goal = params["goal"] as? JsonObject ?: return
                val objective = goal.string("objective").orEmpty()
                val status = goal.string("status").orEmpty()
                if (objective.isNotBlank() && status == "active") {
                    _state.update {
                        it.copy(
                            notice = L10n.t("已设置目标：$objective", "已設定目標：$objective", "Goal set: $objective"),
                            threadError = null,
                        )
                    }
                }
            }

            "thread/settings/updated" -> {
                val params = message["params"] as? JsonObject ?: return
                val threadId = params.string("threadId")
                val active = _state.value.threadView?.threadId ?: currentSessionThreadId()
                if (threadId == null || active == null || threadId == active) {
                    val plan = planModeFromThreadSettingsNotification(params) ?: return
                    _state.update { it.copy(planMode = plan) }
                }
            }

            else -> {
                _state.update { current ->
                    val view = current.threadView ?: return@update current
                    if (isCustomModelFallbackWarning(message)) return@update current
                    val updated = ThreadEventReducer.apply(view, message)
                    if (updated === view) current else current.copy(threadView = updated)
                }
                val method = message.string("method")
                if (method == "turn/completed") {
                    refreshUsage()
                    // A turn that failed because the selected model left the account's plan (or
                    // was retired server-side) means the picker is stale — sync it.
                    val turnError = ((message["params"] as? JsonObject)?.get("turn") as? JsonObject)
                        ?.let { turn -> (turn["error"] as? JsonObject)?.string("message") }
                    if (ModelSyncRules.errorSuggestsModelListRefresh(turnError)) refreshModelsThrottled()
                }
                if (method == "turn/started" || method == "turn/completed") {
                    persistTurnMetrics(_state.value.threadView)
                }
                // Streaming deltas, tool progress ticks and output chunks are high-frequency;
                // only structural events may refresh the floating work summary.
                if (OverlayWorkPolicy.isOverlayEvent(method)) {
                    updateOverlayWorkStatus(_state.value.threadView)
                }
                val completedItemType = if (method == "item/completed") {
                    ((message["params"] as? JsonObject)?.get("item") as? JsonObject)?.string("type")
                } else {
                    null
                }
                // Only the actual compaction completion (item/completed for contextCompaction or
                // the compaction turn finishing) may clear the "compacting" notice.
                val compactionDone = method == "turn/completed" || (method == "item/completed" && completedItemType == "contextCompaction")
                if (compactPendingThreadId != null && compactionDone) {
                    val pending = compactPendingThreadId
                    val activeId = _state.value.threadView?.threadId ?: currentSessionThreadId()
                    if (pending == null || pending == activeId) {
                        compactPendingThreadId = null
                        _state.update { current ->
                            if (current.notice?.contains("压缩上下文") == true ||
                                current.notice?.contains("壓縮上下文") == true ||
                                current.notice?.contains("Compacting context") == true
                            ) {
                                current.copy(notice = null)
                            } else {
                                current
                            }
                        }
                        refreshCurrentThreadUsage()
                    }
                }
            }
        }
    }

    // ---- environment / engine -------------------------------------------------------------

    fun recheck() {
        bootstrapAndCheck()
    }

    private fun bootstrapAndCheck() {
        if (_state.value.busy) return
        val app = getApplication<Application>()
        val paths = RuntimePaths.from(app)
        viewModelScope.launch {
            _state.update {
                it.copy(
                    busy = true,
                    bootStage = BootStage.Extracting,
                    bootSteps = emptyList(),
                    bootError = null,
                    smokeOutput = null,
                    smokePassed = false,
                    engineBusy = false,
                )
            }
            val prepared = RuntimeBootstrap(app, paths).prepare { step ->
                _state.update { it.copy(bootSteps = it.bootSteps + step) }
            }
            val prepareFailure = prepared.exceptionOrNull()
            if (prepareFailure != null) {
                AppLog.log("ERROR", "runtime", "Runtime preparation failed: ${prepareFailure.message ?: prepareFailure}")
                _state.update {
                    it.copy(
                        busy = false,
                        bootStage = BootStage.Failed,
                        bootError = L10n.t("环境准备失败：${prepareFailure.message ?: prepareFailure}", "環境準備失敗：${prepareFailure.message ?: prepareFailure}", "Environment preparation failed: ${prepareFailure.message ?: prepareFailure}"),
                    )
                }
                return@launch
            }

            _state.update { it.copy(bootStage = BootStage.CheckingPr10Root) }
            val spec = ProotCommand.shell(
                paths.toProotPaths(),
                "echo PROOT_OK; id -u; uname -m; test -x ${ProotCommand.CODEX_BIN} && echo CODEX_BIN_OK",
            )
            val result = ProcessRunner().run(spec.argv, spec.env, timeoutMs = 120_000)
            val passed = result.exitCode == 0 &&
                result.stdout.contains("PROOT_OK") &&
                result.stdout.contains("CODEX_BIN_OK")
            val output = buildString {
                appendLine("exit=${result.exitCode}")
                appendLine("--- stdout ---")
                append(result.stdout)
                if (result.stderr.isNotBlank()) {
                    appendLine("--- stderr ---")
                    append(result.stderr)
                }
            }
            _state.update {
                it.copy(
                    busy = false,
                    smokeOutput = output,
                    smokePassed = passed,
                    bootError = if (passed) null else L10n.t("PRoot 自检未通过", "PRoot 自檢未通過", "PRoot self-check failed"),
                    bootStage = if (passed) BootStage.Checking else BootStage.Failed,
                )
            }
            if (passed) {
                startEngine()
            }
        }
    }

    fun startEngine() {
        if (_state.value.engineBusy || _state.value.engineReady) return
        viewModelScope.launch { startEngineInternal() }
    }

    fun restartEngine() {
        restartEngineInternal(silent = false)
    }

    /**
     * Restarts the engine from an already-running session (e.g. switching model source between
     * ChatGPT/OpenAI and a custom provider) without re-showing the full-screen startup transition.
     */
    private fun restartEngineSilently() {
        restartEngineInternal(silent = true)
    }

    private fun restartEngineInternal(silent: Boolean) {
        val threadId = currentSessionThreadId()
        engine.stop()
        _state.update {
            it.copy(
                engineReady = false,
                engineBusy = false,
                engineState = L10n.t("未启动", "未啟動", "Not started"),
                silentEngineRestart = silent,
            )
        }
        viewModelScope.launch {
            val started = try {
                startEngineInternal()
            } finally {
                _state.update { it.copy(silentEngineRestart = false) }
            }
            if (started && threadId != null && currentSessionThreadId() == threadId) {
                loadThread(threadId)
            }
        }
    }

    private suspend fun startEngineInternal(): Boolean {
        val app = getApplication<Application>()
        val paths = RuntimePaths.from(app)
        _state.update {
            it.copy(engineBusy = true, loginHint = null, turnError = null, bootSteps = emptyList())
        }
        // Always run prepare: when already bootstrapped its fast path refreshes
        // resolv.conf for the current network and ensures the CA bundle.
        val prepared = RuntimeBootstrap(app, paths).prepare { step ->
            _state.update { it.copy(bootSteps = it.bootSteps + step) }
        }
        if (prepared.isFailure) {
            val message = prepared.exceptionOrNull()?.message ?: L10n.t("未知错误", "未知錯誤", "Unknown error")
            _state.update {
                it.copy(
                    engineBusy = false,
                    bootStage = BootStage.Failed,
                    bootError = L10n.t("环境准备失败：$message", "環境準備失敗：$message", "Environment preparation failed: $message"),
                )
            }
            return false
        }
        // Refresh custom provider model lists from each vendor's cloud before writing the
        // Codex catalog, so the running engine sees the newest models on every startup.
        val currentProviders = syncCustomProviderModels(_state.value.providers)
        val selectedProvider = _state.value.selectedProvider
        installProviderConfig(paths.rootfs, currentProviders, selectedProvider)
            .onSuccess {
                if (currentProviders.isNotEmpty()) {
                    val catalogMode = if (selectedProvider == ModelProviders.OPENAI) "ChatGPT cloud model catalog" else "static model catalog"
                    AppLog.log("INFO", "provider", "Installed ${currentProviders.size} custom provider(s) ($catalogMode, bridge port=${providerBridge.port})")
                }
            }
            .onFailure { failure -> AppLog.log("WARN", "provider", "Failed to install custom providers: ${failure.message ?: failure}") }
        val proxyUrl = SystemProxy.detect(app)
        _state.update {
            it.copy(systemProxyEnabled = proxyUrl != null, bootStage = BootStage.EngineStarting)
        }
        val usingCustomProvider = selectedProvider != ModelProviders.OPENAI &&
            currentProviders.any { it.id == selectedProvider }
        // Custom (third-party) providers cannot use ChatGPT cloud Apps. Leaving the bundled
        // codex_apps catalog enabled injects ~330 tool definitions (~190k tokens) into every
        // request, wasting most of the context window before the user has typed anything.
        val engineArgs = if (usingCustomProvider) {
            AppLog.log("INFO", "engine", "Custom provider active: disabling ChatGPT cloud apps tools to shrink the prompt prefix")
            listOf("-c", "features.apps=false")
        } else {
            emptyList()
        }
        val startedAt = System.currentTimeMillis()
        AppLog.log("INFO", "engine", "Starting Codex engine (proxy=${proxyUrl != null}, provider=$selectedProvider)")
        val result = engine.start(proxyUrl, ModelProviders.envFor(currentProviders), engineArgs)
        val elapsed = System.currentTimeMillis() - startedAt
        return if (result.isSuccess) {
            _state.update {
                it.copy(
                    engineBusy = false,
                    bootStage = BootStage.Ready,
                    loginHint = L10n.t("引擎就绪，用时 $elapsed ms", "引擎就緒，用時 $elapsed ms", "Engine ready in $elapsed ms"),
                )
            }
            refreshAccount()
            refreshModels()
            refreshThreads()
            refreshProviderBalances()
            true
        } else {
            val message = result.exceptionOrNull()?.message ?: L10n.t("未知错误", "未知錯誤", "Unknown error")
            _state.update {
                it.copy(
                    engineBusy = false,
                    bootStage = BootStage.Failed,
                    bootError = L10n.t("引擎启动失败：$message", "引擎啟動失敗：$message", "Engine failed to start: $message"),
                    loginHint = L10n.t("引擎启动失败：$message", "引擎啟動失敗：$message", "Engine failed to start: $message"),
                )
            }
            false
        }
    }

    fun stopEngine() {
        engine.stop()
        pendingLoginId = null
        _state.update {
            it.copy(
                engineBusy = false,
                loginPending = false,
                loginUrl = null,
                deviceCode = null,
                turnRunning = false,
                modelsSummary = null,
            )
        }
    }

    fun clearAndRetry() {
        if (_state.value.busy) return
        engine.stop()
        val paths = RuntimePaths.from(getApplication())
        viewModelScope.launch {
            _state.value = AppUiState(busy = true, bootSteps = listOf(L10n.t("清除运行环境", "清除執行環境", "Clearing runtime")))
            withContext(Dispatchers.IO) {
                deleteRecursively(paths.runtimeDir)
            }
            _state.value = AppUiState()
            bootstrapAndCheck()
        }
    }

    // ---- account / login ------------------------------------------------------------------

    fun refreshAccount() {
        if (engine.state.value !is CodexEngine.State.Ready) return
        viewModelScope.launch {
            val read = runCatching { engine.account() }
            val account = read.getOrNull()
            val loggedIn = read.isSuccess && account != null
            val readError = read.exceptionOrNull()
            if (readError != null) {
                AppLog.log("WARN", "account", "Account status unavailable: ${readError.message ?: readError}")
            } else {
                AppLog.log(
                    "INFO",
                    "account",
                    if (account == null) "Not signed in" else "Signed in: ${account.string("type") ?: "unknown"}",
                )
            }
            if (loggedIn && _state.value.skipLogin) {
                prefs.edit().remove(KEY_SKIP_LOGIN).apply()
                _state.update { it.copy(skipLogin = false) }
            }
            _state.update { it.copy(accountLabel = describeAccount(account), accountPlanType = account?.string("planType"), loggedIn = loggedIn) }
            if (loggedIn) refreshUsage()
            if (loggedIn) checkForUpdatesOnStart()
            if (loggedIn && navigator.current == Screen.Onboarding) {
                navigator.reset(Screen.Session(null))
                syncNavigation()
                refreshThreads()
                if (_state.value.appMode == AppMode.CHATGPT) refreshChatGpt()
            } else if (
                navigator.current != Screen.Onboarding &&
                LoginFlowPolicy.shouldReturnToOnboarding(read.isSuccess, loggedIn, _state.value.skipLogin)
            ) {
                navigator.reset(Screen.Onboarding)
                syncNavigation()
            }
        }
    }

    /**
     * Re-reads the plan-scoped model catalog from the app-server. The catalog mirrors the
     * OpenAI cloud (subscription tier, model renames/additions/removals), so this is called on
     * engine start, sign-in/out, app foreground, account updates and model-availability errors —
     * never from a hardcoded list. [force] bypasses the notification throttle; concurrent calls
     * coalesce into the running one.
     */
    fun refreshModels(force: Boolean = true) {
        if (engine.state.value !is CodexEngine.State.Ready) return
        if (modelsRefreshJob?.isActive == true) return
        val now = System.currentTimeMillis()
        if (!force && !ModelSyncRules.shouldAutoRefresh(lastAutoModelsRefreshAt, now)) return
        lastAutoModelsRefreshAt = now
        modelsRefreshJob = viewModelScope.launch {
            _state.update { it.copy(modelsRefreshing = true) }
            try {
                val providers = _state.value.providers
                val baseModels = runCatching { engine.listModels() }.getOrNull().orEmpty().filter { !it.hidden }
                val merged = baseModels.toMutableList()
                for (provider in providers) {
                    // app-server 0.180 ignores modelProvider on model/list and returns the OpenAI
                    // catalog, so custom providers use the model IDs configured by the user.
                    merged += ModelProviders.syntheticModels(provider).mapIndexed { index, model ->
                        if (index == 0) model.copy(isDefault = true) else model
                    }
                }
                _state.update { current ->
                    val configuredProvider = current.selectedProvider.takeIf { pid ->
                        pid == ModelProviders.OPENAI || current.providers.any { it.id == pid }
                    } ?: ModelProviders.OPENAI
                    val scoped = merged.filter { it.providerId == configuredProvider.takeIf { it != ModelProviders.OPENAI } }
                    val activeProvider = if (configuredProvider != ModelProviders.OPENAI && scoped.isEmpty()) ModelProviders.OPENAI else configuredProvider
                    val providerKey = activeProvider.takeIf { it != ModelProviders.OPENAI }
                    val list = if (providerKey != null) merged.filter { it.providerId == providerKey } else merged.filter { it.providerId == null }
                    val default = list.firstOrNull { it.isDefault } ?: list.firstOrNull()
                    val keepSaved = current.selectedModel?.takeIf { id -> list.any { it.model == id || it.id == id } }
                    val selected = keepSaved ?: default?.model
                    val selectedInfo = list.firstOrNull { it.model == selected || it.id == selected }
                    val savedEffort = current.selectedEffort
                    val customWithoutEffort = selectedInfo != null && selectedInfo.providerId != null &&
                        selectedInfo.supportedReasoningEfforts.isEmpty()
                    val effort = when {
                        customWithoutEffort -> null
                        selectedInfo == null -> savedEffort
                        savedEffort != null && (selectedInfo.supportedReasoningEfforts.isEmpty() || savedEffort in selectedInfo.supportedReasoningEfforts) -> savedEffort
                        selectedInfo.defaultReasoningEffort.isNotBlank() -> selectedInfo.defaultReasoningEffort
                        else -> null
                    }
                    val tierIds = selectedInfo?.serviceTiers.orEmpty().map { it.id }
                    val savedTier = current.selectedServiceTier
                    val tier = when {
                        savedTier == null -> null
                        savedTier in tierIds -> savedTier
                        else -> selectedInfo?.defaultServiceTier?.takeIf { it in tierIds }
                    }
                    current.copy(
                        models = merged,
                        modelsSummary = when {
                            default == null -> L10n.t("未获取到可用模型", "未取得可用模型", "No available models found")
                            else -> L10n.t("${default.displayName}（${default.model}），可用 ${list.size} 个", "${default.displayName}（${default.model}），可用 ${list.size} 個", "${default.displayName} (${default.model}), ${list.size} available")
                        },
                        modelsRefreshing = false,
                        modelsUpdatedAt = System.currentTimeMillis(),
                        selectedModel = selected,
                        selectedEffort = effort,
                        selectedProvider = activeProvider,
                        selectedServiceTier = tier,
                    )
                }
            } catch (t: CancellationException) {
                throw t
            } catch (t: Throwable) {
                AppLog.log("WARN", "model", "Model catalog refresh failed: ${t.message ?: t}")
                _state.update { it.copy(modelsRefreshing = false) }
            }
        }
    }

    /** Throttled variant for notification/error/periodic triggers. */
    fun refreshModelsThrottled() {
        refreshModels(force = false)
    }

    /** Called when the app returns to the foreground: plan changes made elsewhere land here. */
    fun onAppForegrounded() {
        resumeInstallAfterUnknownSources()
        resumePendingPhoneControlIfEnabled()
        checkForUpdatesThrottled()
        if (!_state.value.engineReady) {
            if (_state.value.providers.isNotEmpty()) refreshProviderBalancesThrottled()
            return
        }
        AppLog.log("INFO", "model", "App foregrounded; syncing account and cloud model catalog")
        refreshAccount()
        refreshModels()
        if (_state.value.appMode == AppMode.CHATGPT) refreshChatGptModelsOnly()
        refreshProviderBalancesThrottled()
    }

    /**
     * Every engine TTL (~5 minutes) while the ViewModel lives, re-sync the account and the
     * cloud model catalog so plan upgrades and server-side model changes show up without
     * restarting the engine or re-logging in.
     */
    private fun startModelsAutoRefresh() {
        if (modelsAutoRefreshJob?.isActive == true) return
        modelsAutoRefreshJob = viewModelScope.launch {
            while (isActive) {
                delay(ModelSyncRules.AUTO_REFRESH_INTERVAL_MS)
                if (!_state.value.engineReady) continue
                refreshAccount()
                refreshModelsThrottled()
                if (_state.value.appMode == AppMode.CHATGPT) refreshChatGptModelsOnly()
                refreshProviderBalancesThrottled()
            }
        }
    }

    /**
     * Queries each vendor's `GET .../models` endpoint before the engine starts and merges any
     * new chat models into the provider's configured list. Failures keep the saved list as-is.
     */
    private suspend fun syncCustomProviderModels(providers: List<CustomModelProvider>): List<CustomModelProvider> {
        if (providers.isEmpty()) return providers
        val proxyUrl = SystemProxy.detect(getApplication())
        val updated = withContext(Dispatchers.IO) {
            coroutineScope {
                providers.map { provider ->
                    async {
                        val host = runCatching { URI(provider.baseUrl.trim()).host }.getOrNull()?.lowercase().orEmpty()
                        val loopback = host == "127.0.0.1" || host == "localhost" || host == "::1" || host == "[::1]"
                        if (provider.apiKey.isBlank() && !loopback) return@async provider
                        val remote = runCatching {
                            ProviderModelFetcher.fetch(
                                provider.format,
                                provider.baseUrl,
                                provider.apiKey,
                                proxyUrl,
                                connectTimeoutMs = 4_000,
                                readTimeoutMs = 8_000,
                            )
                        }.onFailure { failure ->
                            AppLog.log("WARN", "provider", "Cloud model sync failed for ${provider.id}: ${failure.message ?: failure}")
                        }.getOrNull().orEmpty()
                        if (remote.isEmpty()) return@async provider
                        AppLog.log("INFO", "provider", "Cloud model list fetched for ${provider.id}: ${remote.size} model(s)")
                        val merged = ProviderModelFetcher.mergeForSync(provider.models, remote)
                        if (merged == provider.models) {
                            provider
                        } else {
                            AppLog.log("INFO", "provider", "Synced cloud models for ${provider.id}: ${merged.size} model(s) [${merged.joinToString(",")}]")
                            provider.copy(models = merged)
                        }
                    }
                }.awaitAll()
            }
        }
        if (updated == providers) return providers
        _state.update { it.copy(providers = updated) }
        prefs.edit().putString(KEY_PROVIDERS, ModelProviders.encode(updated)).apply()
        return updated
    }

    /**
     * Queries balance/quota for every custom provider using its stored API key. Prepaid providers
     * return balance + spend; subscription plans return remaining windows + expiry date.
     */
    fun refreshProviderBalances() {
        val providers = _state.value.providers
        if (providers.isEmpty()) {
            _state.update { it.copy(providerBalances = emptyMap(), providerBalancesLoading = false) }
            return
        }
        if (providerBalancesJob?.isActive == true) return
        lastProviderBalancesAt = System.currentTimeMillis()
        val proxyUrl = SystemProxy.detect(getApplication())
        providerBalancesJob = viewModelScope.launch {
            _state.update { it.copy(providerBalancesLoading = true) }
            val results = withContext(Dispatchers.IO) {
                coroutineScope {
                    providers.map { provider ->
                        async {
                            runCatching { ProviderBalanceFetcher.fetch(provider, proxyUrl) }.getOrElse { failure ->
                                ProviderBalance(
                                    providerId = provider.id,
                                    providerName = provider.name,
                                    kind = ProviderBalanceKind.UNSUPPORTED,
                                    error = failure.message?.take(200) ?: failure.javaClass.simpleName,
                                    updatedAt = System.currentTimeMillis(),
                                )
                            }
                        }
                    }.awaitAll()
                }
            }
            results.forEach { balance ->
                if (balance.error != null) {
                    AppLog.log("WARN", "balance", "Balance query failed for ${balance.providerId}: ${balance.error}")
                } else {
                    AppLog.log("INFO", "balance", "Balance updated for ${balance.providerId}: kind=${balance.kind}")
                }
            }
            val ids = providers.map { it.id }.toSet()
            _state.update { current ->
                val map = current.providerBalances.toMutableMap()
                map.keys.retainAll(ids)
                results.forEach { balance -> map[balance.providerId] = balance }
                current.copy(providerBalances = map, providerBalancesLoading = false)
            }
        }
    }

    /** Foreground/dialog variant that skips queries made within the last minute. */
    fun refreshProviderBalancesThrottled() {
        if (System.currentTimeMillis() - lastProviderBalancesAt < 60_000L) return
        refreshProviderBalances()
    }

    fun skipLogin() {
        if (_state.value.loggedIn) return
        val current = _state.value
        prefs.edit()
            .putBoolean(KEY_SKIP_LOGIN, true)
            .putString(KEY_APP_MODE, AppMode.CODEX.stored)
            .apply()
        pendingLoginId = null
        _state.update {
            it.copy(
                skipLogin = true,
                appMode = AppMode.CODEX,
                loginPending = false,
                loginHint = null,
                loginUrl = null,
                deviceCode = null,
            )
        }
        navigator.reset(Screen.Session(null))
        val providerIds = current.providers.map { it.id }
        val target = LoginFlowPolicy.preferredCustomProviderId(providerIds, current.selectedProvider)
        if (target == null) {
            navigator.push(Screen.Providers)
            syncNavigation()
            _state.update {
                it.copy(
                    notice = L10n.t(
                        "已跳过 ChatGPT 登录，请先添加一个模型来源",
                        "已跳過 ChatGPT 登入，請先新增一個模型來源",
                        "ChatGPT sign-in skipped. Add a model provider to get started.",
                    ),
                )
            }
        } else {
            syncNavigation()
            if (target != current.selectedProvider) {
                selectProvider(target)
            } else {
                refreshModels()
            }
            refreshThreads()
            refreshProviderBalances()
        }
        AppLog.log("INFO", "app", "Skipped ChatGPT sign-in; custom model mode enabled (provider=${target ?: "none"})")
    }

    fun openSignIn() {
        prefs.edit().putBoolean(KEY_SKIP_LOGIN, false).apply()
        _state.update { it.copy(skipLogin = false) }
        navigator.reset(Screen.Onboarding)
        syncNavigation()
    }

    fun loginWithBrowser() {
        if (!_state.value.engineReady) return
        viewModelScope.launch {
            _state.update {
                it.copy(
                    loginPending = true,
                    loginHint = L10n.t("正在创建浏览器登录…", "正在建立瀏覽器登入…", "Creating browser sign-in…"),
                    loginUrl = null,
                    deviceCode = null,
                    turnError = null,
                )
            }
            runCatching { engine.beginBrowserLogin() }
                .onSuccess { login ->
                    pendingLoginId = login.loginId
                    _state.update {
                        it.copy(
                            loginUrl = login.authUrl,
                            loginHint = L10n.t("已打开浏览器，请在手机上完成 ChatGPT 登录", "已開啟瀏覽器，請在手機上完成 ChatGPT 登入", "Browser opened. Complete ChatGPT sign-in on your phone."),
                        )
                    }
                    openUrl(login.authUrl, L10n.t("无法打开浏览器", "無法開啟瀏覽器", "Could not open the browser"))
                }
                .onFailure { failure ->
                    _state.update {
                        it.copy(
                            loginPending = false,
                            loginHint = L10n.t("创建浏览器登录失败：${failure.message ?: failure}", "建立瀏覽器登入失敗：${failure.message ?: failure}", "Failed to create browser sign-in: ${failure.message ?: failure}"),
                        )
                    }
                }
        }
    }

    fun loginWithDeviceCode() {
        if (!_state.value.engineReady) return
        viewModelScope.launch {
            _state.update {
                it.copy(
                    loginPending = true,
                    loginHint = L10n.t("正在获取设备码…", "正在取得裝置碼…", "Requesting device code…"),
                    loginUrl = null,
                    deviceCode = null,
                    turnError = null,
                )
            }
            runCatching { engine.beginDeviceLogin() }
                .onSuccess { login ->
                    pendingLoginId = login.loginId
                    _state.update {
                        it.copy(
                            deviceCode = DeviceCodeInfo(login.verificationUrl, login.userCode),
                            loginHint = L10n.t("请在浏览器中输入验证码完成登录", "請在瀏覽器中輸入驗證碼完成登入", "Enter the code in your browser to finish signing in"),
                        )
                    }
                    openUrl(login.verificationUrl, L10n.t("无法打开设备码页面", "無法開啟裝置碼頁面", "Could not open the device code page"))
                }
                .onFailure { failure ->
                    _state.update {
                        it.copy(
                            loginPending = false,
                            loginHint = L10n.t("获取设备码失败：${failure.message ?: failure}", "取得裝置碼失敗：${failure.message ?: failure}", "Failed to get device code: ${failure.message ?: failure}"),
                        )
                    }
                }
        }
    }

    fun reopenLoginUrl() {
        val url = _state.value.loginUrl ?: _state.value.deviceCode?.verificationUrl ?: return
        openUrl(url, L10n.t("无法打开浏览器", "無法開啟瀏覽器", "Could not open the browser"))
    }

    fun logout() {
        stopLoop(showNotice = false)
        prefs.edit().remove(KEY_SKIP_LOGIN).apply()
        chatGptStreamGen.incrementAndGet()
        chatGptStreamJob?.cancel()
        chatGptListJob?.cancel()
        chatGptDetailJob?.cancel()
        viewModelScope.launch {
            runCatching { engine.logout() }
            pendingLoginId = null
            threadsRequestId.incrementAndGet()
            _state.update {
                it.copy(
                    accountLabel = L10n.t("未登录", "未登入", "Signed out"),
                    accountPlanType = null,
                    loggedIn = false,
                    skipLogin = false,
                    loginPending = false,
                    loginHint = null,
                    loginUrl = null,
                    deviceCode = null,
                    threads = emptyList(),
                    threadsLoading = false,
                    threadsError = null,
                    threadView = null,
                    threadLoading = false,
                    threadError = null,
                    pendingApprovals = emptyList(),
                    sending = false,
                    chatGptTab = ChatGptTab.CHAT,
                    chatGptModels = emptyList(),
                    chatGptConversations = emptyList(),
                    chatGptListLoading = false,
                    chatGptListError = null,
                    chatGptSelectedId = null,
                    chatGptTitle = null,
                    chatGptMessages = emptyList(),
                    chatGptStreamingText = "",
                    chatGptLoading = false,
                    chatGptSending = false,
                    chatGptError = null,
                    chatGptInput = "",
                    chatGptParentId = null,
                    chatGptIncognito = false,
                    chatGptShowIncognitoIntro = false,
                    chatGptStreamingThinkingSummary = null,
                    chatGptStreamingThinkingText = "",
                    chatGptStreamingRecap = null,
                    profile = null,
                    avatarBitmap = null,
                    avatarLoadedUrl = null,
                    chatGptUsage = null,
                    codexUsage = null,
                    tokenUsage = null,
                    threadTokenUsage = null,
                    usageUpdatedAt = 0L,
                    notice = null,
                    mcpServers = emptyList(),
                    mcpError = null,
                    mcpMessage = null,
                    mcpAuthPending = null,
                )
            }
            // The catalog is plan-scoped; after signing out the picker must drop to the
            // signed-out list instead of keeping the logged-in models.
            refreshModels()
            navigator.reset(Screen.Onboarding)
            syncNavigation()
        }
    }

    // ---- threads --------------------------------------------------------------------------

    fun refreshThreads() {
        if (engine.state.value !is CodexEngine.State.Ready) return
        val requestId = threadsRequestId.incrementAndGet()
        viewModelScope.launch {
            _state.update { it.copy(threadsLoading = true, threadsError = null) }
            val search = _state.value.search.trim().takeIf { it.isNotEmpty() }
            val result = runCatching { engine.listThreads(limit = 30, searchTerm = search) }
            if (requestId != threadsRequestId.get()) return@launch
            result
                .onSuccess { page ->
                    _state.update { it.copy(threadsLoading = false, threads = page.threads, threadsError = null) }
                }
                .onFailure { failure ->
                    _state.update {
                        it.copy(threadsLoading = false, threadsError = failure.message ?: failure.toString())
                    }
                }
        }
    }

    fun updateSearch(text: String) {
        _state.update { it.copy(search = text) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(300)
            refreshThreads()
        }
    }

    fun renameThread(threadId: String, name: String) {
        viewModelScope.launch {
            runCatching { engine.renameThread(threadId, name) }
                .onSuccess { refreshThreads() }
                .onFailure { failure ->
                    _state.update { it.copy(threadsError = L10n.t("重命名失败：${failure.message ?: failure}", "重新命名失敗：${failure.message ?: failure}", "Rename failed: ${failure.message ?: failure}")) }
                }
        }
    }

    fun archiveThread(threadId: String) {
        viewModelScope.launch {
            runCatching { engine.archiveThread(threadId) }
                .onSuccess {
                    if (activeThreadId() == threadId) navigateToHome() else refreshThreads()
                }
                .onFailure { failure ->
                    _state.update { it.copy(threadsError = L10n.t("归档失败：${failure.message ?: failure}", "封存失敗：${failure.message ?: failure}", "Archive failed: ${failure.message ?: failure}")) }
                }
        }
    }

    fun deleteThread(threadId: String) {
        viewModelScope.launch {
            runCatching { engine.deleteThread(threadId) }
                .onSuccess {
                    if (activeThreadId() == threadId) {
                        navigateToHome()
                    } else {
                        refreshThreads()
                    }
                }
                .onFailure { failure ->
                    _state.update { it.copy(threadsError = L10n.t("删除失败：${failure.message ?: failure}", "刪除失敗：${failure.message ?: failure}", "Delete failed: ${failure.message ?: failure}")) }
                }
        }
    }

    fun renameCurrentThread(name: String) {
        val threadId = _state.value.threadView?.threadId ?: currentSessionThreadId() ?: return
        renameThread(threadId, name)
    }

    fun archiveCurrentThread() {
        val threadId = _state.value.threadView?.threadId ?: currentSessionThreadId() ?: return
        archiveThread(threadId)
    }

    fun deleteCurrentThread() {
        val threadId = _state.value.threadView?.threadId ?: currentSessionThreadId() ?: return
        deleteThread(threadId)
    }

    // ---- navigation -----------------------------------------------------------------------

    /** Thread shown on screen, including home-started conversations whose screen threadId is null. */
    private fun activeThreadId(): String? = _state.value.threadView?.threadId ?: currentSessionThreadId()

    fun newThread() {
        stopLoop(showNotice = false)
        stopOverlayWorkOnLeave(targetThreadId = null)
        if (navigator.current == Screen.Session(null)) {
            _state.update { it.withoutActiveThread() }
            KzlDiveState.setWorkTokens(null)
            return
        }
        navigateToHome()
    }

    fun openThread(threadId: String?) {
        if (threadId == null) {
            newThread()
            return
        }
        if (navigator.current == Screen.Session(threadId)) return
        stopOverlayWorkOnLeave(targetThreadId = threadId)
        navigator.push(Screen.Session(threadId))
        syncNavigation()
        loadThread(threadId)
    }

    /**
     * Stops overlay-owned work (phone-use turns and kzldive-driven turns) when the visible
     * conversation changes. Otherwise a phone-use turn would keep tapping the phone after the
     * user opened another chat, while the hidden thread's updates no longer reach the bubble.
     */
    private fun stopOverlayWorkOnLeave(targetThreadId: String?) {
        val turnId = overlayTurnId ?: return
        val threadId = overlayThreadId
        if (targetThreadId != null && threadId == targetThreadId) return
        AppLog.log(
            "WARN",
            "overlay",
            "Leaving conversation with overlay work; stopping thread=$threadId turn=$turnId dive=${KzlDiveState.active.value}",
        )
        emergencyStoppedTurnIds.add(turnId)
        if (KzlDiveState.active.value) {
            KzlDiveState.markEmergencyStopping()
            KzlDiveService.stop(getApplication())
        }
        if (threadId != null) {
            viewModelScope.launch {
                runCatching { engine.interrupt(threadId, turnId) }
                delay(8_000L)
                emergencyStoppedTurnIds.remove(turnId)
                phoneUseTurnIds.remove(turnId)
            }
        }
        clearOverlayWork()
    }

    private fun clearOverlayWork() {
        overlayThreadId = null
        overlayTurnId = null
        overlayReminderTurnId = null
        pendingDiveGoal = null
        KzlDiveState.resetWork()
        KzlDiveState.setWorkTokens(null)
    }

    /**
     * Slash commands that need a thread (goal, review) reuse the open one, or create a fresh engine
     * thread and attach an empty [ThreadView] to the current session — the same state a first
     * [send] produces. A brand-new thread has no rollout on disk yet, so opening it through
     * [openThread]/[loadThread] (which call readThread) would fail with "no rollout found".
     */
    private suspend fun ensureCommandThread(): String {
        val existing = _state.value.threadView?.threadId ?: currentSessionThreadId()
        if (existing != null) {
            if (_state.value.threadView?.threadId != existing) {
                engine.resumeThread(
                    existing,
                    _state.value.selectedModel,
                    _state.value.selectedEffort,
                    _state.value.runMode.approvalPolicy,
                    modelProvider = activeProviderKey(),
                    serviceTier = _state.value.selectedServiceTier,
                )
                _state.update { current ->
                    if (current.threadView == null) {
                        current.copy(threadView = ThreadView(existing), threadError = null, threadLoading = false)
                    } else {
                        current
                    }
                }
            }
            return existing
        }
        val newId = engine.startNewThread(
            _state.value.selectedModel,
            _state.value.selectedEffort,
            _state.value.runMode.approvalPolicy,
            modelProvider = activeProviderKey(),
            serviceTier = _state.value.selectedServiceTier,
        )
        _state.update { current ->
            if (current.threadView == null) {
                current.copy(threadView = ThreadView(newId), threadError = null, threadLoading = false)
            } else {
                current
            }
        }
        return newId
    }

    fun reloadCurrentThread() {
        val threadId = currentSessionThreadId() ?: return
        loadThread(threadId)
    }

    private fun loadThread(threadId: String) {
        viewModelScope.launch {
            _state.update { it.copy(threadLoading = true, threadError = null, threadView = null, threadTokenUsage = null) }
            KzlDiveState.setWorkTokens(null)
            val result = runCatching {
                val model = _state.value.selectedModel
                val effort = _state.value.selectedEffort
                val resumed = engine.resumeThread(
                    threadId,
                    model,
                    effort,
                    _state.value.runMode.approvalPolicy,
                    modelProvider = activeProviderKey(),
                    serviceTier = _state.value.selectedServiceTier,
                )
                val thread = engine.readThread(threadId, includeTurns = true)
                Pair(ThreadEventReducer.seedFromThread(thread), planModeFromResume(resumed))
            }
            result
                .onSuccess { loaded ->
                    val view = loaded.first
                    val resumedPlanMode = loaded.second
                    val mergedView = TurnMetricsStore.mergeInto(view, loadTurnMetrics())
                    _state.update { current ->
                        if (currentSessionThreadId() == threadId) {
                            current.copy(
                                threadLoading = false,
                                threadView = mergedView,
                                threadError = null,
                                planMode = resumedPlanMode,
                            )
                        } else {
                            current
                        }
                    }
                    syncOverlayTokens()
                    if (currentSessionThreadId() == threadId) {
                        viewModelScope.launch {
                            val usage = runCatching { engine.readThreadTokenUsage(threadId) }.getOrNull() ?: return@launch
                            if (_state.value.threadView?.threadId == threadId && _state.value.threadTokenUsage == null) {
                                _state.update { current ->
                                    val tv = current.threadView
                                    val seeded = if (tv != null && tv.threadId == threadId && tv.cumulativeTokens == null) {
                                        tv.copy(
                                            cumulativeTokens = com.kkkzheli.codexandroid.protocol.TokenUsage(
                                                inputTokens = usage.inputTokens,
                                                outputTokens = usage.outputTokens,
                                                totalTokens = usage.totalTokens,
                                            ),
                                        )
                                    } else {
                                        tv
                                    }
                                    current.copy(threadTokenUsage = usage, threadView = seeded)
                                }
                                syncOverlayTokens()
                            }
                        }
                    }
                }
                .onFailure { failure ->
                    _state.update { current ->
                        if (currentSessionThreadId() == threadId) {
                            current.copy(
                                threadLoading = false,
                                threadError = failure.message ?: failure.toString(),
                            )
                        } else {
                            current
                        }
                    }
                }
        }
    }

    fun openSettings() {
        navigator.push(Screen.Settings)
        syncNavigation()
    }

    fun back(): Boolean {
        val previous = navigator.current
        val popped = navigator.pop()
        if (!popped) return false
        syncNavigation()
        when (val current = navigator.current) {
            is Screen.Session -> {
                val targetId = current.threadId
                when {
                    targetId == null -> {
                        // Returning from Settings/another screen to the home composer must keep a
                        // conversation that was started there (its screen threadId is still null);
                        // only popping back out of an opened thread clears it.
                        if (previous is Screen.Session) {
                            stopOverlayWorkOnLeave(targetThreadId = null)
                            _state.update { it.withoutActiveThread() }
                            KzlDiveState.setWorkTokens(null)
                        } else {
                            stopOverlayWorkOnLeave(targetThreadId = _state.value.threadView?.threadId)
                            _state.update { it.copy(threadError = null) }
                        }
                    }

                    _state.value.threadView?.threadId != targetId -> {
                        stopOverlayWorkOnLeave(targetThreadId = targetId)
                        loadThread(targetId)
                    }
                }
            }

            else -> Unit
        }
        return true
    }

    private fun navigateToHome() {
        stopOverlayWorkOnLeave(targetThreadId = null)
        navigator.reset(Screen.Session(null))
        _state.update {
            it.withoutActiveThread().copy(sending = false)
        }
        KzlDiveState.setWorkTokens(null)
        syncNavigation()
        refreshThreads()
    }

    private fun currentSessionThreadId(): String? = (_state.value.screen as? Screen.Session)?.threadId

    private fun syncNavigation() {
        _state.update { it.copy(screen = navigator.current, canGoBack = navigator.stack.size > 1) }
    }

    // ---- session --------------------------------------------------------------------------

    fun updateInput(text: String) {
        _state.update { it.copy(input = text) }
    }

    fun dismissThreadError() {
        _state.update { it.copy(threadError = null) }
    }

    private fun activeProviderKey(state: AppUiState = _state.value): String? =
        state.selectedProvider.takeIf { it != ModelProviders.OPENAI && state.providers.any { provider -> provider.id == it } }

    private fun activeProviderModels(state: AppUiState = _state.value): List<ModelInfo> {
        val key = state.selectedProvider.takeIf { it == ModelProviders.OPENAI || state.providers.any { provider -> provider.id == it } }
            ?: ModelProviders.OPENAI
        val providerKey = key.takeIf { it != ModelProviders.OPENAI }
        return state.models.filter { it.providerId == providerKey }
    }

    private fun selectModelInternal(model: String) {
        _state.update { current ->
            val info = activeProviderModels(current).firstOrNull { it.model == model || it.id == model }
            val customWithoutEffort = info != null && info.providerId != null && info.supportedReasoningEfforts.isEmpty()
            val effort = when {
                customWithoutEffort -> null
                current.selectedEffort != null && info != null &&
                    (info.supportedReasoningEfforts.isEmpty() || current.selectedEffort in info.supportedReasoningEfforts) -> current.selectedEffort
                info != null && info.defaultReasoningEffort.isNotBlank() -> info.defaultReasoningEffort
                info == null -> current.selectedEffort
                else -> null
            }
            val tierIds = info?.serviceTiers.orEmpty().map { it.id }
            val tier = when {
                current.selectedServiceTier == null -> null
                current.selectedServiceTier in tierIds -> current.selectedServiceTier
                else -> info?.defaultServiceTier?.takeIf { it in tierIds }
            }
            current.copy(selectedModel = model, selectedEffort = effort, selectedServiceTier = tier)
        }
        saveModelPrefs()
    }

    fun selectModel(model: String) {
        selectModelInternal(model)
    }

    fun selectEffort(effort: String) {
        _state.update { it.copy(selectedEffort = effort) }
        saveModelPrefs()
    }

    fun selectServiceTier(tierId: String?) {
        val current = _state.value
        val info = activeProviderModels(current).firstOrNull { it.model == current.selectedModel || it.id == current.selectedModel }
        val tier = tierId?.takeIf { id -> info?.serviceTiers?.any { it.id == id } == true }
        if (tier == current.selectedServiceTier) return
        val tierName = info?.serviceTiers?.firstOrNull { it.id == tier }?.name ?: tier
        _state.update {
            it.copy(
                selectedServiceTier = tier,
                notice = if (tier == null) {
                    L10n.t("已切换为标准速度", "已切換為標準速度", "Switched to Standard speed")
                } else {
                    L10n.t("已开启 $tierName 加速（速度更快，会消耗更多额度）", "已開啟 $tierName 加速（速度更快，會消耗更多額度）", "$tierName speed enabled (faster, uses more allowance)")
                },
            )
        }
        saveModelPrefs()
        AppLog.log("INFO", "model", "Service tier -> ${tier ?: "default"}")
    }

    fun toggleFastSpeed() {
        val current = _state.value
        val info = activeProviderModels(current).firstOrNull { it.model == current.selectedModel || it.id == current.selectedModel }
        val tiers = info?.serviceTiers.orEmpty()
        if (tiers.isEmpty()) {
            val message = L10n.t(
                "当前模型/账号未提供提速档位（Fast/Ultrafast 由官方模型目录下发）",
                "目前模型/帳號未提供加速檔位（Fast/Ultrafast 由官方模型目錄下發）",
                "No speed tiers are offered for this model/account (Fast/Ultrafast is server-advertised)",
            )
            _state.update { it.copy(notice = message) }
            return
        }
        if (current.selectedServiceTier != null) {
            selectServiceTier(null)
            return
        }
        val preferred = tiers.firstOrNull { it.id.equals("fast", ignoreCase = true) }
            ?: tiers.firstOrNull { it.name.contains("fast", ignoreCase = true) || it.name.contains("加速", ignoreCase = true) }
            ?: tiers.first()
        selectServiceTier(preferred.id)
    }

    fun selectProvider(providerId: String) {
        val current = _state.value
        val id = providerId.takeIf { it == ModelProviders.OPENAI || current.providers.any { provider -> provider.id == it } }
            ?: ModelProviders.OPENAI
        if (id == current.selectedProvider) return
        val providerKey = id.takeIf { it != ModelProviders.OPENAI }
        val scoped = current.models.filter { it.providerId == providerKey }
        val default = scoped.firstOrNull { it.isDefault } ?: scoped.firstOrNull()
        val name = ModelProviders.providerName(current.providers, id)
        val hadThread = current.threadView != null || currentSessionThreadId() != null
        _state.update {
            it.copy(
                selectedProvider = id,
                selectedModel = default?.model ?: it.selectedModel,
                selectedEffort = default?.defaultReasoningEffort?.takeIf { effort -> effort.isNotBlank() } ?: it.selectedEffort,
                selectedServiceTier = null,
                notice = L10n.t("已切换模型来源：$name", "已切換模型來源：$name", "Model source switched to $name"),
            )
        }
        saveModelPrefs()
        if (hadThread) navigateToHome()
        AppLog.log("INFO", "provider", "Active provider -> $id")
        val wasCustom = current.selectedProvider != ModelProviders.OPENAI && current.providers.any { it.id == current.selectedProvider }
        val isCustom = id != ModelProviders.OPENAI && current.providers.any { it.id == id }
        if (wasCustom != isCustom && engine.state.value is CodexEngine.State.Ready) {
            // Restarting stops the current engine, so refreshing before the restart would race
            // the shutdown and momentarily show an empty model list; the restarted engine
            // refreshes the catalog itself once it is ready.
            restartEngineSilently()
        } else {
            refreshModels()
        }
    }

    private fun installProviderConfig(
        rootfs: File,
        providers: List<CustomModelProvider>,
        activeProviderId: String,
    ): Result<Unit> {
        providerBridge.updateProviders(providers)
        val bridgePort = if (providers.any { it.format != ProviderFormat.RESPONSES }) {
            providerBridge.ensureStarted().port
        } else {
            providerBridge.port.takeIf { it > 0 }
        }
        return ModelProviders.install(
            rootfs = rootfs,
            providers = providers,
            bridgePort = bridgePort,
            bundledModelsJson = bundledModelsJson,
            baseInstructions = bundledBaseInstructions,
            activeProviderId = activeProviderId,
        )
    }

    private fun loadAssetText(name: String): String? = runCatching {
        val app = getApplication<Application>()
        app.assets.open(name).use { raw ->
            ModelProviders.decodeAssetText(raw.readBytes())
        }
    }.onFailure { failure ->
        AppLog.log("WARN", "provider", "Failed to load bundled asset $name: ${failure.message ?: failure}")
    }.getOrNull()

    private fun isCustomModelFallbackWarning(message: JsonObject): Boolean {
        if (message.string("method") != "warning" && message.string("method") != "error") return false
        val params = message["params"] as? JsonObject ?: return false
        val text = params.string("message")
            ?: ((params["error"] as? JsonObject)?.get("message") as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
            ?: return false
        if (!text.contains("Defaulting to fallback metadata")) return false
        val match = Regex("Model metadata for `([^`]+)` not found").find(text) ?: return false
        val slug = match.groupValues[1]
        val customSlugs = _state.value.providers.flatMap { it.models }.toSet()
        if (slug !in customSlugs) return false
        AppLog.log("WARN", "provider", "Suppressed fallback metadata warning for custom model $slug")
        return true
    }

    /** Saves a custom provider, rewrites config.toml and restarts the engine when running. Returns error code or null. */
    fun saveProvider(draft: ProviderDraft): String? {
        val current = _state.value
        val desiredId = ModelProviders.normalizeId(draft.id.ifBlank { draft.name })
        val models = ModelProviders.parseModels(draft.modelsText)
        ModelProviders.validate(desiredId, draft.name, draft.baseUrl, models)?.let { return it }
        if (current.providers.any { it.id == desiredId && it.id != draft.editingId }) return "id_duplicate"
        val finalKey = draft.apiKey.trim().ifEmpty {
            current.providers.firstOrNull { it.id == draft.editingId }?.apiKey.orEmpty()
        }
        val rawProvider = CustomModelProvider(
            id = desiredId,
            name = draft.name.trim(),
            baseUrl = draft.baseUrl.trim(),
            apiKey = finalKey,
            models = models,
            format = draft.format,
            efforts = draft.efforts,
            defaultEffort = draft.defaultEffort,
            contextWindow = draft.contextWindow.coerceAtLeast(0),
        )
        val provider = rawProvider.copy(
            efforts = ModelProviders.normalizedEfforts(rawProvider),
            defaultEffort = ModelProviders.normalizedDefaultEffort(rawProvider),
        )
        val updated = if (draft.editingId != null) {
            current.providers.map { if (it.id == draft.editingId) provider else it }
        } else {
            current.providers + provider
        }
        val active = LoginFlowPolicy.activeProviderAfterSave(
            currentSelected = current.selectedProvider,
            editingId = draft.editingId,
            desiredId = desiredId,
            customProviderIds = updated.map { it.id },
            preferCustom = current.skipLogin || !current.loggedIn,
        )
        _state.update { it.copy(providers = updated, selectedProvider = active) }
        prefs.edit()
            .putString(KEY_PROVIDERS, ModelProviders.encode(updated))
            .putString(KEY_PROVIDER, active)
            .apply()
        refreshProviderBalances()
        val paths = RuntimePaths.from(getApplication())
        if (paths.rootfs.isDirectory) {
            runCatching { installProviderConfig(paths.rootfs, updated, active) }.onFailure { failure ->
                AppLog.log("WARN", "provider", "Failed to write provider config: ${failure.message ?: failure}")
            }
        } else {
            providerBridge.updateProviders(updated)
        }
        AppLog.log("INFO", "provider", "Saved provider $desiredId (format=${provider.format.storageKey}, base=${provider.baseUrl}, models=${models.size})")
        if (engine.state.value is CodexEngine.State.Ready) restartEngineSilently()
        return null
    }

    fun deleteProvider(id: String) {
        val current = _state.value
        val updated = current.providers.filterNot { it.id == id }
        val active = if (current.selectedProvider == id) ModelProviders.OPENAI else current.selectedProvider
        _state.update {
            it.copy(
                providers = updated,
                selectedProvider = active,
                providerBalances = it.providerBalances - id,
                notice = L10n.t("已删除模型来源", "已刪除模型來源", "Model provider removed"),
            )
        }
        prefs.edit()
            .putString(KEY_PROVIDERS, ModelProviders.encode(updated))
            .putString(KEY_PROVIDER, active)
            .apply()
        val paths = RuntimePaths.from(getApplication())
        if (paths.rootfs.isDirectory) {
            runCatching { installProviderConfig(paths.rootfs, updated, active) }.onFailure { failure ->
                AppLog.log("WARN", "provider", "Failed to write provider config: ${failure.message ?: failure}")
            }
        } else {
            providerBridge.updateProviders(updated)
        }
        AppLog.log("INFO", "provider", "Deleted provider $id")
        if (engine.state.value is CodexEngine.State.Ready) restartEngineSilently()
    }

    fun selectRunMode(mode: RunMode) {
        _state.update { it.copy(runMode = mode) }
        prefs.edit().putString(KEY_RUN_MODE, mode.storageKey).apply()
        autoApprovePending(_state.value.pendingApprovals)
    }

    private fun autoApprovePending(approvals: List<PendingApproval>) {
        if (!_state.value.runMode.autoApproves || approvals.isEmpty()) return
        approvals.forEach { pending ->
            val result = autoApprovalResult(pending.request) ?: return@forEach
            val requestId = pending.raw["id"] ?: return@forEach
            viewModelScope.launch { engine.respondApproval(requestId, result) }
        }
    }

    private fun saveModelPrefs() {
        val current = _state.value
        prefs.edit()
            .putString(KEY_MODEL, current.selectedModel)
            .putString(KEY_EFFORT, current.selectedEffort)
            .putString(KEY_SERVICE_TIER, current.selectedServiceTier)
            .putString(KEY_PROVIDER, current.selectedProvider)
            .apply()
    }

    fun send() {
        val state = _state.value
        val text = state.input.trim()
        val attachments = state.attachments
        if ((text.isEmpty() && attachments.isEmpty()) || state.sending) return
        val session = state.screen as? Screen.Session ?: return
        if (!bypassNaturalTriggers && attachments.isEmpty()) {
            when (val trigger = NaturalLanguageTriggers.parse(text)) {
                is NaturalTrigger.KzldiveStop -> {
                    if (KzlDiveState.active.value) {
                        KzlDiveService.stop(getApplication())
                        _state.update {
                            it.copy(
                                input = "",
                                notice = L10n.t("已停止 kzldive 实时监听", "已停止 kzldive 即時監聽", "kzldive live session stopped"),
                            )
                        }
                    } else {
                        _state.update {
                            it.copy(
                                input = "",
                                notice = L10n.t("kzldive 当前未在运行", "kzldive 目前未在執行", "kzldive is not running"),
                            )
                        }
                    }
                    return
                }

                is NaturalTrigger.KzldiveStart -> {
                    runKzldiveSlash(trigger.instruction)
                    return
                }

                is NaturalTrigger.PhoneUse -> {
                    runKzlphoneuseSlash(trigger.instruction)
                    return
                }

                null -> Unit
            }
        }
        val sessionThreadId = session.threadId
        val view = state.threadView
        if (sessionThreadId != null && view == null) return
        if (view != null && view.activeTurnId != null) return
        val phoneUsePrompt = pendingPhoneUsePrompt
        val divePrompt = pendingDivePrompt
        pendingPhoneUsePrompt = false
        pendingDivePrompt = false
        val message = composeMessageText(text, attachments)
        viewModelScope.launch {
            _state.update { it.copy(sending = true, threadError = null, notice = null, input = "") }
            val model = _state.value.selectedModel
            val effort = _state.value.selectedEffort
            val approvalPolicy = _state.value.runMode.approvalPolicy
            val provider = activeProviderKey()
            val serviceTier = _state.value.selectedServiceTier
            val collaborationMode = if (_state.value.planMode) {
                currentCollaborationModel(_state.value)?.let { CollaborationModePayload.plan(it, effort) }
            } else {
                null
            }
            var resolvedThreadId: String? = view?.threadId
            val result = runCatching {
                val threadId = view?.threadId ?: engine.startNewThread(
                    model,
                    effort,
                    approvalPolicy,
                    modelProvider = provider,
                    serviceTier = serviceTier,
                ).also { newId ->
                    resolvedThreadId = newId
                    _state.update { current ->
                        if (currentSessionThreadId() == sessionThreadId && current.threadView == null) {
                            current.copy(threadView = ThreadView(newId))
                        } else {
                            current
                        }
                    }
                }
                engine.sendMessage(
                    threadId,
                    message,
                    model,
                    effort,
                    approvalPolicy,
                    serviceTierForTurn = serviceTier,
                    collaborationMode = collaborationMode,
                )
            }
            result
                .onSuccess { turnId ->
                    if (view == null) refreshThreads()
                    if (phoneUsePrompt) phoneUseTurnIds.add(turnId)
                    if (phoneUsePrompt || divePrompt) {
                        overlayThreadId = resolvedThreadId
                        overlayTurnId = turnId
                    }
                    _state.update { current ->
                        val tv = current.threadView
                        if (tv != null && currentSessionThreadId() == sessionThreadId) {
                            val merged = if (tv.turns.any { it.id == turnId }) {
                                tv
                            } else {
                                tv.copy(turns = tv.turns + TurnView(turnId, "inProgress", startedAtMs = System.currentTimeMillis()))
                            }
                            current.copy(
                                sending = false,
                                attachments = emptyList(),
                                threadView = merged.copy(activeTurnId = merged.activeTurnId ?: turnId),
                            )
                        } else {
                            current.copy(sending = false, attachments = emptyList())
                        }
                    }
                    updateOverlayWorkStatus(_state.value.threadView)
                }
                .onFailure { failure ->
                    val failureMessage = failure.message ?: failure.toString()
                    _state.update {
                        it.copy(
                            sending = false,
                            threadError = L10n.t("发送失败：$failureMessage", "傳送失敗：$failureMessage", "Send failed: $failureMessage"),
                            input = if (it.input.isEmpty()) text else it.input,
                        )
                    }
                    if (ModelSyncRules.errorSuggestsModelListRefresh(failureMessage)) refreshModelsThrottled()
                }
        }
    }

    fun stop() {
        val view = _state.value.threadView ?: return
        val turnId = view.activeTurnId ?: return
        viewModelScope.launch {
            runCatching { engine.interrupt(view.threadId, turnId) }
                .onFailure { failure ->
                    _state.update { it.copy(threadError = L10n.t("停止失败：${failure.message ?: failure}", "停止失敗：${failure.message ?: failure}", "Stop failed: ${failure.message ?: failure}")) }
                }
        }
    }

    fun steer() {
        val state = _state.value
        val text = state.input.trim()
        if (text.isEmpty() || state.sending) return
        val view = state.threadView ?: return
        val turnId = view.activeTurnId ?: return
        viewModelScope.launch {
            _state.update { it.copy(sending = true, input = "") }
            runCatching { engine.steer(view.threadId, turnId, text) }
                .onSuccess { _state.update { it.copy(sending = false) } }
                .onFailure { failure ->
                    _state.update {
                        it.copy(
                            sending = false,
                            threadError = L10n.t("追加失败：${failure.message ?: failure}", "追加失敗：${failure.message ?: failure}", "Steer failed: ${failure.message ?: failure}"),
                            input = if (it.input.isEmpty()) text else it.input,
                        )
                    }
                }
        }
    }

    fun respondApproval(requestId: JsonElement, result: JsonObject) {
        viewModelScope.launch {
            engine.respondApproval(requestId, result).onFailure { failure ->
                _state.update { it.copy(threadError = L10n.t("审批响应失败：${failure.message ?: failure}", "審批回應失敗：${failure.message ?: failure}", "Approval response failed: ${failure.message ?: failure}")) }
            }
        }
    }

    fun rejectApproval(requestId: JsonElement, reason: String = "User denied") {
        viewModelScope.launch { engine.rejectApproval(requestId, reason) }
    }

    // ---- ChatGPT mode (chatgpt.com web backend, same OAuth login as Codex) ------------------

    private fun systemProxy(): Proxy? {
        val url = SystemProxy.detect(getApplication()) ?: return null
        return runCatching {
            val uri = URI(url)
            Proxy(Proxy.Type.HTTP, InetSocketAddress(uri.host, uri.port))
        }.getOrNull()
    }

    fun setAppMode(mode: AppMode) {
        if (_state.value.appMode == mode) return
        if (mode == AppMode.CHATGPT && !LoginFlowPolicy.canEnableChatGptMode(_state.value.loggedIn)) {
            _state.update {
                it.copy(
                    notice = L10n.t(
                        "请先登录 ChatGPT 后再使用该模式",
                        "請先登入 ChatGPT 後再使用該模式",
                        "Sign in to ChatGPT before using this mode",
                    ),
                )
            }
            return
        }
        prefs.edit().putString(KEY_APP_MODE, mode.stored).apply()
        _state.update { it.copy(appMode = mode) }
        if (mode == AppMode.CHATGPT) refreshChatGpt() else refreshThreads()
        refreshModels()
        refreshUsage()
    }

    fun setChatGptTab(tab: ChatGptTab) {
        _state.update { it.copy(chatGptTab = tab) }
    }

    fun updateChatGptInput(text: String) {
        _state.update { it.copy(chatGptInput = text) }
    }

    fun dismissChatGptError() {
        _state.update { it.copy(chatGptError = null) }
    }

    fun refreshChatGpt() {
        chatGptListJob?.cancel()
        chatGptListJob = viewModelScope.launch {
            _state.update { it.copy(chatGptListLoading = true, chatGptListError = null) }
            val listResult = runCatching { chatGptClient.listConversations() }
            listResult
                .onSuccess { list ->
                    _state.update { it.copy(chatGptListLoading = false, chatGptConversations = list, chatGptListError = null) }
                }
                .onFailure { failure ->
                    if (failure is CancellationException) throw failure
                    _state.update {
                        it.copy(chatGptListLoading = false, chatGptListError = failure.message ?: failure.toString())
                    }
                }
            if (listResult.isSuccess) {
                refreshChatGptModelsOnly()
            }
            refreshUsage()
        }
    }

    /**
     * Fetches only the ChatGPT cloud model list (`/backend-api/models`) and merges it into the
     * picker — used by plan-change triggers (account/updated, foreground, periodic) without
     * reloading the whole conversation list.
     */
    private fun refreshChatGptModelsOnly() {
        viewModelScope.launch {
            runCatching { chatGptClient.getModels() }
                .onSuccess { models ->
                    if (models.isNotEmpty()) {
                        _state.update { current ->
                            val selected = current.chatGptModel.takeIf { slug -> models.any { it.slug == slug } }
                                ?: models.first().slug
                            current.copy(chatGptModels = models, chatGptModel = selected)
                        }
                    }
                }
        }
    }

    fun openContextDialog() {
        _state.update { it.copy(contextDialogOpen = true) }
        refreshCurrentThreadUsage()
    }

    fun closeContextDialog() {
        _state.update { it.copy(contextDialogOpen = false) }
    }

    fun openStatusDialog() {
        _state.update { it.copy(statusDialogOpen = true) }
        refreshUsage()
        refreshCurrentThreadUsage()
    }

    fun closeStatusDialog() {
        _state.update { it.copy(statusDialogOpen = false) }
    }

    fun openSlashHelp() {
        _state.update { it.copy(slashHelpOpen = true) }
    }

    fun closeSlashHelp() {
        _state.update { it.copy(slashHelpOpen = false) }
    }

    fun openMcpDialog() {
        _state.update { it.copy(mcpDialogOpen = true) }
        refreshMcpServers()
    }

    fun closeMcpDialog() {
        _state.update { it.copy(mcpDialogOpen = false) }
    }

    private fun updateOverlayWorkStatus(view: ThreadView?) {
        syncOverlayTokens()
        val activeTurn = view?.activeTurnId?.let { id -> view.turns.firstOrNull { it.id == id } }
        if (activeTurn != null) {
            if (activeTurn.id in emergencyStoppedTurnIds) {
                overlayThreadId = view.threadId
                overlayTurnId = activeTurn.id
                KzlDiveState.setOverlayRequested(true)
                KzlDiveState.setWork(emergencyStoppedText(), false)
                return
            }
            overlayReminderTurnId = null
            val phoneUseTurn = activeTurn.id in phoneUseTurnIds ||
                activeTurn.items.any { it is ChatItem.McpToolCall && it.server == "kzlphoneuse" }
            val kzldiveActive = KzlDiveState.active.value
            if (!phoneUseTurn && !kzldiveActive) {
                if (overlayTurnId != null && overlayTurnId != activeTurn.id) clearTrackedOverlayTurn()
                return
            }
            overlayThreadId = view.threadId
            overlayTurnId = activeTurn.id
            if (phoneUseTurn) KzlDiveState.setOverlayRequested(true)
            val problem = turnProblem(activeTurn)
            if (problem != null) {
                KzlDiveState.setWork(problem, false)
            } else {
                if (kzldiveActive && KzlDiveState.workGoal.value.isBlank() && !pendingDiveGoal.isNullOrBlank()) {
                    KzlDiveState.setWorkGoal(pendingDiveGoal)
                }
                val summary = summarizeTurnForBubble(activeTurn)
                if (summary != KzlDiveState.workSummary.value || !KzlDiveState.workActive.value) {
                    KzlDiveState.setWork(summary, true)
                }
            }
            return
        }
        val overlayRequested = KzlDiveState.overlayRequested.value
        if (!KzlDiveState.workActive.value && !overlayRequested) {
            if (overlayReminderTurnId == null) clearTrackedOverlayTurn()
            return
        }
        if (!KzlDiveState.active.value && !overlayRequested) return
        val lastTurn = view?.turns?.lastOrNull()
        if (lastTurn == null) {
            // The view was cleared or switched while a bubble request was pending; never leave
            // an invisible overlay request behind (navigation normally stops the turn first).
            if (!KzlDiveState.active.value) clearOverlayWork()
            return
        }
        if (overlayReminderTurnId == lastTurn.id) return
        overlayReminderTurnId = lastTurn.id
        overlayThreadId = view.threadId
        overlayTurnId = lastTurn.id
        val stopped = lastTurn.id in emergencyStoppedTurnIds
        val problem = turnProblem(lastTurn)
        val text = when {
            stopped -> emergencyStoppedText()
            problem != null -> problem
            else -> L10n.t("✓ 当前任务已完成", "✓ 目前任務已完成", "✓ Current task completed")
        }
        KzlDiveState.setOverlayRequested(true)
        val seq = KzlDiveState.setWork(text, false)
        val turnId = lastTurn.id
        viewModelScope.launch {
            delay(if (problem != null && !stopped) 6_000L else 4_500L)
            KzlDiveState.clearWorkIfSeq(seq)
            phoneUseTurnIds.remove(turnId)
            if (stopped) emergencyStoppedTurnIds.remove(turnId)
            if (overlayReminderTurnId == turnId) overlayReminderTurnId = null
            if (overlayTurnId == turnId) clearTrackedOverlayTurn()
        }
    }

    private fun clearTrackedOverlayTurn() {
        overlayThreadId = null
        overlayTurnId = null
    }

    private fun emergencyStoppedText(): String =
        L10n.t("⏹ 已紧急停止", "⏹ 已緊急停止", "⏹ Emergency stopped")

    /** Interrupts the active turn and stops kzldive, triggered by the overlay's stop button. */
    fun emergencyStop() {
        AppLog.log("WARN", "overlay", "Emergency stop requested")
        pendingPhoneUsePrompt = false
        pendingDivePrompt = false
        pendingDiveGoal = null
        pendingPhoneUseTask = null
        pendingDiveInstruction = null
        val diveActive = KzlDiveState.active.value
        if (diveActive) {
            KzlDiveState.markEmergencyStopping()
            KzlDiveService.stop(getApplication())
        }
        val view = _state.value.threadView
        val visibleThread = view?.threadId
        val visibleTurn = view?.activeTurnId
        val trackedThread = overlayThreadId
        val trackedTurn = overlayTurnId
        // Prefer the turn shown in the current conversation; if the user switched chats while
        // phone-use work is still tracked, interrupt that tracked turn instead of an unrelated
        // turn visible in the new thread.
        val useVisible = visibleThread != null && visibleTurn != null &&
            (trackedThread == null || trackedThread == visibleThread)
        val targetThread = if (useVisible) visibleThread else trackedThread ?: visibleThread
        val targetTurn = if (useVisible) visibleTurn else trackedTurn ?: visibleTurn
        if (targetThread != null && targetTurn != null) {
            emergencyStoppedTurnIds.add(targetTurn)
            overlayThreadId = targetThread
            overlayTurnId = targetTurn
            viewModelScope.launch {
                runCatching { engine.interrupt(targetThread, targetTurn) }
                    .onFailure { failure ->
                        _state.update {
                            it.copy(
                                threadError = L10n.t(
                                    "停止失败：${failure.message ?: failure}",
                                    "停止失敗：${failure.message ?: failure}",
                                    "Stop failed: ${failure.message ?: failure}",
                                ),
                            )
                        }
                    }
            }
        }
        syncOverlayTokens()
        KzlDiveState.setOverlayRequested(true)
        val seq = KzlDiveState.setWork(emergencyStoppedText(), false)
        viewModelScope.launch {
            delay(3500L)
            KzlDiveState.clearWorkIfSeq(seq)
            if (diveActive) KzlDiveState.clearEmergencyStopping()
            if (overlayTurnId == targetTurn) clearTrackedOverlayTurn()
        }
    }

    /** Returns a short user-facing help/attention message when the latest phone-use tool had a problem. */
    private fun turnProblem(turn: TurnView): String? {
        val tool = turn.items.lastOrNull { it is ChatItem.McpToolCall } as? ChatItem.McpToolCall ?: return null
        if (tool.status == "inProgress") return null
        val result = tool.resultText.orEmpty()
        val error = tool.error.orEmpty()
        val combined = "$error $result"
        val failed = tool.status == "failed" || error.isNotBlank() ||
            result.contains("\"ok\": false") || result.contains("\"ok\":false")
        if (tool.server == "kzlphoneuse" && tool.tool == "accessibility_status" && result.contains("\"enabled\": false")) {
            return L10n.t("需要你的协助：请开启 Codex 无障碍权限", "需要你的協助：請開啟 Codex 無障礙權限", "Need your help: enable Codex accessibility")
        }
        if (tool.server == "kzlphoneuse" && tool.tool == "open_accessibility_settings") {
            return L10n.t("请在系统设置中开启 Codex 无障碍权限", "請在系統設定中開啟 Codex 無障礙權限", "Please enable Codex accessibility in Settings")
        }
        if (!failed) return null
        if (combined.contains("accessibility service not enabled", ignoreCase = true) || combined.contains("无障碍")) {
            return L10n.t("需要你的协助：请开启 Codex 无障碍权限", "需要你的協助：請開啟 Codex 無障礙權限", "Need your help: enable Codex accessibility")
        }
        val detail = Regex("\"error\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(result)
            ?.groupValues?.get(1)
            ?: error.ifBlank { result }
        val brief = detail.replace(Regex("\\s+"), " ").trim().take(26).ifBlank { "请查看对话" }
        return L10n.t("遇到问题：$brief，请指示", "遇到問題：$brief，請指示", "Issue: $brief — please advise")
    }

    private fun summarizeTurnForBubble(turn: TurnView): String {
        val kzldiveActive = KzlDiveState.active.value
        val tools = turn.items.filterIsInstance<ChatItem.McpToolCall>()
        val actionableTool = tools.lastOrNull {
            it.status == "inProgress" && !OverlayWorkPolicy.isListenerTool(it.server, it.tool)
        }
        val stage = actionableTool?.let { OverlayWorkPolicy.stageForMcp(it.server, it.tool) }
        val rawGoal = KzlDiveState.workGoal.value.ifBlank {
            turn.items.firstNotNullOfOrNull { (it as? ChatItem.UserMessage)?.text }.orEmpty()
        }
        val goal = OverlayWorkPolicy.extractGoal(rawGoal)
        if (kzldiveActive) {
            if (stage != null && stage != OverlayTaskStage.LISTENING) {
                return overlayStageSentence(goal, stage)
            }
            return if (!goal.isNullOrBlank()) {
                L10n.t(
                    "实时监听中 · 当前目标：$goal",
                    "即時監聽中 · 目前目標：$goal",
                    "Live listening · Current goal: $goal",
                )
            } else {
                L10n.t(
                    "kzldive 实时监听中 · 正在等待你的语音指令",
                    "kzldive 即時監聽中 · 正在等待你的語音指令",
                    "kzldive live · waiting for your voice command",
                )
            }
        }
        if (stage != null) return overlayStageSentence(goal, stage)
        val phoneUseTurn = turn.id in phoneUseTurnIds ||
            tools.any { it.server == "kzlphoneuse" }
        if (phoneUseTurn) {
            return if (!goal.isNullOrBlank()) {
                L10n.t("正在完成：$goal", "正在完成：$goal", "Working on: $goal")
            } else {
                overlayStageSentence(null, OverlayTaskStage.WORKING)
            }
        }
        val command = turn.items.lastOrNull { it is ChatItem.CommandExecution && it.status == "inProgress" } as? ChatItem.CommandExecution
        if (command != null) {
            val cmd = command.command.lineSequence().firstOrNull()?.trim().orEmpty().take(24)
            return if (cmd.isNotEmpty()) {
                L10n.t("正在运行：$cmd", "正在執行：$cmd", "Running: $cmd")
            } else {
                L10n.t("正在执行命令…", "正在執行指令…", "Running a command…")
            }
        }
        if (turn.items.any { it is ChatItem.FileChange && it.status == "inProgress" }) {
            return overlayStageSentence(null, OverlayTaskStage.EDITING_FILES)
        }
        val agent = turn.items.lastOrNull { it is ChatItem.AgentMessage && it.text.isNotBlank() } as? ChatItem.AgentMessage
        if (agent != null) {
            val line = agent.text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
            if (line.isNotEmpty()) {
                return L10n.t("正在处理：${line.take(28)}", "正在處理：${line.take(28)}", "Working: ${line.take(28)}")
            }
        }
        return overlayStageSentence(goal, OverlayTaskStage.WORKING)
    }

    private fun overlayStageSentence(goal: String?, stage: OverlayTaskStage): String {
        val zhAction = overlayStageActionZh(stage)
        val enAction = overlayStageActionEn(stage)
        return if (!goal.isNullOrBlank()) {
            L10n.t(
                "正在完成：$goal · $zhAction",
                "正在完成：$goal · $zhAction",
                "Working on: $goal · $enAction",
            )
        } else {
            val en = enAction.replaceFirstChar { ch -> ch.uppercase() }
            L10n.t("正在$zhAction…", "正在$zhAction…", "$en…")
        }
    }

    private fun overlayStageActionZh(stage: OverlayTaskStage): String = when (stage) {
        OverlayTaskStage.STARTING -> "启动实时监听"
        OverlayTaskStage.LISTENING -> "监听语音指令"
        OverlayTaskStage.READING_SCREEN -> "读取屏幕确认下一步"
        OverlayTaskStage.OPERATING_PHONE -> "操作手机界面"
        OverlayTaskStage.TYPING -> "输入文字"
        OverlayTaskStage.OPENING_APP -> "打开应用或页面"
        OverlayTaskStage.CHECKING_ACCESSIBILITY -> "检查无障碍权限"
        OverlayTaskStage.GENERATING_IMAGE -> "生成图片"
        OverlayTaskStage.RUNNING_TOOL -> "调用工具"
        OverlayTaskStage.THINKING -> "思考下一步"
        OverlayTaskStage.EDITING_FILES -> "修改文件"
        OverlayTaskStage.RUNNING_COMMAND -> "运行命令"
        OverlayTaskStage.WORKING -> "处理任务"
    }

    private fun overlayStageActionEn(stage: OverlayTaskStage): String = when (stage) {
        OverlayTaskStage.STARTING -> "starting live listening"
        OverlayTaskStage.LISTENING -> "listening for voice commands"
        OverlayTaskStage.READING_SCREEN -> "reading the screen"
        OverlayTaskStage.OPERATING_PHONE -> "operating the phone"
        OverlayTaskStage.TYPING -> "typing"
        OverlayTaskStage.OPENING_APP -> "opening an app or page"
        OverlayTaskStage.CHECKING_ACCESSIBILITY -> "checking accessibility"
        OverlayTaskStage.GENERATING_IMAGE -> "generating an image"
        OverlayTaskStage.RUNNING_TOOL -> "calling a tool"
        OverlayTaskStage.THINKING -> "thinking through the next step"
        OverlayTaskStage.EDITING_FILES -> "editing files"
        OverlayTaskStage.RUNNING_COMMAND -> "running a command"
        OverlayTaskStage.WORKING -> "working on the task"
    }

    private fun syncOverlayTokens() {
        val view = _state.value.threadView
        val total = view?.cumulativeTokens?.totalTokens?.takeIf { it > 0L }
            ?: _state.value.threadTokenUsage?.totalTokens?.takeIf { it > 0L }
        KzlDiveState.setWorkTokens(total)
    }

    private fun loadTurnMetrics(): Map<String, TurnMetrics> =
        TurnMetricsStore.decode(prefs.getString(KEY_TURN_METRICS, null))

    private fun persistTurnMetrics(view: ThreadView?) {
        if (view == null) return
        val fresh = TurnMetricsStore.extract(view)
        if (fresh.isEmpty()) return
        val existing = loadTurnMetrics().toMutableMap()
        var changed = false
        for ((id, metrics) in fresh) {
            if (existing[id] != metrics) {
                existing[id] = metrics
                changed = true
            }
        }
        if (!changed) return
        val trimmed = if (existing.size > TurnMetricsStore.MAX_ENTRIES) {
            existing.entries.drop(existing.size - TurnMetricsStore.MAX_ENTRIES).associate { it.key to it.value }
        } else {
            existing
        }
        prefs.edit().putString(KEY_TURN_METRICS, TurnMetricsStore.encode(trimmed)).apply()
    }

    private fun captureRequestLog(params: JsonObject, usage: com.kkkzheli.codexandroid.usage.ThreadTokenUsage) {
        if (usage.lastTotalTokens <= 0L && usage.lastInputTokens <= 0L && usage.lastOutputTokens <= 0L) return
        val threadId = params.string("threadId")
        val turnId = params.string("turnId")
        val totalForSignature = usage.totalTokens
        val signature = "${threadId ?: ""}|${turnId ?: ""}|$totalForSignature|${usage.lastTotalTokens}|${usage.lastOutputTokens}"
        if (signature == lastRequestLogSignature) return
        lastRequestLogSignature = signature

        val now = System.currentTimeMillis()
        val timerMatches = requestTimerStartMs > 0L &&
            (requestTimerThreadId == null || threadId == null || requestTimerThreadId == threadId) &&
            (requestTimerTurnId == null || turnId == null || requestTimerTurnId == turnId)
        val startedAt = if (timerMatches) requestTimerStartMs else now
        val durationMs = (now - startedAt).coerceIn(0L, 30L * 60L * 1000L)
        requestTimerStartMs = now
        requestTimerTurnId = turnId
        requestTimerThreadId = threadId

        val current = _state.value
        val providerId = current.selectedProvider
        val provider = current.providers.firstOrNull { it.id == providerId }
        val providerName = provider?.name?.takeIf { it.isNotBlank() }
            ?: if (providerId == ModelProviders.OPENAI) "OpenAI" else providerId
        val model = current.selectedModel?.takeIf { it.isNotBlank() }
            ?: current.models.firstOrNull { it.isDefault }?.model
            ?: current.models.firstOrNull { it.model.isNotBlank() }?.model
            ?: ""
        if (model.isBlank()) return
        val effort = current.selectedEffort?.takeIf { it.isNotBlank() } ?: provider?.defaultEffort
        val baseUrl = provider?.baseUrl ?: if (providerId == ModelProviders.OPENAI) "https://api.openai.com" else ""
        val entry = RequestLogBuilder.build(
            createdAtMs = now,
            requestStartedAtMs = startedAt.takeIf { it > 0L } ?: now,
            threadId = threadId,
            turnId = turnId,
            providerId = providerId,
            providerName = providerName,
            model = model,
            reasoningEffort = effort,
            inputTokens = usage.lastInputTokens,
            cachedInputTokens = usage.lastCachedInputTokens,
            cacheWriteInputTokens = usage.lastCacheWriteInputTokens,
            outputTokens = usage.lastOutputTokens,
            reasoningOutputTokens = usage.lastReasoningOutputTokens,
            totalTokens = usage.lastTotalTokens,
            durationMs = durationMs.takeIf { it > 0L },
            baseUrl = baseUrl,
        )
        val updatedLogs = RequestLogStore.append(current.requestLogs, entry)
        _state.update { it.copy(requestLogs = updatedLogs) }
        viewModelScope.launch(Dispatchers.IO) {
            prefs.edit().putString(KEY_REQUEST_LOGS, RequestLogStore.encode(updatedLogs)).apply()
        }
        AppLog.log(
            "INFO",
            "usage",
            "request log model=${entry.model} provider=$providerName effort=${effort ?: "-"} " +
                "in=${entry.inputTokens} cacheRead=${entry.cachedInputTokens} cacheWrite=${entry.cacheWriteInputTokens} " +
                "out=${entry.outputTokens} reasoning=${entry.reasoningOutputTokens} " +
                "tier=${entry.pricingTier ?: "-"} priced=${entry.priced} costUsd=${"%.6f".format(java.util.Locale.US, entry.totalCostUsd)}",
        )
    }

    private fun refreshCurrentThreadUsage() {
        val threadId = _state.value.threadView?.threadId ?: currentSessionThreadId() ?: return
        if (engine.state.value !is CodexEngine.State.Ready) return
        viewModelScope.launch {
            val usage = runCatching { engine.readThreadTokenUsage(threadId) }.getOrNull() ?: return@launch
            val current = _state.value.threadTokenUsage
            // account/usage/read only exposes cumulative tokens; keep the live "last" context
            // counters from tokenUsage/updated so compaction can shrink the context percentage.
            val merged = if (usage.lastTotalTokens > 0 || current == null) {
                usage.copy(contextWindow = usage.contextWindow ?: current?.contextWindow)
            } else {
                usage.copy(
                    contextWindow = usage.contextWindow ?: current.contextWindow,
                    lastTotalTokens = current.lastTotalTokens,
                    lastInputTokens = current.lastInputTokens,
                    lastCachedInputTokens = current.lastCachedInputTokens,
                    lastCacheWriteInputTokens = current.lastCacheWriteInputTokens,
                    lastOutputTokens = current.lastOutputTokens,
                    lastReasoningOutputTokens = current.lastReasoningOutputTokens,
                )
            }
            if (_state.value.threadView?.threadId == threadId) {
                _state.update { it.copy(threadTokenUsage = merged) }
                syncOverlayTokens()
            }
        }
    }

    fun refreshMcpServers() {
        if (engine.state.value !is CodexEngine.State.Ready) {
            _state.update { it.copy(mcpError = L10n.t("Codex 引擎尚未就绪", "Codex 引擎尚未就緒", "Codex engine is not ready yet")) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(mcpLoading = true, mcpError = null) }
            val threadId = _state.value.threadView?.threadId ?: currentSessionThreadId()
            runCatching { engine.listMcpServers(threadId) }
                .onSuccess { result ->
                    _state.update { it.copy(mcpServers = McpParsing.parse(result), mcpLoading = false, mcpError = null) }
                }
                .onFailure { failure ->
                    if (failure is CancellationException) throw failure
                    _state.update { it.copy(mcpLoading = false, mcpError = failure.message ?: failure.toString()) }
                }
        }
    }

    fun reauthMcpServer(nameOrUrl: String) {
        val target = nameOrUrl.trim()
        if (target.isEmpty()) return
        // A connector reauth link from a Codex Apps tool result (e.g. Browser Use -> chatgpt.com/plugins/plugin_...).
        if (target.startsWith("https://") || target.startsWith("http://")) {
            _state.update {
                it.copy(
                    mcpAuthPending = null,
                    mcpError = null,
                    mcpMessage = L10n.t(
                        "已在浏览器中打开连接页面，重新连接后返回并点“刷新”。",
                        "已在瀏覽器中開啟連線頁面，重新連線後返回並點「重新整理」。",
                        "Opening the connection page in your browser. Reconnect there, then return and tap Refresh.",
                    ),
                )
            }
            openUrl(target, L10n.t("无法打开浏览器", "無法開啟瀏覽器", "Could not open the browser"))
            return
        }
        // codex_apps is the built-in ChatGPT apps gateway: its connectors reauthorize on chatgpt.com,
        // not via MCP dynamic client registration (which chatgpt.com rejects with HTTP 405).
        if (target == "codex_apps") {
            _state.update {
                it.copy(
                    mcpAuthPending = null,
                    mcpError = null,
                    mcpMessage = L10n.t(
                        "正在浏览器中打开 ChatGPT 应用连接页面；重新连接需要授权的应用（如 Browser Use）后，返回这里点“刷新”。",
                        "正在瀏覽器中開啟 ChatGPT 應用連線頁面；重新連線需要授權的應用（如 Browser Use）後，返回這裡點「重新整理」。",
                        "Opening your ChatGPT app connections in the browser. Reconnect the app that needs authorization (e.g. Browser Use), then return and tap Refresh.",
                    ),
                )
            }
            openUrl("https://chatgpt.com/plugins", L10n.t("无法打开浏览器", "無法開啟瀏覽器", "Could not open the browser"))
            return
        }
        if (engine.state.value !is CodexEngine.State.Ready) {
            _state.update { it.copy(mcpError = L10n.t("Codex 引擎尚未就绪", "Codex 引擎尚未就緒", "Codex engine is not ready yet")) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(mcpAuthPending = target, mcpError = null, mcpMessage = null) }
            val outcome = withTimeoutOrNull(25_000) {
                runCatching { engine.mcpOauthLogin(target, _state.value.threadView?.threadId ?: currentSessionThreadId()) }
            }
            if (outcome == null) {
                _state.update {
                    it.copy(
                        mcpAuthPending = null,
                        mcpError = L10n.t("获取授权链接超时，请稍后重试", "取得授權連結逾時，請稍後重試", "Timed out while requesting the authorization link; try again later"),
                    )
                }
                return@launch
            }
            outcome
                .onSuccess { result ->
                    val url = result.string("authorizationUrl")
                    if (url.isNullOrBlank()) {
                        _state.update {
                            it.copy(
                                mcpAuthPending = null,
                                mcpError = L10n.t("未获取到授权链接", "未取得授權連結", "No authorization URL was returned"),
                            )
                        }
                    } else {
                        _state.update {
                            it.copy(
                                mcpAuthPending = null,
                                mcpMessage = L10n.t(
                                    "已在浏览器中打开授权页面，完成后会自动刷新。",
                                    "已在瀏覽器中開啟授權頁面，完成後會自動重新整理。",
                                    "The authorization page is open in your browser; this list refreshes when it completes.",
                                ),
                            )
                        }
                        openUrl(url, L10n.t("无法打开浏览器", "無法開啟瀏覽器", "Could not open the browser"))
                    }
                }
                .onFailure { failure ->
                    if (failure is CancellationException) throw failure
                    val detail = cleanMcpError(failure.message ?: failure.toString())
                    _state.update {
                        it.copy(
                            mcpAuthPending = null,
                            mcpError = L10n.t("获取授权链接失败：$detail", "取得授權連結失敗：$detail", "Failed to get the authorization URL: $detail"),
                        )
                    }
                }
        }
    }

    private fun cleanMcpError(message: String): String = cleanMcpErrorMessage(message)

    fun dismissNotice() {
        _state.update { it.copy(notice = null) }
    }

    fun compactCurrentThread() {
        val threadId = _state.value.threadView?.threadId ?: currentSessionThreadId()
        if (threadId == null) {
            _state.update { it.copy(threadError = L10n.t("当前没有可压缩的对话", "目前沒有可壓縮的對話", "No conversation to compact")) }
            return
        }
        if (engine.state.value !is CodexEngine.State.Ready) {
            _state.update { it.copy(threadError = L10n.t("Codex 引擎尚未就绪", "Codex 引擎尚未就緒", "Codex engine is not ready yet")) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(threadError = null, notice = null) }
            compactPendingThreadId = threadId
            runCatching { engine.compactThread(threadId) }
                .onSuccess {
                    _state.update {
                        it.copy(notice = L10n.t("正在压缩上下文…", "正在壓縮上下文…", "Compacting context…"))
                    }
                }
                .onFailure { failure ->
                    compactPendingThreadId = null
                    if (failure is CancellationException) throw failure
                    _state.update { it.copy(threadError = L10n.t("压缩上下文失败：${failure.message ?: failure}", "壓縮上下文失敗：${failure.message ?: failure}", "Compact context failed: ${failure.message ?: failure}")) }
                }
        }
    }

    private fun runKzldiveSlash(arg: String) {
        if (KzlDiveState.active.value) {
            pendingDiveGoal = null
            KzlDiveService.stop(getApplication())
            _state.update { it.copy(notice = L10n.t("已停止 kzldive 实时监听", "已停止 kzldive 即時監聽", "kzldive live session stopped")) }
            return
        }
        if (isTurnRunning()) {
            _state.update { it.copy(notice = busyTurnNotice()) }
            return
        }
        val prompt = buildString {
            append(
                L10n.t(
                    "请使用 kzldive MCP 开启实时监听：先调用 kzldive.start_session（等待我在系统弹窗中允许录屏授权，如提示缺少悬浮窗权限请先引导我开启），然后循环调用 kzldive.next_event 监听我的语音指令；收到指令后用 kzlphoneuse 读屏、点击、滑动或输入完成操作，再继续监听；当我说停止时调用 kzldive.stop_session。",
                    "請使用 kzldive MCP 開啟即時監聽：先呼叫 kzldive.start_session（等待我在系統彈窗中允許錄屏授權，如提示缺少懸浮窗權限請先引導我開啟），然後循環呼叫 kzldive.next_event 監聽我的語音指令；收到指令後用 kzlphoneuse 讀屏、點擊、滑動或輸入完成操作，再繼續監聽；當我說停止時呼叫 kzldive.stop_session。",
                    "Use the kzldive MCP to start live listening: first call kzldive.start_session (wait for me to approve screen capture; if overlay permission is missing, guide me to enable it), then loop calling kzldive.next_event to listen for my voice commands; when a command arrives, use kzlphoneuse read_screen/tap/swipe/type to act on the phone and keep listening; when I say stop, call kzldive.stop_session.",
                ),
            )
            if (arg.isNotBlank()) append(" " + arg)
        }
        if (!ensureAccessibilityForPhoneControl()) {
            pendingDiveInstruction = arg.trim()
            _state.update {
                it.copy(
                    notice = L10n.t(
                        "开启无障碍权限后将自动开始实时监听",
                        "開啟無障礙權限後將自動開始即時監聽",
                        "Live listening will start automatically once accessibility is enabled",
                    ),
                )
            }
            return
        }
        pendingDiveInstruction = null
        pendingDivePrompt = true
        pendingDiveGoal = arg.trim().takeIf { it.isNotEmpty() }
        _state.update { it.copy(input = prompt) }
        sendProgrammatic()
    }

    private fun isTurnRunning(): Boolean {
        val state = _state.value
        return state.sending || state.threadView?.activeTurnId != null
    }

    private fun busyTurnNotice(): String = L10n.t(
        "当前有任务正在执行，请先等待完成或点击停止",
        "目前有任務正在執行，請先等待完成或點擊停止",
        "A task is already running; wait for it to finish or stop it first",
    )

    private fun sendProgrammatic() {
        bypassNaturalTriggers = true
        try {
            send()
        } finally {
            bypassNaturalTriggers = false
        }
    }

    private fun runKzlphoneuseSlash(arg: String) {
        val task = arg.trim()
        if (task.isEmpty()) {
            _state.update {
                it.copy(
                    notice = L10n.t(
                        "用法：/kzlphoneuse 任务描述",
                        "用法：/kzlphoneuse 任務描述",
                        "Usage: /kzlphoneuse <task>",
                    ),
                )
            }
            return
        }
        if (isTurnRunning()) {
            _state.update { it.copy(notice = busyTurnNotice()) }
            return
        }
        val prompt = L10n.t(
            "请使用 kzlphoneuse 手机操控 MCP 完成：$task（先调用 accessibility_status 检查无障碍；如未开启请调用 open_accessibility_settings 引导我授权，然后再用 read_screen/tap/swipe/type_text 等工具操作）",
            "請使用 kzlphoneuse 手機操控 MCP 完成：$task（先呼叫 accessibility_status 檢查無障礙；如未開啟請呼叫 open_accessibility_settings 引導我授權，然後再用 read_screen/tap/swipe/type_text 等工具操作）",
            "Use the kzlphoneuse phone-control MCP to: $task (first call accessibility_status; if disabled, call open_accessibility_settings to guide me to enable it, then use read_screen/tap/swipe/type_text to act)",
        )
        if (!ensureAccessibilityForPhoneControl()) {
            pendingPhoneUseTask = task
            _state.update {
                it.copy(
                    notice = L10n.t(
                        "开启无障碍权限后将自动执行手机操控任务",
                        "開啟無障礙權限後將自動執行手機操控任務",
                        "The phone-control task will run automatically once accessibility is enabled",
                    ),
                )
            }
            return
        }
        pendingPhoneUseTask = null
        pendingPhoneUsePrompt = true
        KzlDiveState.setWorkGoal(task)
        _state.update { it.copy(input = prompt) }
        sendProgrammatic()
    }

    /**
     * Phone control (kzlphoneuse / kzldive) needs the accessibility service. The guide is only
     * requested here — when one of those MCPs is actually invoked — never on app launch.
     */
    private fun ensureAccessibilityForPhoneControl(): Boolean {
        if (AccessibilityStatus.isEnabled(getApplication())) return true
        _state.update {
            it.copy(
                accessibilityGuideOpen = true,
                notice = L10n.t(
                    "使用手机操控前需要先开启无障碍权限",
                    "使用手機操控前需要先開啟無障礙權限",
                    "Enable accessibility before using phone control",
                ),
            )
        }
        return false
    }

    private fun voidAccessibilityPendingRequests() {
        pendingPhoneUseTask = null
        pendingDiveInstruction = null
    }

    private fun resumePendingPhoneControlIfEnabled() {
        if (pendingPhoneUseTask == null && pendingDiveInstruction == null) return
        if (!AccessibilityStatus.isEnabled(getApplication())) return
        val phoneTask = pendingPhoneUseTask
        val diveInstruction = pendingDiveInstruction
        voidAccessibilityPendingRequests()
        when {
            phoneTask != null -> runKzlphoneuseSlash(phoneTask)
            diveInstruction != null -> runKzldiveSlash(diveInstruction)
        }
    }

    fun dismissAccessibilityGuide() {
        _state.update { it.copy(accessibilityGuideOpen = false) }
        if (AccessibilityStatus.isEnabled(getApplication())) {
            resumePendingPhoneControlIfEnabled()
        } else {
            voidAccessibilityPendingRequests()
        }
    }

    // ---- /loop -----------------------------------------------------------------------------

    private fun runLoopSlash(arg: String) {
        when (val action = LoopParser.parse(arg)) {
            is LoopAction.Start -> startLoop(action.intervalMs, action.prompt)
            LoopAction.Stop -> stopLoop(showNotice = true)
            LoopAction.Status -> {
                val state = _state.value
                _state.update {
                    it.copy(
                        notice = if (state.loopRunning && state.loopPrompt != null) {
                            L10n.t(
                                "循环执行中：每 ${LoopParser.formatInterval(state.loopIntervalMs)} · ${state.loopPrompt}",
                                "循環執行中：每 ${LoopParser.formatInterval(state.loopIntervalMs)} · ${state.loopPrompt}",
                                "Loop running: every ${LoopParser.formatInterval(state.loopIntervalMs)} · ${state.loopPrompt}",
                            )
                        } else {
                            L10n.t(
                                "当前没有循环任务。用法：/loop 5m 任务描述 · /loop stop · /loop status",
                                "目前沒有循環任務。用法：/loop 5m 任務描述 · /loop stop · /loop status",
                                "No loop is running. Usage: /loop 5m <prompt> · /loop stop · /loop status",
                            )
                        },
                    )
                }
            }
            LoopAction.Invalid -> _state.update {
                it.copy(
                    notice = L10n.t(
                        "用法：/loop 5m 任务描述 · /loop stop · /loop status",
                        "用法：/loop 5m 任務描述 · /loop stop · /loop status",
                        "Usage: /loop 5m <prompt> · /loop stop · /loop status",
                    ),
                )
            }
        }
    }

    private fun startLoop(intervalMs: Long, prompt: String) {
        loopJob?.cancel()
        val label = LoopParser.formatInterval(intervalMs)
        _state.update {
            it.copy(
                loopRunning = true,
                loopPrompt = prompt,
                loopIntervalMs = intervalMs,
                loopNextRunAt = System.currentTimeMillis(),
                notice = L10n.t(
                    "已启动循环执行：每 $label · $prompt",
                    "已啟動循環執行：每 $label · $prompt",
                    "Loop started: every $label · $prompt",
                ),
            )
        }
        AppLog.log("INFO", "loop", "Loop started interval=${intervalMs}ms prompt=${prompt.take(120)}")
        loopJob = viewModelScope.launch {
            while (isActive) {
                while (isActive && (isTurnRunning() || _state.value.input.isNotBlank())) delay(500)
                if (!isActive) break
                if (engine.state.value is CodexEngine.State.Ready) {
                    executeLoopPrompt(prompt)
                }
                _state.update { it.copy(loopNextRunAt = System.currentTimeMillis() + intervalMs) }
                delay(intervalMs)
            }
        }
    }

    private fun executeLoopPrompt(prompt: String) {
        AppLog.log("INFO", "loop", "Loop tick: ${prompt.take(120)}")
        val parsed = SlashCommand.parse(prompt)
        if (parsed != null) {
            val (cmd, arg) = parsed
            val safe = setOf(
                SlashCommand.STATUS, SlashCommand.USAGE, SlashCommand.COMPACT, SlashCommand.REVIEW,
                SlashCommand.PLAN, SlashCommand.GOAL, SlashCommand.INIT, SlashCommand.DIFF,
            )
            if (cmd in safe) {
                executeSlashCommand(cmd, arg)
                return
            }
        }
        _state.update { it.copy(input = prompt) }
        sendProgrammatic()
    }

    fun stopLoop(showNotice: Boolean = true) {
        if (loopJob == null && !_state.value.loopRunning) return
        loopJob?.cancel()
        loopJob = null
        _state.update {
            it.copy(
                loopRunning = false,
                loopPrompt = null,
                loopIntervalMs = 0L,
                loopNextRunAt = 0L,
                notice = if (showNotice) {
                    L10n.t("已停止循环执行", "已停止循環執行", "Loop stopped")
                } else {
                    it.notice
                },
            )
        }
        AppLog.log("INFO", "loop", "Loop stopped")
    }

    private fun submitPromptFromSlash(prompt: String) {
        if (isTurnRunning()) {
            _state.update { it.copy(notice = busyTurnNotice()) }
            return
        }
        _state.update { it.copy(input = prompt) }
        sendProgrammatic()
    }

    private fun forkCurrentThread() {
        val threadId = activeThreadId()
        if (threadId == null) {
            _state.update { it.copy(notice = L10n.t("当前没有可分叉的对话", "目前沒有可分叉的對話", "No conversation to fork")) }
            return
        }
        if (engine.state.value !is CodexEngine.State.Ready) {
            _state.update { it.copy(notice = L10n.t("Codex 引擎尚未就绪", "Codex 引擎尚未就緒", "Codex engine is not ready yet")) }
            return
        }
        if (isTurnRunning()) {
            _state.update { it.copy(notice = busyTurnNotice()) }
            return
        }
        viewModelScope.launch {
            runCatching { engine.forkThread(threadId) }
                .onSuccess { newId ->
                    AppLog.log("INFO", "thread", "Forked thread $threadId -> $newId")
                    refreshThreads()
                    openThread(newId)
                    _state.update { it.copy(notice = L10n.t("已创建分支对话", "已建立分支對話", "Forked into a new thread")) }
                }
                .onFailure { failure ->
                    if (failure is CancellationException) throw failure
                    _state.update { it.copy(notice = L10n.t("分叉对话失败：${failure.message ?: failure}", "分叉對話失敗：${failure.message ?: failure}", "Fork failed: ${failure.message ?: failure}")) }
                }
        }
    }

    private fun copyLastAssistantReply() {
        val text = _state.value.threadView?.turns.orEmpty().asReversed()
            .flatMap { turn -> turn.items.asReversed() }
            .filterIsInstance<ChatItem.AgentMessage>()
            .firstOrNull { !it.streaming && it.text.isNotBlank() }
            ?.text
        val clipboard = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (text.isNullOrBlank() || clipboard == null) {
            _state.update { it.copy(notice = L10n.t("当前对话没有可复制的助手回复", "目前對話沒有可複製的助手回覆", "No assistant reply to copy")) }
            return
        }
        clipboard.setPrimaryClip(ClipData.newPlainText("Codex", text))
        _state.update { it.copy(notice = L10n.t("已复制最后一条助手回复", "已複製最後一則助手回覆", "Copied the last assistant reply")) }
    }

    private fun cycleRunMode(arg: String = "") {
        val next = when (arg.trim().lowercase()) {
            "manual", "ask", "手动", "手動" -> RunMode.MANUAL
            "auto", "自动", "自動" -> RunMode.AUTO
            "full", "full-access", "full_access", "完全", "完全访问", "完全存取" -> RunMode.FULL_ACCESS
            "" -> when (_state.value.runMode) {
                RunMode.MANUAL -> RunMode.AUTO
                RunMode.AUTO -> RunMode.FULL_ACCESS
                RunMode.FULL_ACCESS -> RunMode.MANUAL
            }
            else -> null
        }
        if (next == null) {
            _state.update { it.copy(notice = L10n.t("用法：/permissions [manual|auto|full]", "用法：/permissions [manual|auto|full]", "Usage: /permissions [manual|auto|full]")) }
            return
        }
        selectRunMode(next)
        _state.update { it.copy(notice = L10n.t("权限模式：${accessModeTitle(next)}", "權限模式：${accessModeTitle(next)}", "Permissions: ${accessModeTitle(next)}")) }
    }

    private fun showAppsStatus() {
        val openAi = _state.value.selectedProvider == ModelProviders.OPENAI
        _state.update {
            it.copy(
                notice = if (openAi) {
                    L10n.t(
                        "ChatGPT 云端应用（codex_apps）已启用：可在对话中调用已连接的云端应用。",
                        "ChatGPT 雲端應用（codex_apps）已啟用：可在對話中呼叫已連線的雲端應用。",
                        "ChatGPT cloud apps (codex_apps) are enabled for this provider.",
                    )
                } else {
                    L10n.t(
                        "当前模型来源为自定义，ChatGPT 云端应用（codex_apps）不可用；切换回 OpenAI 后可用。",
                        "目前模型來源為自訂，ChatGPT 雲端應用（codex_apps）不可用；切換回 OpenAI 後可用。",
                        "ChatGPT cloud apps (codex_apps) are unavailable with a custom provider; switch back to OpenAI to use them.",
                    )
                },
            )
        }
    }

    private fun openFeedbackPage() {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/kkkzheli/Codex-Android/issues"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val ok = runCatching { getApplication<Application>().startActivity(intent) }.isSuccess
        _state.update {
            it.copy(
                notice = if (ok) {
                    L10n.t("已打开 GitHub 问题反馈页", "已開啟 GitHub 問題回饋頁", "Opened the GitHub issues page")
                } else {
                    L10n.t("无法打开浏览器", "無法開啟瀏覽器", "Could not open the browser")
                },
            )
        }
    }

    // ---- skills ----------------------------------------------------------------------------

    fun openSkillsDialog() {
        _state.update { it.copy(skillsDialogOpen = true, skillsError = null, skillsMessage = null) }
        refreshSkills()
    }

    fun closeSkillsDialog() {
        _state.update { it.copy(skillsDialogOpen = false) }
    }

    private fun skillScopeRank(scope: String): Int = when (scope.lowercase()) {
        "repo" -> 0
        "user" -> 1
        "system" -> 2
        "admin" -> 3
        else -> 4
    }

    fun refreshSkills() {
        viewModelScope.launch {
            _state.update { it.copy(skillsLoading = true, skillsError = null) }
            val rootfs = RuntimePaths.from(getApplication()).rootfs
            val local = withContext(Dispatchers.IO) {
                runCatching { SkillInstaller.scanInstalled(rootfs) }.getOrDefault(emptyList())
            }
            val ready = engine.state.value is CodexEngine.State.Ready
            val remoteResult = if (ready) runCatching { engine.listSkills(forceReload = true) } else null
            if (remoteResult?.isFailure == true && remoteResult.exceptionOrNull() !is CancellationException) {
                AppLog.log("WARN", "skills", "skills/list failed: ${remoteResult.exceptionOrNull()?.message ?: remoteResult.exceptionOrNull()}")
            }
            val merged = (remoteResult?.getOrNull().orEmpty() + local)
                .distinctBy { it.name }
                .sortedWith(compareBy({ skillScopeRank(it.scope) }, { it.name.lowercase() }))
            val error = when {
                merged.isNotEmpty() -> null
                remoteResult == null -> L10n.t("Codex 引擎尚未就绪，无法读取引擎技能列表", "Codex 引擎尚未就緒，無法讀取引擎技能清單", "Codex engine is not ready yet; cannot load the engine skill list")
                remoteResult.isFailure -> L10n.t(
                    "加载技能失败：${remoteResult.exceptionOrNull()?.message ?: remoteResult.exceptionOrNull()}",
                    "載入技能失敗：${remoteResult.exceptionOrNull()?.message ?: remoteResult.exceptionOrNull()}",
                    "Failed to load skills: ${remoteResult.exceptionOrNull()?.message ?: remoteResult.exceptionOrNull()}",
                )
                else -> L10n.t("没有发现任何技能", "沒有發現任何技能", "No skills found")
            }
            _state.update { it.copy(skills = merged, skillsLoading = false, skillsError = error) }
        }
    }

    fun installSkillFromGithub(input: String) {
        val ref = SkillInstaller.parseGithubRef(input)
        if (ref == null) {
            _state.update {
                it.copy(
                    skillsMessage = null,
                    skillsError = L10n.t(
                        "请输入 GitHub 仓库，例如 owner/repo 或 https://github.com/owner/repo/tree/main/skills/xxx",
                        "請輸入 GitHub 倉庫，例如 owner/repo 或 https://github.com/owner/repo/tree/main/skills/xxx",
                        "Enter a GitHub repo such as owner/repo or https://github.com/owner/repo/tree/main/skills/xxx",
                    ),
                )
            }
            return
        }
        if (_state.value.skillsLoading) return
        val proxy = systemProxy()
        val rootfs = RuntimePaths.from(getApplication()).rootfs
        viewModelScope.launch {
            _state.update {
                it.copy(
                    skillsLoading = true,
                    skillsError = null,
                    skillsMessage = L10n.t("正在从 GitHub 下载并安装技能…", "正在從 GitHub 下載並安裝技能…", "Downloading and installing skills from GitHub…"),
                )
            }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val skillsRoot = File(rootfs, "root/.codex/skills").apply { mkdirs() }
                    var lastError: Throwable? = null
                    var installed: List<String>? = null
                    for (branch in SkillInstaller.candidateBranches(ref)) {
                        val url = URL(SkillInstaller.archiveUrl(ref, branch))
                        val connection = (if (proxy != null) url.openConnection(proxy) else url.openConnection()) as HttpURLConnection
                        try {
                            connection.instanceFollowRedirects = true
                            connection.connectTimeout = 15_000
                            connection.readTimeout = 60_000
                            connection.setRequestProperty("User-Agent", "Codex-Android/${BuildConfig.VERSION_NAME}")
                            connection.setRequestProperty("Accept", "application/zip, application/octet-stream")
                            val code = connection.responseCode
                            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                                lastError = IOException("HTTP 404 ($branch)")
                                continue
                            }
                            if (code !in 200..299) throw IOException("HTTP $code")
                            installed = connection.inputStream.use { SkillInstaller.installZip(it, skillsRoot, ref) }
                            break
                        } finally {
                            connection.disconnect()
                        }
                    }
                    installed ?: throw (lastError ?: IOException("no branch could be downloaded"))
                }
            }
            result
                .onSuccess { installed ->
                    AppLog.log("INFO", "skills", "Installed skills from ${ref.owner}/${ref.repo}: ${installed.joinToString(",")}")
                    _state.update {
                        it.copy(skillsMessage = L10n.t("已安装技能：${installed.joinToString("、")}", "已安裝技能：${installed.joinToString("、")}", "Installed skills: ${installed.joinToString(", ")}"))
                    }
                    refreshSkills()
                }
                .onFailure { failure ->
                    if (failure is CancellationException) throw failure
                    AppLog.log("WARN", "skills", "Skill install failed: ${failure.message ?: failure}")
                    _state.update {
                        it.copy(
                            skillsLoading = false,
                            skillsMessage = null,
                            skillsError = L10n.t("安装技能失败：${failure.message ?: failure}", "安裝技能失敗：${failure.message ?: failure}", "Skill install failed: ${failure.message ?: failure}"),
                        )
                    }
                }
        }
    }

    fun useSkillTemplate(template: String) {
        _state.update { it.copy(skillsDialogOpen = false, input = template) }
    }

    fun setThreadGoal(objective: String) {
        val goal = objective.trim()
        if (goal.isEmpty()) {
            _state.update {
                it.copy(
                    notice = L10n.t(
                        "用法：/goal 目标描述",
                        "用法：/goal 目標描述",
                        "Usage: /goal <objective>",
                    ),
                )
            }
            return
        }
        if (engine.state.value !is CodexEngine.State.Ready) {
            _state.update { it.copy(threadError = L10n.t("Codex 引擎尚未就绪", "Codex 引擎尚未就緒", "Codex engine is not ready yet")) }
            return
        }
        viewModelScope.launch {
            try {
                val threadId = ensureCommandThread()
                engine.setThreadGoal(threadId, goal)
                _state.update {
                    it.copy(notice = L10n.t("已设置目标：$goal", "已設定目標：$goal", "Goal set: $goal"), threadError = null)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (t: Throwable) {
                _state.update { it.copy(threadError = L10n.t("设置目标失败：${t.message ?: t}", "設定目標失敗：${t.message ?: t}", "Set goal failed: ${t.message ?: t}")) }
            }
        }
    }

    private fun currentCollaborationModel(state: AppUiState): String? =
        state.selectedModel?.takeIf { it.isNotBlank() }
            ?: state.models.firstOrNull { it.isDefault && !it.hidden }?.model
            ?: state.models.firstOrNull { !it.hidden }?.model

    private fun isPlanModeControlWord(value: String): Boolean =
        value.equals("on", ignoreCase = true) ||
            value.equals("plan", ignoreCase = true) ||
            value.equals("off", ignoreCase = true) ||
            value.equals("exit", ignoreCase = true) ||
            value.equals("default", ignoreCase = true) ||
            value == "计划" || value == "計畫" || value == "退出" || value == "退出计划" || value == "退出計畫"

    private fun runPlanSlash(arg: String) {
        val text = arg.trim()
        val current = _state.value
        val control = text.takeIf { isPlanModeControlWord(it) }?.lowercase()
        val targetPlan = when {
            control == "off" || control == "exit" || control == "default" ||
                text == "退出" || text == "退出计划" || text == "退出計畫" -> false
            control == "on" || control == "plan" || text == "计划" || text == "計畫" -> true
            text.isNotEmpty() && !isPlanModeControlWord(text) -> true
            else -> !current.planMode
        }
        val note = text.takeIf { it.isNotEmpty() && !isPlanModeControlWord(it) }
        if (note != null && isTurnRunning()) {
            _state.update { it.copy(notice = busyTurnNotice()) }
            return
        }
        if (engine.state.value !is CodexEngine.State.Ready) {
            _state.update { it.copy(threadError = L10n.t("Codex 引擎尚未就绪", "Codex 引擎尚未就緒", "Codex engine is not ready yet")) }
            return
        }
        val model = currentCollaborationModel(current)
        if (model == null) {
            _state.update {
                it.copy(
                    notice = L10n.t(
                        "当前没有可用模型，无法切换计划模式",
                        "目前沒有可用模型，無法切換計畫模式",
                        "No model is available; cannot switch plan mode",
                    ),
                )
            }
            return
        }
        viewModelScope.launch {
            try {
                val threadId = ensureCommandThread()
                engine.updateThreadCollaborationMode(
                    threadId = threadId,
                    mode = if (targetPlan) "plan" else "default",
                    model = model,
                    effort = current.selectedEffort,
                )
                _state.update {
                    it.copy(
                        planMode = targetPlan,
                        threadError = null,
                        notice = if (note == null) {
                            if (targetPlan) {
                                L10n.t("已进入计划模式", "已進入計畫模式", "Plan mode enabled")
                            } else {
                                L10n.t("已退出计划模式", "已退出計畫模式", "Plan mode disabled")
                            }
                        } else {
                            null
                        },
                    )
                }
                if (note != null) submitPromptFromSlash(note)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (t: Throwable) {
                _state.update {
                    it.copy(
                        threadError = L10n.t(
                            "切换计划模式失败：${t.message ?: t}",
                            "切換計畫模式失敗：${t.message ?: t}",
                            "Failed to switch plan mode: ${t.message ?: t}",
                        ),
                    )
                }
            }
        }
    }

    fun togglePlanMode() {
        executeSlashCommand(SlashCommand.PLAN, "")
    }

    private fun selectModelFromSlash(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        val state = _state.value
        val models = activeProviderModels(state).ifEmpty { state.models }
        val match = models.firstOrNull { it.model.equals(q, ignoreCase = true) || it.id.equals(q, ignoreCase = true) }
            ?: models.firstOrNull {
                it.model.contains(q, ignoreCase = true) || it.displayName.contains(q, ignoreCase = true)
            }
        if (match == null) {
            _state.update {
                it.copy(
                    notice = L10n.t(
                        "未找到模型：$q（输入 /model 打开模型列表）",
                        "找不到模型：$q（輸入 /model 開啟模型列表）",
                        "Model not found: $q (type /model to open the model list)",
                    ),
                )
            }
            return
        }
        selectModelInternal(match.model)
        _state.update {
            it.copy(
                notice = L10n.t(
                    "已切换模型：${match.displayName}",
                    "已切換模型：${match.displayName}",
                    "Switched model to ${match.displayName}",
                ),
                threadError = null,
            )
        }
    }

    fun executeSlashCommand(command: SlashCommand, arg: String = "") {
        when (command) {
            SlashCommand.MODEL -> selectModelFromSlash(arg)
            SlashCommand.FAST -> toggleFastSpeed()
            SlashCommand.PLAN -> runPlanSlash(arg)
            SlashCommand.GOAL -> setThreadGoal(arg)
            SlashCommand.REVIEW -> openReviewDialog()
            SlashCommand.COMPACT -> compactCurrentThread()
            SlashCommand.STATUS -> openStatusDialog()
            SlashCommand.USAGE -> openUsageDialog()
            SlashCommand.MCP -> openMcpDialog()
            SlashCommand.KZLDIVE -> runKzldiveSlash(arg)
            SlashCommand.KZLPHONEUSE -> runKzlphoneuseSlash(arg)
            SlashCommand.LOOP -> runLoopSlash(arg)
            SlashCommand.SKILLS -> openSkillsDialog()
            SlashCommand.INIT -> submitPromptFromSlash(
                L10n.t(
                    "请分析当前工作区项目，创建或更新 AGENTS.md 文件：说明项目结构、构建与测试命令、代码约定和注意事项。",
                    "請分析目前工作區專案，建立或更新 AGENTS.md 檔案：說明專案結構、建置與測試命令、程式碼約定和注意事項。",
                    "Analyze this workspace and create or update the AGENTS.md file: describe the project structure, build and test commands, code conventions and important notes.",
                ) + if (arg.isNotBlank()) " " + arg else "",
            )
            SlashCommand.FORK -> forkCurrentThread()
            SlashCommand.DIFF -> submitPromptFromSlash(
                L10n.t(
                    "请运行 git status 和 git diff，总结当前工作区未提交的改动。",
                    "請執行 git status 和 git diff，總結目前工作區未提交的變更。",
                    "Run git status and git diff and summarize the uncommitted changes in this workspace.",
                ) + if (arg.isNotBlank()) " " + arg else "",
            )
            SlashCommand.PERMISSIONS, SlashCommand.APPROVALS -> cycleRunMode(arg)
            SlashCommand.APPS -> showAppsStatus()
            SlashCommand.COPY -> copyLastAssistantReply()
            SlashCommand.FEEDBACK -> openFeedbackPage()
            SlashCommand.PLUGINS -> openPluginsDialog()
            SlashCommand.RESUME -> openLibraryDialog()
            SlashCommand.NEW -> {
                _state.update { it.copy(input = "") }
                newThread()
            }

            SlashCommand.CLEAR -> _state.update { it.copy(input = "") }
            SlashCommand.SETTINGS -> openSettings()
            SlashCommand.HELP -> openSlashHelp()
        }
    }

    fun openProfileDialog() {
        _state.update { it.copy(profileDialogOpen = true) }
        refreshUsage()
        refreshProviderBalancesThrottled()
    }

    fun closeProfileDialog() {
        _state.update { it.copy(profileDialogOpen = false) }
    }

    fun openUsageDialog() {
        _state.update { it.copy(usageDialogOpen = true) }
        refreshUsage()
        refreshProviderBalancesThrottled()
    }

    fun closeUsageDialog() {
        _state.update { it.copy(usageDialogOpen = false) }
    }

    fun openReviewDialog() {
        _state.update { it.copy(reviewDialogOpen = true, reviewError = null) }
    }

    fun closeReviewDialog() {
        _state.update { it.copy(reviewDialogOpen = false) }
    }

    fun openPluginsDialog() {
        _state.update { it.copy(pluginsDialogOpen = true) }
        refreshPlugins()
    }

    fun closePluginsDialog() {
        _state.update { it.copy(pluginsDialogOpen = false) }
    }

    fun openLibraryDialog() {
        _state.update { it.copy(libraryDialogOpen = true) }
        refreshLibrary()
    }

    fun closeLibraryDialog() {
        _state.update { it.copy(libraryDialogOpen = false) }
    }

    fun openMoreDialog() {
        _state.update { it.copy(moreDialogOpen = true) }
    }

    fun closeMoreDialog() {
        _state.update { it.copy(moreDialogOpen = false) }
    }

    fun openRequestLogDialog() {
        _state.update { it.copy(usageDialogOpen = false, requestLogDialogOpen = true) }
    }

    fun closeRequestLogDialog() {
        _state.update { it.copy(requestLogDialogOpen = false) }
    }

    fun clearRequestLogs() {
        _state.update { it.copy(requestLogs = emptyList()) }
        prefs.edit().remove(KEY_REQUEST_LOGS).apply()
    }

    fun dismissUpdateDialog() {
        val current = _state.value
        val editor = prefs.edit()
        current.pendingCommitUpdate?.sha?.let { editor.putString(KEY_LAST_COMMIT_SHA, it) }
        current.pendingAppUpdate?.version?.let { editor.putString(KEY_DISMISSED_RELEASE_VERSION, it) }
        editor.apply()
        _state.update { it.copy(updateDialogOpen = false, pendingCommitUpdate = null) }
    }

    private fun updateDir(): File {
        val app = getApplication<Application>()
        return File(app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: app.filesDir, "updates")
    }

    private fun updateApkFile(version: String): File = File(updateDir(), "Codex-Android-$version.apk")

    private fun cachedUpdateApk(version: String): File? {
        val file = updateApkFile(version)
        if (!file.isFile) return null
        if (UpdateDownloader.validateApkFile(file) != null) {
            runCatching { file.delete() }
            return null
        }
        return file
    }

    private fun cleanupStaleUpdateFiles(keepVersion: String) {
        val prefix = "Codex-Android-$keepVersion"
        runCatching {
            updateDir().listFiles()?.forEach { file ->
                if (file.isFile && !file.name.startsWith(prefix)) file.delete()
            }
        }
    }

    fun checkForUpdates(manual: Boolean = false) {
        if (_state.value.updateChecking) return
        lastUpdateCheckAt = System.currentTimeMillis()
        viewModelScope.launch {
            _state.update { it.copy(updateChecking = true, updateMessage = null) }
            val result = runCatching {
                UpdateChecker.check(
                    proxy = systemProxy(),
                    currentAppVersion = BuildConfig.VERSION_NAME,
                    lastNotifiedCommitSha = prefs.getString(KEY_LAST_COMMIT_SHA, null),
                    buildTimeMs = BuildConfig.BUILD_TIME_MS,
                )
            }.getOrDefault(UpdateCheckResult())
            val dismissedVersion = if (manual) null else prefs.getString(KEY_DISMISSED_RELEASE_VERSION, null)
            val appUpdate = result.appUpdate?.takeIf { it.version != dismissedVersion }
            val cachedApk = appUpdate?.let { update ->
                cleanupStaleUpdateFiles(update.version)
                cachedUpdateApk(update.version)
            }
            val commitUpdate = result.commitUpdate
            val hasUpdate = appUpdate != null || result.latestCodexVersion != null || commitUpdate != null
            val upToDateText = getApplication<Application>().getString(R.string.more_up_to_date, BuildConfig.VERSION_NAME)
            _state.update { current ->
                val changedVersion = appUpdate != null && current.pendingAppUpdate?.version != appUpdate.version
                current.copy(
                    updateChecking = false,
                    moreDialogOpen = current.moreDialogOpen && !hasUpdate,
                    pendingAppUpdate = appUpdate ?: current.pendingAppUpdate,
                    pendingCodexUpdate = result.latestCodexVersion,
                    pendingCommitUpdate = commitUpdate ?: current.pendingCommitUpdate,
                    updateDialogOpen = hasUpdate || current.updateDialogOpen,
                    updateMessage = when {
                        hasUpdate -> null
                        manual -> upToDateText
                        else -> current.updateMessage
                    },
                    updateDownloadedApk = cachedApk?.absolutePath ?: if (changedVersion) null else current.updateDownloadedApk,
                    updateDownloadedBytes = cachedApk?.length() ?: if (changedVersion) 0L else current.updateDownloadedBytes,
                    updateDownloadTotalBytes = cachedApk?.length() ?: if (changedVersion) 0L else current.updateDownloadTotalBytes,
                    updateDownloadError = if (changedVersion) null else current.updateDownloadError,
                )
            }
            if (appUpdate != null) {
                AppLog.log("INFO", "update", "GitHub release update available: v${appUpdate.version}")
            }
            if (commitUpdate != null) {
                AppLog.log("INFO", "update", "New push on GitHub main: ${commitUpdate.shortSha} ${commitUpdate.summary.take(80)}")
            } else if (manual || appUpdate == null) {
                AppLog.log(
                    "INFO",
                    "update",
                    "Update check: app=${BuildConfig.VERSION_NAME} latestCommit=${result.latestCommitSha?.take(7) ?: "?"} appUpdate=${appUpdate?.version ?: "none"} codexUpdate=${result.latestCodexVersion ?: "none"}",
                )
            }
        }
    }

    private fun checkForUpdatesThrottled() {
        if (System.currentTimeMillis() - lastUpdateCheckAt < UPDATE_CHECK_INTERVAL_MS) return
        checkForUpdates(manual = false)
    }

    private fun startUpdateAutoRefresh() {
        if (updatePollJob?.isActive == true) return
        updatePollJob = viewModelScope.launch {
            while (isActive) {
                delay(UPDATE_CHECK_INTERVAL_MS)
                if (!_state.value.updateChecking && !_state.value.updateDownloading) {
                    checkForUpdates(manual = false)
                }
            }
        }
    }

    /** Downloads the newer GitHub release APK in-app; falls back to the browser for non-APK links. */
    fun downloadAppUpdate() {
        val update = _state.value.pendingAppUpdate ?: return
        val url = update.downloadUrl
        if (!UpdateChecker.isApkDownloadUrl(url)) {
            _state.update {
                it.copy(
                    updateDownloadError = L10n.t(
                        "未找到可直接下载的 APK，请稍后重新检查更新",
                        "找不到可直接下載的 APK，請稍後重新檢查更新",
                        "No direct APK download is available; check again shortly",
                    ),
                )
            }
            return
        }
        if (_state.value.updateDownloading) return
        val cached = cachedUpdateApk(update.version)
        if (cached != null) {
            _state.update {
                it.copy(
                    updateDownloadedApk = cached.absolutePath,
                    updateDownloadedBytes = cached.length(),
                    updateDownloadTotalBytes = cached.length(),
                    updateDownloadError = null,
                )
            }
            installDownloadedUpdate()
            return
        }
        updateDownloadJob?.cancel()
        updateDownloadJob = viewModelScope.launch {
            val dir = updateDir()
            cleanupStaleUpdateFiles(update.version)
            val dest = updateApkFile(update.version)
            val partialBytes = File(dir, "${dest.name}.part").let { if (it.isFile) it.length() else 0L }
            _state.update {
                it.copy(
                    updateDownloading = true,
                    updateDownloadedBytes = partialBytes,
                    updateDownloadTotalBytes = 0L,
                    updateDownloadedApk = null,
                    updateDownloadError = null,
                )
            }
            var lastPush = 0L
            runCatching {
                UpdateDownloader.download(systemProxy(), url!!, dest) { downloaded, total ->
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastPush >= 250 || downloaded == total) {
                        lastPush = now
                        _state.update {
                            it.copy(
                                updateDownloadedBytes = downloaded,
                                updateDownloadTotalBytes = total ?: 0L,
                            )
                        }
                    }
                }
            }.onSuccess { file ->
                _state.update {
                    it.copy(
                        updateDownloading = false,
                        updateDownloadedApk = file.absolutePath,
                        updateDownloadedBytes = file.length(),
                        updateDownloadTotalBytes = file.length(),
                        updateDownloadError = null,
                    )
                }
                AppLog.log("INFO", "update", "Downloaded update APK ${file.name} (${file.length()} bytes)")
                installDownloadedUpdate()
            }.onFailure { failure ->
                if (failure is CancellationException) throw failure
                val message = describeUpdateDownloadError(failure)
                _state.update { it.copy(updateDownloading = false, updateDownloadError = message) }
                AppLog.log("WARN", "update", "Update APK download failed: ${failure.message ?: failure}")
            }
        }
    }

    fun installDownloadedUpdate() {
        val path = _state.value.updateDownloadedApk ?: return
        val file = File(path)
        val invalid = UpdateDownloader.validateApkFile(file)
        if (invalid != null) {
            _state.update {
                it.copy(
                    updateDownloadedApk = null,
                    updateDownloadError = L10n.t("下载的安装包无效，请重新下载", "下載的安裝包無效，請重新下載", "The downloaded APK is invalid; download it again"),
                )
            }
            return
        }
        val app = getApplication<Application>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !app.packageManager.canRequestPackageInstalls()) {
            installAfterUnknownSources = true
            _state.update {
                it.copy(updateMessage = L10n.t(
                    "请允许安装未知应用，返回后会自动继续安装",
                    "請允許安裝未知應用，返回後會自動繼續安裝",
                    "Allow installs from this app, then return to continue the installation",
                ))
            }
            runCatching {
                app.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }.onFailure { failure ->
                _state.update { it.copy(updateDownloadError = failure.message ?: failure.toString()) }
            }
            return
        }
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { app.startActivity(intent) }
            .onSuccess {
                installAfterUnknownSources = false
                _state.update { it.copy(updateMessage = null) }
            }
            .onFailure { failure ->
                _state.update { it.copy(updateDownloadError = failure.message ?: failure.toString()) }
            }
    }

    private fun resumeInstallAfterUnknownSources() {
        if (!installAfterUnknownSources) return
        val path = _state.value.updateDownloadedApk ?: return
        val app = getApplication<Application>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !app.packageManager.canRequestPackageInstalls()) return
        if (!File(path).isFile) return
        installDownloadedUpdate()
    }

    private fun describeUpdateDownloadError(failure: Throwable): String {
        val code = failure.message.orEmpty()
        return when {
            code == "not_apk_url" -> L10n.t("该版本没有可直连下载的 APK", "該版本沒有可直連下載的 APK", "This release has no direct APK download")
            code == "too_small" || code == "not_apk" -> L10n.t("下载的文件不是有效 APK", "下載的檔案不是有效 APK", "The downloaded file is not a valid APK")
            code == "incomplete" || failure is java.io.IOException -> L10n.t(
                "下载中断，已保留进度；点击“继续下载”将从断点恢复",
                "下載中斷，已保留進度；點擊「繼續下載」將從斷點恢復",
                "Download interrupted; progress is kept — tap Retry to resume from where it stopped",
            )
            code.startsWith("http_") -> L10n.t("下载失败（$code）", "下載失敗（$code）", "Download failed ($code)")
            code == "untrusted_url" -> L10n.t("下载地址不是 GitHub 链接", "下載位址不是 GitHub 連結", "The download URL is not a GitHub link")
            else -> L10n.t(
                "下载失败：${failure.message ?: failure}",
                "下載失敗：${failure.message ?: failure}",
                "Download failed: ${failure.message ?: failure}",
            )
        }
    }

    private fun checkForUpdatesOnStart() {
        if (autoUpdateChecked) return
        autoUpdateChecked = true
        checkForUpdates(manual = false)
    }

    fun refreshUsage() {
        usageJob?.cancel()
        usageJob = viewModelScope.launch {
            _state.update { it.copy(usageLoading = true) }
            val hasAuth = runCatching { chatGptAuth.read() }.getOrNull() != null
            if (hasAuth) {
                runCatching { chatGptClient.getMe() }.onSuccess { me ->
                    _state.update { it.copy(profile = me) }
                    val url = me.pictureUrl
                    if (!url.isNullOrBlank() && _state.value.avatarLoadedUrl != url) {
                        runCatching { chatGptClient.downloadAvatar(url) }.onSuccess { bytes ->
                            val bitmap = withContext(Dispatchers.IO) {
                                runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
                            }
                            if (bitmap != null) {
                                _state.update { it.copy(avatarBitmap = bitmap, avatarLoadedUrl = url) }
                            }
                        }
                    }
                }
                runCatching { chatGptClient.getUsage() }.onSuccess { usage ->
                    _state.update { it.copy(chatGptUsage = usage) }
                }
            }
            if (engine.state.value is CodexEngine.State.Ready) {
                runCatching { engine.readRateLimits() }.onSuccess { snap ->
                    if (snap != null) _state.update { it.copy(codexUsage = snap) }
                }
                runCatching { engine.readTokenUsage() }.onSuccess { summary ->
                    if (summary != null) _state.update { it.copy(tokenUsage = summary) }
                }
            }
            _state.update { it.copy(usageLoading = false, usageUpdatedAt = System.currentTimeMillis()) }
        }
    }

    fun toggleChatGptIncognito() {
        val current = _state.value
        if (current.chatGptIncognito) {
            _state.update { it.copy(chatGptIncognito = false, chatGptShowIncognitoIntro = false) }
            newChatGpt()
        } else {
            _state.update { it.copy(chatGptShowIncognitoIntro = true) }
        }
    }

    fun confirmChatGptIncognitoIntro() {
        _state.update { it.copy(chatGptShowIncognitoIntro = false, chatGptIncognito = true) }
        newChatGpt()
    }

    fun dismissChatGptIncognitoIntro() {
        _state.update { it.copy(chatGptShowIncognitoIntro = false) }
    }

    fun refreshPlugins() {
        if (engine.state.value !is CodexEngine.State.Ready) {
            _state.update { it.copy(pluginsError = L10n.t("Codex 引擎尚未就绪，无法加载插件", "Codex 引擎尚未就緒，無法載入外掛", "Codex engine is not ready yet; cannot load plugins")) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(pluginsLoading = true, pluginsError = null) }
            runCatching { engine.listPlugins() }
                .onSuccess { result ->
                    _state.update {
                        it.copy(plugins = PluginParsing.parseList(result), pluginsLoading = false, pluginsError = null)
                    }
                }
                .onFailure { failure ->
                    if (failure is CancellationException) throw failure
                    _state.update {
                        it.copy(pluginsLoading = false, pluginsError = failure.message ?: failure.toString())
                    }
                }
        }
    }

    fun refreshLibrary() {
        viewModelScope.launch {
            _state.update { it.copy(libraryLoading = true, libraryError = null) }
            val query = _state.value.libraryQuery.trim().takeIf { it.isNotEmpty() }
            val threads = if (engine.state.value is CodexEngine.State.Ready) {
                runCatching { engine.listThreads(limit = 100, searchTerm = query).threads }.getOrNull().orEmpty()
            } else {
                emptyList()
            }
            runCatching { chatGptClient.listConversations(limit = 50) }
                .onSuccess { list -> _state.update { it.copy(chatGptConversations = list) } }
            _state.update { it.copy(libraryThreads = threads, libraryLoading = false, libraryError = null) }
        }
    }

    fun updateLibraryQuery(query: String) {
        _state.update { it.copy(libraryQuery = query) }
        librarySearchJob?.cancel()
        librarySearchJob = viewModelScope.launch {
            delay(250)
            refreshLibrary()
        }
    }

    fun startCodeReview(target: CodeReviewTarget) {
        if (_state.value.reviewRunning) return
        if (engine.state.value !is CodexEngine.State.Ready) {
            _state.update { it.copy(reviewError = L10n.t("Codex 引擎尚未就绪", "Codex 引擎尚未就緒", "Codex engine is not ready yet")) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(reviewRunning = true, reviewError = null) }
            try {
                val threadId = ensureCommandThread()
                engine.startReview(threadId, target.toJson())
                _state.update {
                    it.copy(
                        reviewRunning = false,
                        reviewDialogOpen = false,
                        libraryDialogOpen = false,
                        notice = L10n.t("代码审查已开始", "程式碼審查已開始", "Code review started"),
                        threadError = null,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (t: Throwable) {
                _state.update { it.copy(reviewRunning = false, reviewError = L10n.t("代码审查启动失败：${t.message ?: t}", "程式碼審查啟動失敗：${t.message ?: t}", "Code review failed to start: ${t.message ?: t}")) }
            }
        }
    }

    fun selectChatGptModel(slug: String) {
        _state.update { it.copy(chatGptModel = slug) }
        prefs.edit().putString(KEY_CHATGPT_MODEL, slug).apply()
    }

    fun newChatGpt() {
        chatGptStreamGen.incrementAndGet()
        chatGptStreamJob?.cancel()
        chatGptDetailJob?.cancel()
        _state.update {
            it.copy(
                chatGptSelectedId = null,
                chatGptTitle = null,
                chatGptMessages = emptyList(),
                chatGptStreamingText = "",
                chatGptLoading = false,
                chatGptSending = false,
                chatGptError = null,
                chatGptParentId = null,
                chatGptStreamingThinkingSummary = null,
                chatGptStreamingThinkingText = "",
                chatGptStreamingRecap = null,
            )
        }
    }

    fun attachWorkspaceFile(uri: Uri) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = app.contentResolver
                    var name: String? = null
                    runCatching {
                        resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                            if (c.moveToFirst()) {
                                val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                                if (idx >= 0) name = c.getString(idx)
                            }
                        }
                    }
                    val safe = (name ?: uri.lastPathSegment?.substringAfterLast('/') ?: "file")
                        .replace(Regex("[^A-Za-z0-9._\\-\\u4e00-\\u9fff]"), "_")
                        .ifBlank { "file" }
                    val dir = File(RuntimePaths.from(app).rootfs, "root/workspace/uploads").apply { mkdirs() }
                    val target = File(dir, safe)
                    resolver.openInputStream(uri)?.use { input ->
                        target.outputStream().use { out -> input.copyTo(out) }
                    } ?: error(L10n.t("无法读取所选文件", "無法讀取所選檔案", "Could not read the selected file"))
                    ComposerAttachment(
                        id = UUID.randomUUID().toString(),
                        displayName = name ?: safe,
                        mimeType = resolver.getType(uri) ?: "",
                        localPath = target.absolutePath,
                        workspaceRef = "@uploads/$safe",
                    )
                }
            }
            result
                .onSuccess { attachment ->
                    _state.update { current -> current.copy(attachments = current.attachments + attachment) }
                }
                .onFailure { failure ->
                    if (failure is CancellationException) throw failure
                    _state.update { it.copy(threadError = L10n.t("添加文件失败：${failure.message ?: failure}", "新增檔案失敗：${failure.message ?: failure}", "Add file failed: ${failure.message ?: failure}")) }
                }
        }
    }

    fun removeAttachment(id: String) {
        _state.update { current -> current.copy(attachments = current.attachments.filterNot { it.id == id }) }
    }

    fun openThreadFromLibrary(threadId: String) {
        _state.update { it.copy(libraryDialogOpen = false) }
        openThread(threadId)
    }

    fun openChatGptFromLibrary(id: String) {
        newThread()
        prefs.edit().putString(KEY_APP_MODE, AppMode.CHATGPT.stored).apply()
        _state.update {
            it.copy(
                appMode = AppMode.CHATGPT,
                chatGptTab = ChatGptTab.CHAT,
                libraryDialogOpen = false,
            )
        }
        openChatGpt(id)
    }

    fun openChatGpt(id: String) {
        if (_state.value.chatGptSelectedId == id && !_state.value.chatGptLoading) return
        chatGptStreamGen.incrementAndGet()
        chatGptStreamJob?.cancel()
        chatGptDetailJob?.cancel()
        _state.update {
            it.copy(
                chatGptSelectedId = id,
                chatGptTitle = null,
                chatGptMessages = emptyList(),
                chatGptStreamingText = "",
                chatGptLoading = true,
                chatGptSending = false,
                chatGptError = null,
                chatGptParentId = null,
                chatGptIncognito = false,
                chatGptStreamingThinkingSummary = null,
                chatGptStreamingThinkingText = "",
                chatGptStreamingRecap = null,
                libraryDialogOpen = false,
            )
        }
        chatGptDetailJob = viewModelScope.launch {
            runCatching { chatGptClient.getConversation(id) }
                .onSuccess { detail ->
                    if (_state.value.chatGptSelectedId == id) {
                        _state.update {
                            it.copy(
                                chatGptLoading = false,
                                chatGptTitle = detail.title.ifBlank { null },
                                chatGptMessages = detail.messages,
                                chatGptParentId = detail.lastNodeId,
                                chatGptError = null,
                            )
                        }
                    }
                }
                .onFailure { failure ->
                    if (failure is CancellationException) throw failure
                    if (_state.value.chatGptSelectedId == id) {
                        _state.update { it.copy(chatGptLoading = false, chatGptError = failure.message ?: failure.toString()) }
                    }
                }
        }
    }

    /** Transcribes a recorded WAV clip with the ChatGPT backend (voice-to-text input). */
    suspend fun transcribeAudio(audio: ByteArray): String = chatGptClient.transcribe(audio)

    fun sendChatGpt() {
        val current = _state.value
        val prompt = current.chatGptInput.trim()
        if (prompt.isEmpty() || current.chatGptSending) return
        val incognito = current.chatGptIncognito
        val existingId = current.chatGptSelectedId
        val parentId = if (existingId != null) current.chatGptParentId else null
        val model = current.chatGptModel
        chatGptStreamJob?.cancel()
        val gen = chatGptStreamGen.incrementAndGet()
        _state.update {
            it.copy(
                chatGptInput = "",
                chatGptError = null,
                chatGptSending = true,
                chatGptStreamingText = "",
                chatGptStreamingThinkingSummary = null,
                chatGptStreamingThinkingText = "",
                chatGptStreamingRecap = null,
                chatGptMessages = it.chatGptMessages + ChatGptMessage("user", prompt),
            )
        }
        chatGptStreamJob = viewModelScope.launch {
            var conversationId = existingId
            var messageId = parentId
            var assistantText = ""
            var thinkingSummary: String? = null
            var thinkingText = ""
            var recap: String? = null
            try {
                chatGptClient.streamConversation(
                    conversationId = existingId,
                    parentMessageId = parentId,
                    prompt = prompt,
                    model = model,
                    historyDisabled = incognito,
                    history = emptyList(),
                ).collect { event ->
                    if (chatGptStreamGen.get() != gen) return@collect
                    when (event) {
                        is ChatGptStreamEvent.ThinkingDelta -> {
                            event.summary?.let { thinkingSummary = it }
                            if (event.text.isNotBlank()) thinkingText = event.text
                            _state.update {
                                it.copy(
                                    chatGptStreamingThinkingSummary = thinkingSummary,
                                    chatGptStreamingThinkingText = thinkingText,
                                )
                            }
                        }

                        is ChatGptStreamEvent.ThinkingRecap -> {
                            recap = event.label
                            thinkingSummary = event.label
                            _state.update {
                                it.copy(
                                    chatGptStreamingRecap = event.label,
                                    chatGptStreamingThinkingSummary = event.label,
                                )
                            }
                        }

                        is ChatGptStreamEvent.MessageDelta -> {
                            conversationId = event.conversationId ?: conversationId
                            messageId = event.messageId ?: messageId
                            assistantText = event.text
                            _state.update {
                                it.copy(
                                    chatGptSelectedId = conversationId ?: it.chatGptSelectedId,
                                    chatGptStreamingText = assistantText,
                                    chatGptParentId = messageId,
                                )
                            }
                        }

                        is ChatGptStreamEvent.Error -> throw ChatGptApiException(500, null, event.message)
                        ChatGptStreamEvent.Done, ChatGptStreamEvent.Ignore -> Unit
                    }
                }
                if (chatGptStreamGen.get() != gen) return@launch
                val finalSummary = recap ?: thinkingSummary
                val finalBody = thinkingText.ifBlank { null }
                _state.update { state ->
                    val messages = if (assistantText.isNotBlank()) {
                        state.chatGptMessages + ChatGptMessage("assistant", assistantText, finalSummary, finalBody)
                    } else {
                        state.chatGptMessages
                    }
                    state.copy(
                        chatGptSelectedId = conversationId ?: state.chatGptSelectedId,
                        chatGptMessages = messages,
                        chatGptStreamingText = "",
                        chatGptStreamingThinkingSummary = null,
                        chatGptStreamingThinkingText = "",
                        chatGptStreamingRecap = null,
                        chatGptSending = false,
                        chatGptParentId = messageId,
                        chatGptError = null,
                    )
                }
                if (incognito) refreshUsage() else refreshChatGpt()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (chatGptStreamGen.get() != gen) return@launch
                _state.update {
                    it.copy(
                        chatGptSending = false,
                        chatGptStreamingText = "",
                        chatGptStreamingThinkingSummary = null,
                        chatGptStreamingThinkingText = "",
                        chatGptStreamingRecap = null,
                        chatGptError = L10n.t("发送失败：${failure.message ?: failure}", "傳送失敗：${failure.message ?: failure}", "Send failed: ${failure.message ?: failure}"),
                    )
                }
            }
        }
    }

    fun stopChatGpt() {
        val streaming = _state.value.chatGptStreamingText
        val summary = _state.value.chatGptStreamingRecap ?: _state.value.chatGptStreamingThinkingSummary
        val body = _state.value.chatGptStreamingThinkingText.ifBlank { null }
        chatGptStreamGen.incrementAndGet()
        chatGptStreamJob?.cancel()
        chatGptStreamJob = null
        _state.update { state ->
            val messages = if (streaming.isNotBlank() && state.chatGptSending) {
                state.chatGptMessages + ChatGptMessage("assistant", streaming, summary, body)
            } else {
                state.chatGptMessages
            }
            state.copy(
                chatGptSending = false,
                chatGptStreamingText = "",
                chatGptStreamingThinkingSummary = null,
                chatGptStreamingThinkingText = "",
                chatGptStreamingRecap = null,
                chatGptMessages = messages,
            )
        }
    }

    fun renameChatGpt(id: String, title: String) {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            runCatching { chatGptClient.renameConversation(id, trimmed) }
                .onSuccess {
                    _state.update { current ->
                        current.copy(
                            chatGptConversations = current.chatGptConversations.map {
                                if (it.id == id) it.copy(title = trimmed) else it
                            },
                            chatGptTitle = if (current.chatGptSelectedId == id) trimmed else current.chatGptTitle,
                            chatGptError = null,
                        )
                    }
                }
                .onFailure { failure ->
                    if (failure is CancellationException) throw failure
                    _state.update { it.copy(chatGptError = L10n.t("重命名失败：${failure.message ?: failure}", "重新命名失敗：${failure.message ?: failure}", "Rename failed: ${failure.message ?: failure}")) }
                }
        }
    }

    fun deleteChatGpt(id: String) {
        viewModelScope.launch {
            runCatching { chatGptClient.deleteConversation(id) }
                .onSuccess {
                    _state.update { current ->
                        current.copy(chatGptConversations = current.chatGptConversations.filterNot { it.id == id })
                    }
                    if (_state.value.chatGptSelectedId == id) newChatGpt()
                }
                .onFailure { failure ->
                    if (failure is CancellationException) throw failure
                    _state.update { it.copy(chatGptListError = L10n.t("删除失败：${failure.message ?: failure}", "刪除失敗：${failure.message ?: failure}", "Delete failed: ${failure.message ?: failure}")) }
                }
        }
    }

    // ---- diagnostics smoke test -----------------------------------------------------------

    fun sendTestMessage() {
        if (_state.value.turnRunning || !_state.value.engineReady) return
        viewModelScope.launch {
            _state.update {
                it.copy(
                    turnRunning = true,
                    streamingText = "",
                    turnResult = null,
                    turnError = null,
                )
            }
            val result = engine.sendTestTurn(TEST_PROMPT) { accumulated ->
                _state.update { it.copy(streamingText = accumulated) }
            }
            result
                .onSuccess { reply ->
                    _state.update {
                        it.copy(turnRunning = false, streamingText = reply, turnResult = reply)
                    }
                }
                .onFailure { failure ->
                    _state.update {
                        it.copy(turnRunning = false, turnError = failure.message ?: failure.toString())
                    }
                }
        }
    }

    private fun describeEngineState(engineState: CodexEngine.State): String = when (engineState) {
        is CodexEngine.State.Stopped -> L10n.t("未启动", "未啟動", "Not started")
        is CodexEngine.State.Starting -> L10n.t("正在启动…", "正在啟動…", "Starting…")
        is CodexEngine.State.Ready -> L10n.t("就绪", "就緒", "Ready")
        is CodexEngine.State.Failed -> L10n.t("失败：${engineState.message}", "失敗：${engineState.message}", "Failed: ${engineState.message}")
    }

    private fun describeAccount(account: JsonObject?): String {
        if (account == null) return L10n.t("未登录", "未登入", "Signed out")
        val type = account.string("type") ?: L10n.t("未知", "未知", "Unknown")
        return when (type) {
            "chatgpt" -> buildString {
                append("ChatGPT")
                account.string("planType")?.let { append(" · $it") }
                account.string("workspaceName")?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
            }

            "apiKey" -> "API Key"
            else -> type
        }
    }

    private fun openUrl(url: String, failurePrefix: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { getApplication<Application>().startActivity(intent) }.onFailure { failure ->
            _state.update { it.copy(loginHint = "$failurePrefix：${failure.message ?: failure}") }
        }
    }

    override fun onCleared() {
        loopJob?.cancel()
        loopJob = null
        updatePollJob?.cancel()
        updateDownloadJob?.cancel()
        if (KzlDiveState.onEmergencyStop === emergencyStopCallback) KzlDiveState.onEmergencyStop = null
        engine.stop()
        phoneBridge.stop()
        providerBridge.stop()
        super.onCleared()
    }

    private fun deleteRecursively(file: File) {
        if (!file.exists()) return
        file.walkBottomUp().forEach { entry -> runCatching { entry.delete() } }
    }

    companion object {
        val TEST_PROMPT = L10n.t("请只回复：CODEX_ANDROID_OK", "請只回覆：CODEX_ANDROID_OK", "Reply with exactly: CODEX_ANDROID_OK")
        const val PREFS_NAME = "codex_settings"
        const val KEY_MODEL = "selected_model"
        const val KEY_EFFORT = "selected_effort"
        const val KEY_SERVICE_TIER = "selected_service_tier"
        const val KEY_PROVIDERS = "custom_model_providers"
        const val KEY_PROVIDER = "selected_provider"
        const val KEY_RUN_MODE = "run_mode"
        const val KEY_SKIP_LOGIN = "skip_login"
        const val KEY_APP_MODE = "app_mode"
        const val KEY_CHATGPT_MODEL = "chatgpt_model"
        const val KEY_TURN_METRICS = "turn_metrics"
        const val KEY_REQUEST_LOGS = "request_logs_v1"
        const val KEY_LAST_COMMIT_SHA = "update_last_commit_sha"
        const val KEY_DISMISSED_RELEASE_VERSION = "update_dismissed_release_version"
        const val UPDATE_CHECK_INTERVAL_MS = 10L * 60L * 1000L
    }
}
