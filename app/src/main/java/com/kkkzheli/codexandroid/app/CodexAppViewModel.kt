package com.kkkzheli.codexandroid.app

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kkkzheli.codexandroid.chatgpt.ChatGptApiException
import com.kkkzheli.codexandroid.chatgpt.ChatGptAuth
import com.kkkzheli.codexandroid.chatgpt.ChatGptClient
import com.kkkzheli.codexandroid.chatgpt.ChatGptMessage
import com.kkkzheli.codexandroid.chatgpt.ChatGptStreamEvent
import com.kkkzheli.codexandroid.protocol.RunMode
import com.kkkzheli.codexandroid.protocol.ThreadEventReducer
import com.kkkzheli.codexandroid.protocol.ThreadView
import com.kkkzheli.codexandroid.protocol.TurnView
import com.kkkzheli.codexandroid.protocol.autoApprovalResult
import com.kkkzheli.codexandroid.protocol.string
import com.kkkzheli.codexandroid.runtime.CodexEngine
import com.kkkzheli.codexandroid.runtime.PendingApproval
import com.kkkzheli.codexandroid.runtime.ProcessRunner
import com.kkkzheli.codexandroid.runtime.ProotCommand
import com.kkkzheli.codexandroid.runtime.RuntimeBootstrap
import com.kkkzheli.codexandroid.runtime.RuntimePaths
import com.kkkzheli.codexandroid.runtime.SystemProxy
import com.kkkzheli.codexandroid.ui.AppNavigator
import com.kkkzheli.codexandroid.ui.Screen
import java.io.File
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URI
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

class CodexAppViewModel(application: Application) : AndroidViewModel(application) {
    private val _state = MutableStateFlow(AppUiState())
    val state: StateFlow<AppUiState> = _state.asStateFlow()

    private val engine = CodexEngine(RuntimePaths.from(application), viewModelScope)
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
    private val chatGptStreamGen = AtomicInteger(0)

    init {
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
        val savedRunMode = RunMode.fromStored(prefs.getString(KEY_RUN_MODE, null))
        if (savedModel != null || savedEffort != null || savedRunMode != RunMode.MANUAL) {
            _state.update {
                it.copy(
                    selectedModel = savedModel,
                    selectedEffort = savedEffort,
                    runMode = savedRunMode,
                )
            }
        }
        val savedMode = AppMode.fromStored(prefs.getString(KEY_APP_MODE, null))
        val savedChatGptModel = prefs.getString(KEY_CHATGPT_MODEL, null) ?: "auto"
        if (savedMode != AppMode.CODEX || savedChatGptModel != "auto") {
            _state.update { it.copy(appMode = savedMode, chatGptModel = savedChatGptModel) }
        }
        bootstrapAndCheck()
    }

