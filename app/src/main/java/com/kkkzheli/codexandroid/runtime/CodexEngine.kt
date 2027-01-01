// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.runtime

import com.kkkzheli.codexandroid.app.L10n
import com.kkkzheli.codexandroid.logs.AppLog
import com.kkkzheli.codexandroid.dive.KzlDiveMcp
import com.kkkzheli.codexandroid.phone.AndroidPhoneMcp
import com.kkkzheli.codexandroid.phone.PhoneBridgeServer
import com.kkkzheli.codexandroid.protocol.AppServerClient
import com.kkkzheli.codexandroid.protocol.ApprovalRequest
import com.kkkzheli.codexandroid.protocol.ApprovalRouter
import com.kkkzheli.codexandroid.protocol.BrowserLogin
import com.kkkzheli.codexandroid.protocol.CollaborationModePayload
import com.kkkzheli.codexandroid.protocol.DeviceCodeLogin
import com.kkkzheli.codexandroid.protocol.JsonRpcClient
import com.kkkzheli.codexandroid.protocol.ModelInfo
import com.kkkzheli.codexandroid.protocol.ThreadPage
import com.kkkzheli.codexandroid.protocol.TurnProgress
import com.kkkzheli.codexandroid.protocol.TurnReducer
import com.kkkzheli.codexandroid.protocol.string
import com.kkkzheli.codexandroid.usage.TokenUsageSummary
import com.kkkzheli.codexandroid.usage.UsageSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

class StartGeneration {
    private val counter = AtomicInteger(0)

    fun next(): Int = counter.incrementAndGet()

    fun invalidate() {
        counter.incrementAndGet()
    }

    fun isCurrent(token: Int): Boolean = counter.get() == token
}

/**
 * Owns the single on-device `codex app-server` child process and exposes the operations
 * Phase 0 needs: initialization, account/login, models and one smoke-test turn.
 */
data class PendingApproval(
    val raw: JsonObject,
    val request: ApprovalRequest,
)

