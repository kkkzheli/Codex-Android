package com.kkkzheli.codexandroid.diag

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kkkzheli.codexandroid.runtime.ProcessRunner
import com.kkkzheli.codexandroid.runtime.ProotCommand
import com.kkkzheli.codexandroid.runtime.RuntimeBootstrap
import com.kkkzheli.codexandroid.runtime.RuntimePaths
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DiagnosticsUiState(
    val busy: Boolean = false,
    val steps: List<String> = emptyList(),
    val smokeOutput: String? = null,
    val error: String? = null,
)

class DiagnosticsViewModel(application: Application) : AndroidViewModel(application) {
    private val _state = MutableStateFlow(DiagnosticsUiState())
    val state: StateFlow<DiagnosticsUiState> = _state.asStateFlow()

    init {
        prepareAndCheck()
    }

    fun prepareAndCheck() {
        if (_state.value.busy) return
        val app = getApplication<Application>()
        val paths = RuntimePaths.from(app)
        viewModelScope.launch {
            _state.value = DiagnosticsUiState(busy = true)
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
                    error = if (passed) null else "PRoot 自检未通过",
                )
            }
        }
    }

    fun clearAndRetry() {
        if (_state.value.busy) return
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

    private fun deleteRecursively(file: File) {
        if (!file.exists()) return
        file.walkBottomUp().forEach { entry ->
            runCatching { entry.delete() }
        }
    }
}