    private fun handleNotification(message: JsonObject) {
        when (message.string("method")) {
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
                            loginHint = "登录成功，正在刷新账号…",
                            loginUrl = null,
                            deviceCode = null,
                        )
                    }
                    refreshAccount()
                    refreshModels()
                    refreshThreads()
                    if (_state.value.appMode == AppMode.CHATGPT) refreshChatGpt()
                } else {
                    val error = params.string("error") ?: "未知错误"
                    _state.update {
                        it.copy(loginPending = false, loginHint = "登录失败：$error")
                    }
                }
            }

            "account/updated" -> {
                if (!_state.value.loggedIn && _state.value.engineReady) {
                    refreshAccount()
                }
            }

            else -> {
                _state.update { current ->
                    val view = current.threadView ?: return@update current
                    val updated = ThreadEventReducer.apply(view, message)
                    if (updated === view) current else current.copy(threadView = updated)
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
            val failure = prepared.exceptionOrNull()
            if (failure != null) {
                _state.update {
                    it.copy(
                        busy = false,
                        bootStage = BootStage.Failed,
                        bootError = "环境准备失败：${failure.message ?: failure}",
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
                    bootError = if (passed) null else "PRoot 自检未通过",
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
        val threadId = currentSessionThreadId()
        engine.stop()
        _state.update { it.copy(engineReady = false, engineBusy = false, engineState = "未启动") }
        viewModelScope.launch {
            if (startEngineInternal() && threadId != null && currentSessionThreadId() == threadId) {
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
            val message = prepared.exceptionOrNull()?.message ?: "未知错误"
            _state.update {
                it.copy(
                    engineBusy = false,
                    bootStage = BootStage.Failed,
                    bootError = "环境准备失败：$message",
                )
            }
            return false
        }
        val proxyUrl = SystemProxy.detect(app)
        _state.update {
            it.copy(systemProxyEnabled = proxyUrl != null, bootStage = BootStage.EngineStarting)
        }
        val startedAt = System.currentTimeMillis()
        val result = engine.start(proxyUrl)
        val elapsed = System.currentTimeMillis() - startedAt
        return if (result.isSuccess) {
            _state.update {
                it.copy(
                    engineBusy = false,
                    bootStage = BootStage.Ready,
                    loginHint = "引擎就绪，用时 $elapsed ms",
                )
            }
            refreshAccount()
            refreshModels()
            refreshThreads()
            true
        } else {
            val message = result.exceptionOrNull()?.message ?: "未知错误"
            _state.update {
                it.copy(
                    engineBusy = false,
                    bootStage = BootStage.Failed,
                    bootError = "引擎启动失败：$message",
                    loginHint = "引擎启动失败：$message",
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
            _state.value = AppUiState(busy = true, bootSteps = listOf("清除运行环境"))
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
            val account = runCatching { engine.account() }.getOrNull()
            val loggedIn = account != null
            _state.update { it.copy(accountLabel = describeAccount(account), loggedIn = loggedIn) }
            if (loggedIn && navigator.current == Screen.Onboarding) {
                navigator.reset(Screen.Session(null))
                syncNavigation()
                refreshThreads()
                if (_state.value.appMode == AppMode.CHATGPT) refreshChatGpt()
            }
        }
    }

    fun refreshModels() {
        if (engine.state.value !is CodexEngine.State.Ready) return
        viewModelScope.launch {
            val models = runCatching { engine.listModels() }.getOrNull().orEmpty().filter { !it.hidden }
            val default = models.firstOrNull { it.isDefault } ?: models.firstOrNull()
            _state.update { current ->
                val keepSaved = current.selectedModel?.takeIf { id -> models.any { it.model == id || it.id == id } }
                val selected = keepSaved ?: default?.model
                val selectedInfo = models.firstOrNull { it.model == selected || it.id == selected }
                val savedEffort = current.selectedEffort
                val effort = when {
                    selectedInfo == null -> savedEffort
                    savedEffort != null && (selectedInfo.supportedReasoningEfforts.isEmpty() || savedEffort in selectedInfo.supportedReasoningEfforts) -> savedEffort
                    selectedInfo.defaultReasoningEffort.isNotBlank() -> selectedInfo.defaultReasoningEffort
                    else -> null
                }
                current.copy(
                    models = models,
                    modelsSummary = when {
                        default == null -> "未获取到可用模型"
                        else -> "${default.displayName}（${default.model}），可用 ${models.size} 个"
                    },
                    selectedModel = selected,
                    selectedEffort = effort,
                )
            }
        }
    }

    fun loginWithBrowser() {
        if (!_state.value.engineReady) return
        viewModelScope.launch {
            _state.update {
                it.copy(
                    loginPending = true,
                    loginHint = "正在创建浏览器登录…",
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
                            loginHint = "已打开浏览器，请在手机上完成 ChatGPT 登录",
                        )
                    }
                    openUrl(login.authUrl, "无法打开浏览器")
                }
                .onFailure { failure ->
                    _state.update {
                        it.copy(
                            loginPending = false,
                            loginHint = "创建浏览器登录失败：${failure.message ?: failure}",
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
                    loginHint = "正在获取设备码…",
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
                            loginHint = "请在浏览器中输入验证码完成登录",
                        )
                    }
                    openUrl(login.verificationUrl, "无法打开设备码页面")
                }
                .onFailure { failure ->
                    _state.update {
                        it.copy(
                            loginPending = false,
                            loginHint = "获取设备码失败：${failure.message ?: failure}",
                        )
                    }
                }
        }
    }

    fun reopenLoginUrl() {
        val url = _state.value.loginUrl ?: _state.value.deviceCode?.verificationUrl ?: return
        openUrl(url, "无法打开浏览器")
    }

    fun logout() {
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
                    accountLabel = "未登录",
                    loggedIn = false,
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
                )
            }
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
                    _state.update { it.copy(threadsError = "重命名失败：${failure.message ?: failure}") }
                }
        }
    }

    fun archiveThread(threadId: String) {
        viewModelScope.launch {
            runCatching { engine.archiveThread(threadId) }
                .onSuccess {
                    if (currentSessionThreadId() == threadId) navigateToHome() else refreshThreads()
                }
                .onFailure { failure ->
                    _state.update { it.copy(threadsError = "归档失败：${failure.message ?: failure}") }
                }
        }
    }

    fun deleteThread(threadId: String) {
        viewModelScope.launch {
            runCatching { engine.deleteThread(threadId) }
                .onSuccess {
                    if (currentSessionThreadId() == threadId) {
                        navigateToHome()
                    } else {
                        refreshThreads()
                    }
                }
                .onFailure { failure ->
                    _state.update { it.copy(threadsError = "删除失败：${failure.message ?: failure}") }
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

    fun newThread() {
        if (navigator.current == Screen.Session(null)) {
            _state.update {
                it.copy(
                    threadView = null,
                    threadError = null,
                    threadLoading = false,
                    pendingApprovals = emptyList(),
                )
            }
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
        navigator.push(Screen.Session(threadId))
        syncNavigation()
        loadThread(threadId)
    }

    fun reloadCurrentThread() {
        val threadId = currentSessionThreadId() ?: return
        loadThread(threadId)
    }

    private fun loadThread(threadId: String) {
        viewModelScope.launch {
            _state.update { it.copy(threadLoading = true, threadError = null, threadView = null) }
            val result = runCatching {
                val model = _state.value.selectedModel
                val effort = _state.value.selectedEffort
                engine.resumeThread(threadId, model, effort, _state.value.runMode.approvalPolicy)
                val thread = engine.readThread(threadId, includeTurns = true)
                ThreadEventReducer.seedFromThread(thread)
            }
            result
                .onSuccess { view ->
                    _state.update { current ->
                        if (currentSessionThreadId() == threadId) {
                            current.copy(threadLoading = false, threadView = view, threadError = null)
                        } else {
                            current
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
        val popped = navigator.pop()
        if (!popped) return false
        syncNavigation()
        when (val current = navigator.current) {
            is Screen.Session -> {
                val targetId = current.threadId
                if (targetId == null) {
                    _state.update { it.copy(threadView = null, threadError = null, threadLoading = false) }
                } else if (_state.value.threadView?.threadId != targetId) {
                    loadThread(targetId)
                }
            }

            else -> Unit
        }
        return true
    }

    private fun navigateToHome() {
        navigator.reset(Screen.Session(null))
        _state.update {
            it.copy(
                threadView = null,
                threadLoading = false,
                threadError = null,
                pendingApprovals = emptyList(),
                sending = false,
            )
        }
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

    fun selectModel(model: String) {
        _state.update { current ->
            val info = current.models.firstOrNull { it.model == model || it.id == model }
            val effort = current.selectedEffort?.takeIf { saved ->
                info != null && (info.supportedReasoningEfforts.isEmpty() || saved in info.supportedReasoningEfforts)
            } ?: info?.defaultReasoningEffort?.takeIf { it.isNotBlank() }
                ?: current.selectedEffort.takeIf { info == null }
            current.copy(selectedModel = model, selectedEffort = effort)
        }
        saveModelPrefs()
    }

    fun selectEffort(effort: String) {
        _state.update { it.copy(selectedEffort = effort) }
        saveModelPrefs()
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
            .apply()
    }

    fun send() {
        val state = _state.value
        val text = state.input.trim()
        if (text.isEmpty() || state.sending) return
        val session = state.screen as? Screen.Session ?: return
        val sessionThreadId = session.threadId
        val view = state.threadView
        if (sessionThreadId != null && view == null) return
        if (view != null && view.activeTurnId != null) return
        viewModelScope.launch {
            _state.update { it.copy(sending = true, threadError = null, input = "") }
            val model = _state.value.selectedModel
            val effort = _state.value.selectedEffort
            val approvalPolicy = _state.value.runMode.approvalPolicy
            val result = runCatching {
                val threadId = view?.threadId ?: engine.startNewThread(model, effort, approvalPolicy).also { newId ->
                    _state.update { current ->
                        if (currentSessionThreadId() == sessionThreadId && current.threadView == null) {
                            current.copy(threadView = ThreadView(newId))
                        } else {
                            current
                        }
                    }
                }
                engine.sendMessage(threadId, text, model, effort, approvalPolicy)
            }
            result
                .onSuccess { turnId ->
                    if (view == null) refreshThreads()
                    _state.update { current ->
                        val tv = current.threadView
                        if (tv != null && currentSessionThreadId() == sessionThreadId) {
                            val merged = if (tv.turns.any { it.id == turnId }) {
                                tv
                            } else {
                                tv.copy(turns = tv.turns + TurnView(turnId, "inProgress"))
                            }
                            current.copy(
                                sending = false,
                                threadView = merged.copy(activeTurnId = merged.activeTurnId ?: turnId),
                            )
                        } else {
                            current.copy(sending = false)
                        }
                    }
                }
                .onFailure { failure ->
                    _state.update {
                        it.copy(
                            sending = false,
                            threadError = "发送失败：${failure.message ?: failure}",
                            input = if (it.input.isEmpty()) text else it.input,
                        )
                    }
                }
        }
    }

    fun stop() {
        val view = _state.value.threadView ?: return
        val turnId = view.activeTurnId ?: return
        viewModelScope.launch {
            runCatching { engine.interrupt(view.threadId, turnId) }
                .onFailure { failure ->
                    _state.update { it.copy(threadError = "停止失败：${failure.message ?: failure}") }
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
                            threadError = "追加失败：${failure.message ?: failure}",
                            input = if (it.input.isEmpty()) text else it.input,
                        )
                    }
                }
        }
    }

    fun respondApproval(requestId: JsonElement, result: JsonObject) {
        viewModelScope.launch {
            engine.respondApproval(requestId, result).onFailure { failure ->
                _state.update { it.copy(threadError = "审批响应失败：${failure.message ?: failure}") }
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
        prefs.edit().putString(KEY_APP_MODE, mode.stored).apply()
        _state.update { it.copy(appMode = mode) }
        if (mode == AppMode.CHATGPT) refreshChatGpt() else refreshThreads()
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
            if (listResult.isSuccess && _state.value.chatGptModels.isEmpty()) {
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
            )
        }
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

    fun sendChatGpt() {
        val current = _state.value
        val prompt = current.chatGptInput.trim()
        if (prompt.isEmpty() || current.chatGptSending) return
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
                chatGptMessages = it.chatGptMessages + ChatGptMessage("user", prompt),
            )
        }
        chatGptStreamJob = viewModelScope.launch {
            var conversationId = existingId
            var messageId = parentId
            var assistantText = ""
            try {
                chatGptClient.streamConversation(existingId, parentId, prompt, model).collect { event ->
                    if (chatGptStreamGen.get() != gen) return@collect
                    when (event) {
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
                _state.update { state ->
                    val messages = if (assistantText.isNotBlank()) {
                        state.chatGptMessages + ChatGptMessage("assistant", assistantText)
                    } else {
                        state.chatGptMessages
                    }
                    state.copy(
                        chatGptSelectedId = conversationId ?: state.chatGptSelectedId,
                        chatGptMessages = messages,
                        chatGptStreamingText = "",
                        chatGptSending = false,
                        chatGptParentId = messageId,
                        chatGptError = null,
                    )
                }
                refreshChatGpt()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (chatGptStreamGen.get() != gen) return@launch
                _state.update {
                    it.copy(
                        chatGptSending = false,
                        chatGptStreamingText = "",
                        chatGptError = "发送失败：${failure.message ?: failure}",
                    )
                }
            }
        }
    }

    fun stopChatGpt() {
        val streaming = _state.value.chatGptStreamingText
        chatGptStreamGen.incrementAndGet()
        chatGptStreamJob?.cancel()
        chatGptStreamJob = null
        _state.update { state ->
            val messages = if (streaming.isNotBlank() && state.chatGptSending) {
                state.chatGptMessages + ChatGptMessage("assistant", streaming)
            } else {
                state.chatGptMessages
            }
            state.copy(chatGptSending = false, chatGptStreamingText = "", chatGptMessages = messages)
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
                    _state.update { it.copy(chatGptError = "重命名失败：${failure.message ?: failure}") }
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
                    _state.update { it.copy(chatGptListError = "删除失败：${failure.message ?: failure}") }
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
        is CodexEngine.State.Stopped -> "未启动"
        is CodexEngine.State.Starting -> "正在启动…"
        is CodexEngine.State.Ready -> "就绪"
        is CodexEngine.State.Failed -> "失败：${engineState.message}"
    }

    private fun describeAccount(account: JsonObject?): String {
        if (account == null) return "未登录"
        val type = account.string("type") ?: "未知"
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
        engine.stop()
        super.onCleared()
    }

    private fun deleteRecursively(file: File) {
        if (!file.exists()) return
        file.walkBottomUp().forEach { entry -> runCatching { entry.delete() } }
    }

    companion object {
        const val TEST_PROMPT = "请只回复：CODEX_ANDROID_OK"
        const val PREFS_NAME = "codex_settings"
        const val KEY_MODEL = "selected_model"
        const val KEY_EFFORT = "selected_effort"
        const val KEY_RUN_MODE = "run_mode"
        const val KEY_APP_MODE = "app_mode"
        const val KEY_CHATGPT_MODEL = "chatgpt_model"
    }
}