class CodexEngine(
    private val paths: RuntimePaths,
    private val parentScope: CoroutineScope,
    private val launcher: EngineLauncher = ProcessEngineLauncher,
    private val phoneBridge: PhoneBridgeServer? = null,
) {
    sealed interface State {
        data object Stopped : State
        data object Starting : State
        data object Ready : State
        data class Failed(val message: String) : State
    }

    private val _state = MutableStateFlow<State>(State.Stopped)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _logs = MutableStateFlow<List<String>>(emptyList())
    val logs: StateFlow<List<String>> = _logs.asStateFlow()

    private val _notifications = MutableSharedFlow<JsonObject>(extraBufferCapacity = 256)
    val notifications: SharedFlow<JsonObject> = _notifications.asSharedFlow()

    private val _serverRequests = MutableSharedFlow<JsonObject>(extraBufferCapacity = 64)
    val serverRequests: SharedFlow<JsonObject> = _serverRequests.asSharedFlow()

    private val _approvals = MutableStateFlow<List<PendingApproval>>(emptyList())
    val approvals: StateFlow<List<PendingApproval>> = _approvals.asStateFlow()

    private val stopping = AtomicBoolean(false)
    private val startGeneration = StartGeneration()
    private var runScope: CoroutineScope? = null
    private var activeProcess: EngineProcess? = null
    private var rpc: JsonRpcClient? = null
    private var client: AppServerClient? = null
    private var runExit: CompletableDeferred<Int>? = null

    suspend fun start(
        proxyUrl: String? = null,
        extraEnv: Map<String, String> = emptyMap(),
        extraArgs: List<String> = emptyList(),
    ): Result<Unit> {
        if (_state.value is State.Ready) return Result.success(Unit)
        if (_state.value is State.Starting) {
            return Result.failure(IllegalStateException("Codex engine is already starting"))
        }

        stop()
        _approvals.value = emptyList()
        stopping.set(false)
        val generation = startGeneration.next()
        _state.value = State.Starting
        val effectiveProxy = proxyUrl?.trim().orEmpty()
        addLog(if (effectiveProxy.isEmpty()) L10n.t("正在启动 Codex 引擎…", "正在啟動 Codex 引擎…", "Starting Codex engine…") else L10n.t("正在启动 Codex 引擎（已启用代理）…", "正在啟動 Codex 引擎（已啟用代理）…", "Starting Codex engine (proxy enabled)…"))

        val engineScope = CoroutineScope(parentScope.coroutineContext + SupervisorJob(parentScope.coroutineContext[Job]))
        runScope = engineScope
        val exitSignal = CompletableDeferred<Int>()
        runExit = exitSignal

        var running: EngineProcess? = null
        var runRpc: JsonRpcClient? = null
        return try {
            preparePhoneTools()
            val spec = ProotCommand.appServer(paths.toProotPaths(), effectiveProxy, extraEnv, extraArgs)
            val launched = launcher.launch(
                spec = spec,
                scope = engineScope,
                onStderr = onStderr@{ line ->
                    if (!startGeneration.isCurrent(generation)) return@onStderr
                    addLog("stderr: $line")
                },
                onExit = onExit@{ code ->
                    // runRpc/exitSignal belong to this run only, so waking waiters is safe
                    // even for a stale run; only the current run may change shared state.
                    runRpc?.failPending(-32000, "Codex engine exited (code=$code)")
                    exitSignal.complete(code)
                    if (!startGeneration.isCurrent(generation)) return@onExit
                    _approvals.value = emptyList()
                    addLog(L10n.t("引擎进程退出：code=$code", "引擎程序結束：code=$code", "Engine process exited: code=$code"))
                    if (!stopping.get()) {
                        _state.value = State.Failed("Codex engine exited (code=$code)")
                    }
                },
            )
            running = launched
            activeProcess = launched
            val newRpc = JsonRpcClient(launched.transport, engineScope)
            runRpc = newRpc
            rpc = newRpc
            newRpc.start()

            engineScope.launch {
                newRpc.notifications.collect { _notifications.emit(it) }
            }
            engineScope.launch {
                newRpc.protocolErrors.collect { line -> addLog("protocol: $line") }
            }
            engineScope.launch {
                newRpc.serverRequests.collect { request ->
                    _serverRequests.emit(request)
                    val method = request.string("method") ?: "unknown"
                    val parsed = try {
                        ApprovalRouter.parse(request)
                    } catch (t: IllegalArgumentException) {
                        addLog(L10n.t("审批请求无效：$method（${t.message}）", "審批請求無效：$method（${t.message}）", "Invalid approval request: $method (${t.message})"))
                        null
                    }
                    if (parsed != null) {
                        _approvals.update { it + PendingApproval(request, parsed) }
                        addLog(L10n.t("等待用户审批：$method", "等待使用者審批：$method", "Waiting for user approval: $method"))
                    } else {
                        addLog(L10n.t("服务端请求（本版本不支持，已拒绝）：$method", "伺服器請求（本版本不支援，已拒絕）：$method", "Server request (unsupported in this version, declined): $method"))
                        val id = request["id"]
                        if (id != null) {
                            runCatching {
                                newRpc.respondError(id, -32000, "unsupported server request in this build")
                            }
                        }
                    }
                }
            }

            val newClient = AppServerClient(newRpc)
            val init = newClient.initialize()
            if (!startGeneration.isCurrent(generation)) {
                return Result.failure(IllegalStateException("Engine stopped during startup"))
            }
            addLog(L10n.t("initialize 成功：userAgent=${init.string("userAgent") ?: "n/a"}", "initialize 成功：userAgent=${init.string("userAgent") ?: "n/a"}", "initialize succeeded: userAgent=${init.string("userAgent") ?: "n/a"}"))
            val account = newClient.readAccount()
            if (!startGeneration.isCurrent(generation)) {
                return Result.failure(IllegalStateException("Engine stopped during startup"))
            }
            addLog(if (account == null) L10n.t("当前未登录", "目前未登入", "Not signed in") else L10n.t("当前已登录：${account.string("type") ?: "unknown"}", "目前登入中：${account.string("type") ?: "unknown"}", "Signed in: ${account.string("type") ?: "unknown"}"))
            client = newClient
            _state.value = State.Ready
            Result.success(Unit)
        } catch (t: Throwable) {
            runCatching { engineScope.cancel() }
            runCatching { running?.destroy() }
            if (startGeneration.isCurrent(generation)) {
                val message = t.message ?: t.toString()
                _state.value = State.Failed(message)
                addLog(L10n.t("启动失败：$message", "啟動失敗：$message", "Start failed: $message"))
                if (activeProcess === running) activeProcess = null
                if (rpc === runRpc) rpc = null
                client = null
            }
            Result.failure(t)
        }
    }

    suspend fun account(): JsonObject? = requireClient().readAccount()

    suspend fun beginBrowserLogin(): BrowserLogin = requireClient().startChatGptLogin()

    suspend fun beginDeviceLogin(): DeviceCodeLogin = requireClient().startDeviceCodeLogin()

    suspend fun listModels(providerId: String? = null): List<ModelInfo> = requireClient().listModels(providerId)

    suspend fun listSkills(forceReload: Boolean = true): List<com.kkkzheli.codexandroid.protocol.SkillInfo> =
        requireClient().listSkills(forceReload)

    suspend fun forkThread(threadId: String): String = requireClient().forkThread(threadId)

    suspend fun listThreads(
        limit: Int = 30,
        cursor: String? = null,
        archived: Boolean = false,
        searchTerm: String? = null,
    ): ThreadPage = requireClient().listThreads(limit, cursor, archived, searchTerm)

    suspend fun readThread(threadId: String, includeTurns: Boolean = true): JsonObject =
        requireClient().readThread(threadId, includeTurns)

    suspend fun resumeThread(
        threadId: String,
        model: String?,
        effort: String?,
        approvalPolicy: String = "untrusted",
        modelProvider: String? = null,
        serviceTier: String? = null,
    ): JsonObject = requireClient().resumeThread(threadId, model, effort, approvalPolicy, modelProvider, serviceTier)

    suspend fun renameThread(threadId: String, name: String) = requireClient().renameThread(threadId, name)

    suspend fun archiveThread(threadId: String) = requireClient().archiveThread(threadId)

    suspend fun unarchiveThread(threadId: String) = requireClient().unarchiveThread(threadId)

    suspend fun deleteThread(threadId: String) = requireClient().deleteThread(threadId)

    suspend fun startNewThread(
        model: String?,
        effort: String?,
        approvalPolicy: String = "untrusted",
        modelProvider: String? = null,
        serviceTier: String? = null,
    ): String = requireClient().startThread(model, WORKSPACE_CWD, effort, approvalPolicy, modelProvider, serviceTier)

    suspend fun sendMessage(
        threadId: String,
        text: String,
        model: String? = null,
        effort: String? = null,
        approvalPolicy: String? = null,
        serviceTierForTurn: String? = null,
        collaborationMode: CollaborationModePayload? = null,
    ): String = requireClient().startTurn(threadId, text, model, effort, approvalPolicy, serviceTierForTurn, collaborationMode)

    suspend fun updateThreadCollaborationMode(
        threadId: String,
        mode: String,
        model: String,
        effort: String?,
    ) = requireClient().updateThreadSettings(
        threadId,
        CollaborationModePayload(mode = mode, model = model, reasoningEffort = effort),
    )

    suspend fun steer(threadId: String, expectedTurnId: String, text: String): String =
        requireClient().steerTurn(threadId, expectedTurnId, text)

    suspend fun interrupt(threadId: String, turnId: String) = requireClient().interruptTurn(threadId, turnId)

    suspend fun logout() = requireClient().logout()

    suspend fun readRateLimits(): UsageSnapshot? = requireClient().readRateLimits()

    suspend fun readTokenUsage(threadId: String? = null): TokenUsageSummary? =
        requireClient().readTokenUsage(threadId)

    suspend fun startReview(threadId: String, target: JsonObject): JsonObject =
        requireClient().startReview(threadId, target)

    suspend fun listPlugins(): JsonObject = requireClient().listPlugins()

    suspend fun readThreadTokenUsage(threadId: String) = requireClient().readThreadTokenUsage(threadId)

    suspend fun compactThread(threadId: String) = requireClient().compactThread(threadId)

    suspend fun setThreadGoal(threadId: String, objective: String): JsonObject =
        requireClient().setThreadGoal(threadId, objective)

    suspend fun listMcpServers(threadId: String? = null): JsonObject = requireClient().listMcpServers(threadId)

    suspend fun mcpOauthLogin(name: String, threadId: String? = null): JsonObject = requireClient().mcpOauthLogin(name, threadId)

    suspend fun respondApproval(requestId: JsonElement, result: JsonObject): Result<Unit> {
        val activeRpc = rpc ?: return Result.failure(IllegalStateException("Codex engine is not ready"))
        return try {
            activeRpc.respond(requestId, result)
            _approvals.update { list -> list.filterNot { it.raw["id"] == requestId } }
            Result.success(Unit)
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            addLog(L10n.t("审批响应发送失败：${t.message ?: t}", "審批回應傳送失敗：${t.message ?: t}", "Failed to send approval response: ${t.message ?: t}"))
            Result.failure(t)
        }
    }

    suspend fun rejectApproval(requestId: JsonElement, reason: String = "User denied") {
        val activeRpc = rpc
        if (activeRpc != null) {
            try {
                activeRpc.respondError(requestId, -32000, reason)
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                addLog(L10n.t("审批拒绝发送失败：${t.message ?: t}", "審批拒絕傳送失敗：${t.message ?: t}", "Failed to send approval decline: ${t.message ?: t}"))
            }
        }
        _approvals.update { list -> list.filterNot { it.raw["id"] == requestId } }
    }

    /**
     * Runs a real turn on a fresh thread and returns the final assistant text.
     * [onDelta] receives the accumulated assistant text so far whenever a delta arrives.
     */
    suspend fun sendTestTurn(text: String, onDelta: (String) -> Unit): Result<String> {
        val server = client ?: return Result.failure(IllegalStateException("Codex engine is not ready"))
        val activeScope = runScope ?: return Result.failure(IllegalStateException("Codex engine is not running"))

        var collector: Job? = null
        var exitWatcher: Job? = null
        return try {
            val models = server.listModels()
            val model = models.firstOrNull { it.isDefault && !it.hidden }
                ?: models.firstOrNull { !it.hidden }
                ?: models.firstOrNull()
                ?: error("no available models returned by model/list")
            val threadId = server.startThread(model.model, "/root/workspace")
            addLog(L10n.t("已创建线程：$threadId（模型 ${model.model}）", "已建立執行緒：$threadId（模型 ${model.model}）", "Thread created: $threadId (model ${model.model})"))

            val finished = CompletableDeferred<TurnProgress>()
            val progressRef = AtomicReference(TurnProgress())
            var activeTurnId: String? = null
            val exitSignal = runExit
            exitWatcher = if (exitSignal != null) {
                activeScope.launch(start = CoroutineStart.UNDISPATCHED) {
                    try {
                        val code = exitSignal.await()
                        finished.completeExceptionally(IllegalStateException("Codex engine exited (code=$code)"))
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        finished.completeExceptionally(t)
                    }
                }
            } else {
                null
            }
            collector = activeScope.launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    notifications.collect { message ->
                        val params = message["params"] as? JsonObject
                        val eventThread = params?.string("threadId")
                        if (eventThread != null && eventThread != threadId) return@collect
                        val method = message.string("method")
                        if (method == "turn/completed") {
                            val eventTurnId = (params?.get("turn") as? JsonObject)?.string("id")
                            val expected = activeTurnId
                            if (expected != null && eventTurnId != null && eventTurnId != expected) return@collect
                        }
                        val before = progressRef.get()
                        val after = TurnReducer.reduce(before, message)
                        if (after === before) return@collect
                        progressRef.set(after)
                        if (after.warnings.size > before.warnings.size) {
                            after.warnings.drop(before.warnings.size).forEach { addLog(L10n.t("警告：$it", "警告：$it", "Warning: $it")) }
                        }
                        if (after.error != null && after.error != before.error) {
                            addLog(L10n.t("错误：${after.error}", "錯誤：${after.error}", "Error: ${after.error}"))
                        }
                        if (method == "item/agentMessage/delta") {
                            onDelta(after.deltaText)
                        }
                        if (after.completed) {
                            finished.complete(after)
                        }
                    }
                } catch (t: Throwable) {
                    finished.completeExceptionally(t)
                }
            }

            val turnId = server.startTurn(threadId, text)
            activeTurnId = turnId
            addLog(L10n.t("已提交 turn：$turnId", "已提交 turn：$turnId", "Turn submitted: $turnId"))

            val finalProgress = withTimeoutOrNull(180_000) { finished.await() }
            if (finalProgress == null) {
                addLog(L10n.t("等待 turn 完成超时", "等待 turn 完成逾時", "Timed out waiting for the turn"))
                return Result.failure(IllegalStateException("Timed out waiting for turn/completed"))
            }
            val error = finalProgress.error
            if (error != null) {
                addLog(L10n.t("turn 失败：$error", "turn 失敗：$error", "Turn failed: $error"))
                return Result.failure(IllegalStateException("Turn failed: $error"))
            }
            val reply = TurnReducer.finalText(finalProgress)
            addLog(L10n.t("turn 完成：status=${finalProgress.status}，回复 ${reply.length} 字符", "turn 完成：status=${finalProgress.status}，回覆 ${reply.length} 字元", "Turn completed: status=${finalProgress.status}, reply length ${reply.length}"))
            Result.success(reply)
        } catch (t: Throwable) {
            addLog(L10n.t("测试 turn 异常：${t.message ?: t}", "測試 turn 異常：${t.message ?: t}", "Test turn error: ${t.message ?: t}"))
            Result.failure(t)
        } finally {
            collector?.cancel()
            exitWatcher?.cancel()
        }
    }

    fun stop() {
        stopping.set(true)
        startGeneration.invalidate()
        runCatching { rpc?.failPending(-32000, "Codex engine stopped") }
        runCatching { runExit?.completeExceptionally(IllegalStateException("Codex engine stopped")) }
        runCatching { activeProcess?.destroy() }
        runCatching { runScope?.cancel() }
        _approvals.value = emptyList()
        activeProcess = null
        rpc = null
        client = null
        runScope = null
        runExit = null
        if (_state.value !is State.Stopped) {
            _state.value = State.Stopped
        }
    }

    private fun preparePhoneTools() {
        val bridge = phoneBridge ?: return
        runCatching {
            bridge.ensureStarted()
            AndroidPhoneMcp.install(paths.rootfs, bridge.port, bridge.token)
            KzlDiveMcp.install(paths.rootfs, bridge.port, bridge.token)
        }.onSuccess {
            addLog(L10n.t("手机操控已启用：kzlphoneuse + kzldive MCP（127.0.0.1:${bridge.port}）", "手機操控已啟用：kzlphoneuse + kzldive MCP（127.0.0.1:${bridge.port}）", "Phone control enabled: kzlphoneuse + kzldive MCP (127.0.0.1:${bridge.port})"))
        }.onFailure { error ->
            addLog(L10n.t("手机操控不可用：${error.message}", "手機操控不可用：${error.message}", "Phone control unavailable: ${error.message}"))
        }
    }

    private fun requireClient(): AppServerClient =
        client ?: throw IllegalStateException("Codex engine is not ready")

    private fun addLog(message: String) {
        val timestamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val line = "[$timestamp] ${redact(message)}"
        _logs.update { (it + line).takeLast(MAX_LOG_LINES) }
        AppLog.log(classifyEngineLogLevel(message), "engine", line)
    }

    private fun redact(line: String): String {
        var result = line
        for (pattern in SECRET_PATTERNS) {
            result = pattern.replace(result) { match ->
                match.groupValues[1] + "[redacted]"
            }
        }
        return result
    }

    companion object {
        private const val MAX_LOG_LINES = 400
        private const val WORKSPACE_CWD = "/root/workspace"

        private val SECRET_PATTERNS = listOf(
            Regex("(?i)(Bearer\\s+)[A-Za-z0-9._~+/=-]+"),
            Regex("(?i)(\"?(?:access_token|refresh_token|id_token|api_key|authorization|password)\"?\\s*[:=]\\s*\"?)[^\",\\s}]+"),
        )
    }
}

/** Known recoverable Codex stderr lines are warnings, not hard engine errors. */
internal fun classifyEngineLogLevel(message: String): String {
    val lower = message.lowercase(Locale.US)
    val recoverableMarkers = listOf(
        "could not find bubblewrap on path",
        "failed to refresh available models",
        "model catalog refresh after auth change failed or timed out",
        "defaulting to fallback metadata",
    )
    if (recoverableMarkers.any { lower.contains(it) } && !lower.contains("start failed")) return "WARN"
    return when {
        message.contains("错误", ignoreCase = true) || message.contains("Error", ignoreCase = true) ||
            message.contains("失败", ignoreCase = true) || message.contains("Failed", ignoreCase = true) ||
            message.contains("异常", ignoreCase = true) -> "ERROR"
        message.contains("警告", ignoreCase = true) || message.contains("Warning", ignoreCase = true) -> "WARN"
        else -> "INFO"
    }
}
