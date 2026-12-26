package com.kkkzheli.codexandroid.diag

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kkkzheli.codexandroid.protocol.string
import com.kkkzheli.codexandroid.runtime.CodexEngine
import com.kkkzheli.codexandroid.runtime.ProcessRunner
import com.kkkzheli.codexandroid.runtime.ProotCommand
import com.kkkzheli.codexandroid.runtime.RuntimeBootstrap
import com.kkkzheli.codexandroid.runtime.RuntimePaths
import com.kkkzheli.codexandroid.runtime.SystemProxy
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

data class DeviceCodeInfo(
    val verificationUrl: String,
    val userCode: String,
)

data class DiagnosticsUiState(
    val busy: Boolean = false,
    val steps: List<String> = emptyList(),
    val smokeOutput: String? = null,
    val error: String? = null,
    val smokePassed: Boolean = false,
    val engineState: String = "未启动",
    val engineReady: Boolean = false,
    val engineBusy: Boolean = false,
    val account: String = "未登录",
    val loginHint: String? = null,
    val loginPending: Boolean = false,
    val loginUrl: String? = null,
    val deviceCode: DeviceCodeInfo? = null,
    val modelsSummary: String? = null,
    val turnRunning: Boolean = false,
    val streamingText: String = "",
    val turnResult: String? = null,
    val turnError: String? = null,
    val systemProxyEnabled: Boolean = false,
    val logs: List<String> = emptyList(),
)

class DiagnosticsViewModel(application: Application) : AndroidViewModel(application) {
    private val _state = MutableStateFlow(DiagnosticsUiState())
    val state: StateFlow<DiagnosticsUiState> = _state.asStateFlow()

    private val engine = CodexEngine(RuntimePaths.from(application), viewModelScope)
    private var pendingLoginId: String? = null

