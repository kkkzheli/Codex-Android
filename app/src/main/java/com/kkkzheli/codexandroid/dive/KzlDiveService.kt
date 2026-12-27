// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.dive

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.ImageReader
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.kkkzheli.codexandroid.MainActivity
import com.kkkzheli.codexandroid.R
import com.kkkzheli.codexandroid.app.L10n
import com.kkkzheli.codexandroid.chatgpt.ChatGptAuth
import com.kkkzheli.codexandroid.chatgpt.ChatGptClient
import com.kkkzheli.codexandroid.runtime.RuntimePaths
import com.kkkzheli.codexandroid.runtime.SystemProxy
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * kzldive v2 foreground service: continuously captures downscaled screen frames via
 * MediaProjection and listens to the microphone with a simple energy VAD. Each detected
 * utterance is transcribed through the ChatGPT transcribe endpoint and appended to
 * [KzlDiveState] as a `voice` event; the kzldive MCP tools long-poll those events and read
 * the latest frame while kzlphoneuse performs taps/swipes/typing.
 */
class KzlDiveService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var overlay: KzlDiveOverlay? = null
    private var overlayCollector: Job? = null
    private val auth by lazy { ChatGptAuth(File(RuntimePaths.from(applicationContext).rootfs, "root/.codex/auth.json")) }
    private val diveDir by lazy { File(RuntimePaths.from(applicationContext).rootfs, "root/workspace/kzldive").apply { mkdirs() } }
    private val latestFrameFile by lazy { File(diveDir, "latest.jpg") }

    private var projection: MediaProjection? = null
    private var projectionCallback: MediaProjection.Callback? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var frameThread: HandlerThread? = null
    private var frameHandler: Handler? = null

    @Volatile
    private var recording = false
    private var audioThread: Thread? = null
    private var audioRecord: AudioRecord? = null
    private var lastFrameSavedAt = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
        val data = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_DATA) as? Intent
        }
        if (resultCode != Activity.RESULT_OK || data == null) {
            KzlDiveState.setError("未获得屏幕录制授权")
            stopSelf()
            return START_NOT_STICKY
        }
        if (!recording && projection == null) {
            runCatching { startSession(resultCode, data) }
                .onFailure { error ->
                    KzlDiveState.setError("kzldive 启动失败：${error.message ?: error}")
                    stopSelf()
                }
        }
        return START_NOT_STICKY
    }

    private fun startSession(resultCode: Int, data: Intent) {
        KzlDiveState.resetSession()
        KzlDiveState.setActive(false)
        val manager = getSystemService(MediaProjectionManager::class.java)
            ?: error("MediaProjectionManager unavailable")
        val mediaProjection = manager.getMediaProjection(resultCode, data) ?: error("屏幕录制授权无效")
        projection = mediaProjection

        val thread = HandlerThread("kkkzheli-kzldive-frames").apply { start() }
        frameThread = thread
        val handler = Handler(thread.looper)
        frameHandler = handler
        val callback = object : MediaProjection.Callback() {
            override fun onStop() {
                stopSelf()
            }
        }
        projectionCallback = callback
        mediaProjection.registerCallback(callback, handler)

        val metrics = DisplayMetrics()
        val windowManager = getSystemService(WindowManager::class.java)
        @Suppress("DEPRECATION")
        windowManager?.defaultDisplay?.getRealMetrics(metrics)
        val realW = if (metrics.widthPixels > 0) metrics.widthPixels else resources.displayMetrics.widthPixels
        val realH = if (metrics.heightPixels > 0) metrics.heightPixels else resources.displayMetrics.heightPixels
        val density = if (metrics.densityDpi > 0) metrics.densityDpi else resources.displayMetrics.densityDpi
        val scale = min(1f, MAX_FRAME_DIMENSION / max(realW, realH).toFloat())
        val width = max(2, (realW * scale).toInt() and 0xFFFFFFFE.toInt())
        val height = max(2, (realH * scale).toInt() and 0xFFFFFFFE.toInt())

        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)
        imageReader = reader
        reader.setOnImageAvailableListener({ r -> captureFrame(r) }, handler)
        virtualDisplay = mediaProjection.createVirtualDisplay(
            "kkkzheli-kzldive",
            width,
            height,
            density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            handler,
        )
        recording = true
        KzlDiveState.setActive(true)
        startAudioLoop()
        startOverlay()
    }

    private fun startOverlay() {
        if (overlay == null) overlay = KzlDiveOverlay(applicationContext)
        mainHandler.post { overlay?.show() }
        overlayCollector?.cancel()
        overlayCollector = scope.launch {
            combine(KzlDiveState.active, KzlDiveState.workSummary, KzlDiveState.workActive) { active, summary, working ->
                Triple(active, summary, working)
            }.collect { (active, summary, working) ->
                mainHandler.post {
                    val bubble = overlay ?: return@post
                    if (!active) {
                        bubble.hide()
                        return@post
                    }
                    bubble.show()
                    val text = when {
                        summary.isNotBlank() -> summary
                        else -> kzlDiveListeningText()
                    }
                    bubble.update(text, working)
                }
            }
        }
    }

    private fun captureFrame(reader: ImageReader) {
        val image = runCatching { reader.acquireLatestImage() }.getOrNull() ?: return
        try {
            val now = System.currentTimeMillis()
            if (now - lastFrameSavedAt < FRAME_INTERVAL_MS) return
            lastFrameSavedAt = now
            val plane = image.planes[0]
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * image.width
            val paddedWidth = image.width + rowPadding / pixelStride
            var bitmap = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
            buffer.rewind()
            bitmap.copyPixelsFromBuffer(buffer)
            if (rowPadding != 0) {
                val cropped = Bitmap.createBitmap(bitmap, 0, 0, image.width, image.height)
                bitmap.recycle()
                bitmap = cropped
            }
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 72, out)
            bitmap.recycle()
            val bytes = out.toByteArray()
            val tmp = File(diveDir, "latest.tmp")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(latestFrameFile)) {
                latestFrameFile.writeBytes(bytes)
                tmp.delete()
            }
            KzlDiveState.updateFrame(latestFrameFile.absolutePath, now)
        } catch (_: Throwable) {
        } finally {
            runCatching { image.close() }
        }
    }

    private fun startAudioLoop() {
        if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            KzlDiveState.setError("缺少麦克风权限，无法实时监听语音")
            return
        }
        if (audioThread?.isAlive == true) return
        audioThread = Thread({ audioLoop() }, "kkkzheli-kzldive-mic").apply {
            isDaemon = true
            start()
        }
    }

    private fun audioLoop() {
        val minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuffer <= 0) {
            KzlDiveState.setError("AudioRecord 不可用")
            return
        }
        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                max(minBuffer * 2, CHUNK_SAMPLES * 8),
            )
        } catch (t: Throwable) {
            KzlDiveState.setError("无法打开麦克风：${t.message ?: t}")
            return
        }
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { recorder.release() }
            KzlDiveState.setError("麦克风初始化失败")
            return
        }
        audioRecord = recorder
        runCatching { recorder.startRecording() }.onFailure {
            KzlDiveState.setError("麦克风启动失败：${it.message ?: it}")
            runCatching { recorder.release() }
            audioRecord = null
            return
        }
        KzlDiveState.audioActive = true
        val chunk = ShortArray(CHUNK_SAMPLES)
        val pcm = ByteArrayOutputStream()
        var inSpeech = false
        var silenceFrames = 0
        var speechSamples = 0
        var noiseFloor = 300.0
        try {
            while (recording) {
                val read = try {
                    recorder.read(chunk, 0, chunk.size)
                } catch (_: Throwable) {
                    break
                }
                if (read <= 0) continue
                var sum = 0.0
                for (i in 0 until read) {
                    val sample = chunk[i].toInt()
                    sum += sample.toDouble() * sample
                }
                val rms = sqrt(sum / read)
                val threshold = max(MIN_SPEECH_RMS, noiseFloor * 2.8)
                if (!inSpeech) {
                    if (rms < threshold) noiseFloor = noiseFloor * 0.98 + rms * 0.02
                    if (rms > threshold) {
                        inSpeech = true
                        silenceFrames = 0
                        speechSamples = 0
                        pcm.reset()
                        pcm.write(pcmBytes(chunk, read))
                        speechSamples += read
                    }
                } else {
                    pcm.write(pcmBytes(chunk, read))
                    speechSamples += read
                    if (rms < threshold * 0.55) silenceFrames++ else silenceFrames = 0
                    if (speechSamples >= MAX_SPEECH_SAMPLES || (silenceFrames >= SILENCE_FRAMES_TO_END && speechSamples >= MIN_SPEECH_SAMPLES)) {
                        val wav = wav(pcm.toByteArray())
                        pcm.reset()
                        inSpeech = false
                        silenceFrames = 0
                        speechSamples = 0
                        transcribeAsync(wav)
                    } else if (silenceFrames > SILENCE_FRAMES_TO_CANCEL) {
                        pcm.reset()
                        inSpeech = false
                        silenceFrames = 0
                        speechSamples = 0
                    }
                }
            }
        } finally {
            KzlDiveState.audioActive = false
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
            audioRecord = null
        }
    }

    private fun pcmBytes(samples: ShortArray, count: Int): ByteArray {
        val out = ByteArray(count * 2)
        var j = 0
        for (i in 0 until count) {
            val s = samples[i].toInt()
            out[j++] = (s and 0xFF).toByte()
            out[j++] = ((s shr 8) and 0xFF).toByte()
        }
        return out
    }

    private fun transcribeAsync(wav: ByteArray) {
        scope.launch {
            val client = ChatGptClient(credentials = { auth.read() }, proxy = { proxy() }, language = "zh-CN")
            val outcome = withTimeoutOrNull(60_000L) {
                try {
                    Result.success(client.transcribe(wav))
                } catch (c: CancellationException) {
                    throw c
                } catch (t: Throwable) {
                    Result.failure(t)
                }
            }
            when {
                outcome == null -> KzlDiveState.addEvent("voice_error", "语音转写超时，请再说一次")
                outcome.isSuccess -> {
                    val text = outcome.getOrNull().orEmpty().trim()
                    if (text.isNotEmpty()) KzlDiveState.addEvent("voice", text)
                }
                else -> {
                    val error = outcome.exceptionOrNull()
                    KzlDiveState.addEvent("voice_error", "语音转写失败：${error?.message ?: error}")
                }
            }
        }
    }

    private fun proxy(): Proxy? {
        val url = SystemProxy.detect(applicationContext) ?: return null
        return runCatching {
            val uri = URI(url)
            Proxy(Proxy.Type.HTTP, InetSocketAddress(uri.host, uri.port))
        }.getOrNull()
    }

    private fun wav(pcmData: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(44 + pcmData.size)
        fun le32(v: Int) {
            out.write(v and 0xFF); out.write((v shr 8) and 0xFF); out.write((v shr 16) and 0xFF); out.write((v shr 24) and 0xFF)
        }
        fun le16(v: Int) {
            out.write(v and 0xFF); out.write((v shr 8) and 0xFF)
        }
        fun ascii(s: String) = out.write(s.toByteArray(Charsets.US_ASCII))
        ascii("RIFF"); le32(36 + pcmData.size); ascii("WAVE"); ascii("fmt "); le32(16); le16(1); le16(1)
        le32(SAMPLE_RATE); le32(SAMPLE_RATE * 2); le16(2); le16(16); ascii("data"); le32(pcmData.size)
        out.write(pcmData)
        return out.toByteArray()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "kzldive 实时监听", NotificationManager.IMPORTANCE_LOW).apply {
                        description = "持续监听麦克风与屏幕，用于实时语音操控手机"
                        setShowBadge(false)
                    },
                )
            }
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val openPending = PendingIntent.getActivity(this, 0, openIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stopIntent = Intent(this, KzlDiveService::class.java).setAction(ACTION_STOP)
        val stopPending = PendingIntent.getService(this, 1, stopIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_codex_monochrome)
            .setContentTitle("kzldive 实时监听中")
            .setContentText("持续监听麦克风与屏幕，可随时停止")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openPending)
            .addAction(0, "停止", stopPending)
            .build()
    }

    override fun onDestroy() {
        recording = false
        KzlDiveState.audioActive = false
        KzlDiveState.setActive(false)
        KzlDiveState.resetWork()
        overlayCollector?.cancel()
        overlayCollector = null
        val bubble = overlay
        overlay = null
        mainHandler.post {
            if (bubble != null) {
                bubble.show()
                bubble.update(L10n.t("✓ 当前任务已完成", "✓ 目前任務已完成", "✓ Current task completed"), false)
                mainHandler.postDelayed({ bubble.hide() }, 4000L)
            }
        }
        runCatching { scope.cancel() }
        runCatching { audioRecord?.stop() }
        runCatching { audioThread?.join(600) }
        runCatching { imageReader?.setOnImageAvailableListener(null, null) }
        runCatching { virtualDisplay?.release() }
        runCatching { imageReader?.close() }
        runCatching { projectionCallback?.let { projection?.unregisterCallback(it) } }
        runCatching { projection?.stop() }
        projectionCallback = null
        projection = null
        virtualDisplay = null
        imageReader = null
        frameThread?.quitSafely()
        frameThread = null
        frameHandler = null
        stopForeground(true)
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.kkkzheli.codexandroid.action.KZLDIVE_STOP"
        private const val EXTRA_RESULT_CODE = "result_code"
        private const val EXTRA_DATA = "data"
        private const val CHANNEL_ID = "kzldive"
        private const val NOTIFICATION_ID = 4201

        private const val MAX_FRAME_DIMENSION = 720f
        private const val FRAME_INTERVAL_MS = 400L

        private const val SAMPLE_RATE = 16_000
        private const val CHUNK_SAMPLES = 320
        private const val MIN_SPEECH_RMS = 420.0
        private const val SILENCE_FRAMES_TO_END = 35
        private const val SILENCE_FRAMES_TO_CANCEL = 150
        private const val MIN_SPEECH_SAMPLES = SAMPLE_RATE / 4
        private const val MAX_SPEECH_SAMPLES = SAMPLE_RATE * 15

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, KzlDiveService::class.java)
                .putExtra(EXTRA_RESULT_CODE, resultCode)
                .putExtra(EXTRA_DATA, data)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, KzlDiveService::class.java).setAction(ACTION_STOP)
            runCatching { context.startService(intent) }
                .onFailure { runCatching { context.stopService(Intent(context, KzlDiveService::class.java)) } }
        }
    }
}
