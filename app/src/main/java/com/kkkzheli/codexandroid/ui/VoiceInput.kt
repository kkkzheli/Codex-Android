// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.kkkzheli.codexandroid.app.L10n
import com.kkkzheli.codexandroid.voice.VoiceRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

@Stable
class VoiceInputState internal constructor() {
    var recording by mutableStateOf(false)
        internal set
    var transcribing by mutableStateOf(false)
        internal set
    var amplitude by mutableFloatStateOf(0f)
        internal set

    internal var onMic: () -> Unit = {}

    fun onMicClick() = onMic()
}

/**
 * Voice-to-text input that works without a system speech recognizer: records the microphone
 * (AudioRecord -> WAV) and transcribes it through the signed-in ChatGPT backend.
 *
 * State machine: idle -> recording -> (tap stop / 2 min cap) -> transcribing -> idle.
 * [VoiceInputState.recording] is always the single source of truth for the stop button, and
 * [VoiceInputState.transcribing] is cleared in a finally block so the composer can never get
 * stuck showing a stop/spinner icon.
 */
@Composable
fun rememberVoiceInput(
    onText: (String) -> Unit,
    transcribe: (suspend (ByteArray) -> String)?,
): VoiceInputState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember { VoiceInputState() }
    val recorder = remember { VoiceRecorder() }
    LaunchedEffect(recorder) {
        recorder.amplitude.collect { level -> state.amplitude = level }
    }
    val latestOnText by rememberUpdatedState(onText)
    val latestTranscribe by rememberUpdatedState(transcribe)
    val autoStop = remember { arrayOfNulls<Job>(1) }
    val toast: (String) -> Unit = { message -> Toast.makeText(context, message, Toast.LENGTH_SHORT).show() }

    val finishRecording: () -> Unit = {
        if (state.recording) {
            state.recording = false
            autoStop[0]?.cancel()
            autoStop[0] = null
            state.transcribing = true
            scope.launch {
                try {
                    val wav = withContext(Dispatchers.IO) { runCatching { recorder.stop() }.getOrDefault(ByteArray(0)) }
                    val transcriber = latestTranscribe
                    when {
                        wav.size < 44 + 3200 -> {
                            toast(L10n.t("录音太短，请再说一次", "錄音太短，請再說一次", "Recording too short, please try again"))
                        }

                        transcriber == null -> {
                            toast(L10n.t("语音转文字暂不可用", "語音轉文字暫不可用", "Voice transcription is unavailable"))
                        }

                        else -> {
                            val outcome = withTimeoutOrNull(TRANSCRIBE_TIMEOUT_MS) { runCatching { transcriber(wav) } }
                            if (outcome == null) {
                                toast(L10n.t("语音识别超时，请重试", "語音辨識逾時，請重試", "Voice recognition timed out, please try again"))
                            } else {
                                outcome
                                    .onSuccess { text ->
                                        if (text.isNotBlank()) {
                                            latestOnText(text)
                                        } else {
                                            toast(L10n.t("没有识别到语音内容", "沒有辨識到語音內容", "No speech was recognized"))
                                        }
                                    }
                                    .onFailure { error ->
                                        toast(L10n.t("语音识别失败：${error.message ?: error}", "語音辨識失敗：${error.message ?: error}", "Voice recognition failed: ${error.message ?: error}"))
                                    }
                            }
                        }
                    }
                } finally {
                    state.transcribing = false
                }
            }
        }
    }

    val beginRecording: () -> Unit = {
        if (!state.transcribing && !state.recording) {
            runCatching { recorder.start() }
                .onSuccess {
                    state.recording = true
                    autoStop[0]?.cancel()
                    autoStop[0] = scope.launch {
                        delay(MAX_RECORD_MS)
                        finishRecording()
                    }
                }
                .onFailure { error ->
                    toast(L10n.t("无法开始录音：${error.message ?: error}", "無法開始錄音：${error.message ?: error}", "Could not start recording: ${error.message ?: error}"))
                }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            beginRecording()
        } else {
            toast(L10n.t("需要麦克风权限才能使用语音输入", "需要麥克風權限才能使用語音輸入", "Microphone permission is required for voice input"))
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            autoStop[0]?.cancel()
            autoStop[0] = null
            recorder.cancel()
            state.recording = false
            state.transcribing = false
            state.amplitude = 0f
        }
    }

    state.onMic = mic@{
        when {
            state.transcribing -> return@mic
            state.recording -> finishRecording()
            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> beginRecording()
            else -> permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    return state
}

private const val MAX_RECORD_MS = 120_000L
private const val TRANSCRIBE_TIMEOUT_MS = 60_000L