    init {
        viewModelScope.launch {
            engine.state.collect { engineState ->
                _state.update {
                    it.copy(
                        engineState = when (engineState) {
                            is CodexEngine.State.Stopped -> "未启动"
                            is CodexEngine.State.Starting -> "正在启动…"
                            is CodexEngine.State.Ready -> "就绪"
                            is CodexEngine.State.Failed -> "失败：${engineState.message}"
                        },
                        engineReady = engineState is CodexEngine.State.Ready,
                    )
                }
            }
        }
        viewModelScope.launch {
            engine.logs.collect { logs -> _state.update { it.copy(logs = logs) } }
        }
        viewModelScope.launch {
            engine.notifications.collect { message ->
                when (message.string("method")) {
                    "account/login/completed" -> {
                        val params = message["params"] as? JsonObject ?: return@collect
                        val loginId = params.string("loginId")
                        if (loginId != null && pendingLoginId != null && loginId != pendingLoginId) return@collect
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
                        } else {
                            val error = params.string("error") ?: "未知错误"
                            _state.update {
                                it.copy(loginPending = false, loginHint = "登录失败：$error")
                            }
                        }
                    }

                    "account/updated" -> {
                        if (_state.value.account == "未登录" && _state.value.engineReady) {
                            refreshAccount()
                        }
                    }
                }
            }
        }
        prepareAndCheck()
    }

    fun prepareAndCheck() {
        if (_state.value.busy) return
        val app = getApplication<Application>()
        val paths = RuntimePaths.from(app)
        viewModelScope.launch {
            _state.update {
                it.copy(
                    busy = true,
                    steps = emptyList(),
                    smokeOutput = null,
                    error = null,
                    smokePassed = false,
                    engineBusy = false,
                )
            }
            val bootstrap = RuntimeBootstrap(app, paths)
            val prepared = bootstrap.prepare { step ->
                _state.update { it.copy(steps = it.steps + step) }
            }
            val failure = prepared.exceptionOrNull()
            if (failure != null) {
                _state.update {
                    it.copy(
                        busy = false,
                        error = "环境准备失败：${failure.message ?: failure.toString()}",
                    )
                }
                return@launch
            }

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
                    error = if (passed) null else "PRoot 自检未通过",
                )
            }
            if (passed) {
                startEngine()
            }
        }
    }

    fun clearAndRetry() {
        if (_state.value.busy) return
        engine.stop()
        val paths = RuntimePaths.from(getApplication())
        viewModelScope.launch {
            _state.value = DiagnosticsUiState(busy = true, steps = listOf("清除运行环境"))
            withContext(Dispatchers.IO) {
                deleteRecursively(paths.runtimeDir)
            }
            _state.value = DiagnosticsUiState()
            prepareAndCheck()
        }
    }

    fun startEngine() {
        if (_state.value.engineBusy || _state.value.engineReady) return
        val app = getApplication<Application>()
        val paths = RuntimePaths.from(app)
        viewModelScope.launch {
            _state.update { it.copy(engineBusy = true, loginHint = null, turnError = null) }
            // Always run prepare: when already bootstrapped its fast path refreshes
            // resolv.conf for the current network and ensures the CA bundle.
            _state.update { it.copy(steps = emptyList()) }
            val prepared = RuntimeBootstrap(app, paths).prepare { step ->
                _state.update { it.copy(steps = it.steps + step) }
            }
            if (prepared.isFailure) {
                _state.update {
                    it.copy(
                        engineBusy = false,
                        error = "环境准备失败：${prepared.exceptionOrNull()?.message ?: "未知错误"}",
                    )
                }
                return@launch
            }
            val proxyUrl = SystemProxy.detect(app)
            _state.update { it.copy(systemProxyEnabled = proxyUrl != null) }
            val startedAt = System.currentTimeMillis()
            val result = engine.start(proxyUrl)
            val elapsed = System.currentTimeMillis() - startedAt
            if (result.isSuccess) {
                _state.update {
                    it.copy(
                        engineBusy = false,
                        loginHint = "引擎就绪，用时 ${elapsed} ms",
                    )
                }
                refreshAccount()
                refreshModels()
            } else {
                _state.update {
                    it.copy(
                        engineBusy = false,
                        loginHint = "引擎启动失败：${result.exceptionOrNull()?.message ?: "未知错误"}",
                    )
                }
            }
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
            val result = runCatching { engine.beginBrowserLogin() }
            result.onSuccess { login ->
                pendingLoginId = login.loginId
                _state.update {
                    it.copy(
                        loginUrl = login.authUrl,
                        loginHint = "已打开浏览器，请在手机上完成 ChatGPT 登录",
                    )
                }
                openUrl(login.authUrl, "无法打开浏览器")
            }.onFailure { failure ->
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
            val result = runCatching { engine.beginDeviceLogin() }
            result.onSuccess { login ->
                pendingLoginId = login.loginId
                _state.update {
                    it.copy(
                        deviceCode = DeviceCodeInfo(login.verificationUrl, login.userCode),
                        loginHint = "请在浏览器中输入验证码完成登录",
                    )
                }
                openUrl(login.verificationUrl, "无法打开设备码页面")
            }.onFailure { failure ->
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
            result.onSuccess { reply ->
                _state.update {
                    it.copy(
                        turnRunning = false,
                        streamingText = reply,
                        turnResult = reply,
                    )
                }
            }.onFailure { failure ->
                _state.update {
                    it.copy(
                        turnRunning = false,
                        turnError = failure.message ?: failure.toString(),
                    )
                }
            }
        }
    }

    fun refreshAccount() {
        if (engine.state.value !is CodexEngine.State.Ready) return
        viewModelScope.launch {
            val account = runCatching { engine.account() }.getOrNull()
            _state.update { it.copy(account = describeAccount(account)) }
        }
    }

    fun refreshModels() {
        if (engine.state.value !is CodexEngine.State.Ready) return
        viewModelScope.launch {
            val models = runCatching { engine.listModels() }.getOrNull().orEmpty()
            val visible = models.filter { !it.hidden }
            val default = visible.firstOrNull { it.isDefault } ?: visible.firstOrNull()
            _state.update {
                it.copy(
                    modelsSummary = when {
                        default == null -> "未获取到可用模型"
                        else -> "${default.displayName}（${default.model}），可用 ${visible.size} 个"
                    },
                )
            }
        }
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
            _state.update {
                it.copy(loginHint = "$failurePrefix：${failure.message ?: failure}")
            }
        }
    }

    override fun onCleared() {
        engine.stop()
        super.onCleared()
    }

    private fun deleteRecursively(file: File) {
        if (!file.exists()) return
        file.walkBottomUp().forEach { entry ->
            runCatching { entry.delete() }
        }
    }

    companion object {
        const val TEST_PROMPT = "请只回复：CODEX_ANDROID_OK"
    }
}
