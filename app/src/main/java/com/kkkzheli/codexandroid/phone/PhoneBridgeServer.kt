// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.phone

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Base64
import com.kkkzheli.codexandroid.dive.KzlDiveService
import com.kkkzheli.codexandroid.dive.KzlDiveState
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.runBlocking
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.json.JSONObject

/**
 * Loopback HTTP bridge that lets the Codex engine (inside PRoot, same network namespace)
 * control the phone: open URLs/apps, clipboard, share sheet, settings.
 * Bound to 127.0.0.1 only and guarded by a per-session bearer token.
 */
class PhoneBridgeServer(
    private val context: Context,
    private val imageCapability: () -> ImageCapability = { ImageCapability.evaluate("openai", null) },
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val imageClient by lazy { ImageGenerationClient(appContext) }
    private val workers = Executors.newCachedThreadPool { r -> Thread(r, "phone-bridge-worker").apply { isDaemon = true } }

    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var workerSocket: Socket? = null

    val token: String = ByteArray(24).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
    @Volatile var port: Int = 0
        private set

    @Synchronized
    fun ensureStarted(): PhoneBridgeServer {
        if (serverSocket?.isClosed == false) return this
        val socket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        port = socket.localPort
        serverSocket = socket
        Thread({ acceptLoop(socket) }, "phone-bridge-accept").apply { isDaemon = true }.start()
        return this
    }

    @Synchronized
    fun stop() {
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    private fun acceptLoop(server: ServerSocket) {
        while (!server.isClosed) {
            val client = try {
                server.accept()
            } catch (_: Throwable) {
                break
            }
            workers.execute { handleConnection(client) }
        }
    }

    private fun handleConnection(socket: Socket) {
        runCatching {
            socket.soTimeout = 15_000
            val input = BufferedInputStream(socket.getInputStream())
            val request = readRequest(input) ?: return@runCatching
            val path = request.path.substringBefore('?')
            val response = when {
                path == "/ping" -> JSONObject().put("ok", true).put("name", "android_phone")
                request.headers["x-phone-token"] != token -> JSONObject().put("ok", false).put("error", "unauthorized")
                path.startsWith("/tool/") -> dispatch(path.removePrefix("/tool/"), request.body)
                else -> JSONObject().put("ok", false).put("error", "not found: $path")
            }
            val status = if (response.optString("error") == "unauthorized") "401 Unauthorized" else "200 OK"
            writeResponse(socket.getOutputStream(), status, response.toString())
        }.onFailure { _ -> }
        runCatching { socket.close() }
    }

    private data class HttpRequest(val path: String, val headers: Map<String, String>, val body: String)

    private fun readRequest(input: InputStream): HttpRequest? {
        val headerBytes = ByteArrayOutputStream()
        var matched = 0
        val terminator = byteArrayOf(13, 10, 13, 10)
        while (headerBytes.size() < 16_384) {
            val b = input.read()
            if (b < 0) return null
            headerBytes.write(b)
            if (b.toByte() == terminator[matched]) {
                matched++
                if (matched == terminator.size) break
            } else {
                matched = if (b.toByte() == terminator[0]) 1 else 0
            }
        }
        val headerText = headerBytes.toString("UTF-8")
        val lines = headerText.split("\r\n")
        val requestLine = lines.firstOrNull()?.split(" ") ?: return null
        if (requestLine.size < 2) return null
        val headers = linkedMapOf<String, String>()
        lines.drop(1).forEach { line ->
            val idx = line.indexOf(':')
            if (idx > 0) headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
        }
        val length = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 65_536) ?: 0
        val body = if (length > 0) {
            val bytes = ByteArray(length)
            var read = 0
            while (read < length) {
                val n = input.read(bytes, read, length - read)
                if (n < 0) break
                read += n
            }
            String(bytes, 0, read, Charsets.UTF_8)
        } else {
            ""
        }
        return HttpRequest(requestLine[1], headers, body)
    }

    private fun writeResponse(output: OutputStream, status: String, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val head = buildString {
            append("HTTP/1.1 ").append(status).append("\r\n")
            append("Content-Type: application/json; charset=utf-8\r\n")
            append("Content-Length: ").append(bytes.size).append("\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(head.toByteArray(Charsets.US_ASCII))
        output.write(bytes)
        output.flush()
    }

    private fun dispatch(tool: String, body: String): JSONObject {
        val args = runCatching { if (body.isBlank()) JSONObject() else JSONObject(body) }.getOrElse { JSONObject() }
        return try {
            when (tool) {
                "open_url" -> openUrl(args.optString("url"))
                "search_web" -> searchWeb(args.optString("query"))
                "open_app" -> openApp(args.optString("query"))
                "list_apps" -> listApps()
                "go_home" -> goHome()
                "get_clipboard" -> getClipboard()
                "set_clipboard" -> setClipboard(args.optString("text"))
                "share_text" -> shareText(args.optString("text"))
                "open_settings" -> openSettings(args.optString("section"))
                "tap" -> tap(args.optDouble("x", -1.0).toFloat(), args.optDouble("y", -1.0).toFloat())
                "long_press" -> longPress(args.optDouble("x", -1.0).toFloat(), args.optDouble("y", -1.0).toFloat())
                "swipe" -> swipe(
                    args.optDouble("x1", -1.0).toFloat(),
                    args.optDouble("y1", -1.0).toFloat(),
                    args.optDouble("x2", -1.0).toFloat(),
                    args.optDouble("y2", -1.0).toFloat(),
                    args.optLong("duration_ms", 300L),
                )
                "type_text" -> typeText(args.optString("text"))
                "back" -> back()
                "recents" -> recents()
                "read_screen" -> readScreen(args.optInt("max_nodes", 160))
                "accessibility_status" -> accessibilityStatus()
                "open_accessibility_settings" -> openAccessibilitySettings()
                "image_capability" -> imageCapability().toJson()
                "generate_image" -> generateImage(args)
                "kzldive_request_start" -> kzldiveRequestStart(args)
                "kzldive_stop" -> kzldiveStop()
                "kzldive_status" -> kzldiveStatus()
                "kzldive_next_event" -> kzldiveNextEvent(args)
                "kzldive_get_frame" -> kzldiveGetFrame()
                else -> JSONObject().put("ok", false).put("error", "unknown tool: $tool")
            }
        } catch (t: Throwable) {
            JSONObject().put("ok", false).put("error", t.message ?: t.toString())
        }
    }

    private fun normalizeUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val withScheme = if (trimmed.contains("://")) trimmed else "https://$trimmed"
        val uri = runCatching { Uri.parse(withScheme) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return null
        if (uri.host.isNullOrBlank()) return null
        return withScheme
    }

    private fun openUrl(raw: String): JSONObject {
        val url = normalizeUrl(raw) ?: return JSONObject().put("ok", false).put("error", "invalid http(s) url: $raw")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val launched = startActivity(intent)
        return if (launched) {
            JSONObject().put("ok", true).put("opened_url", url).put("message", "Opened in the phone's default browser")
        } else {
            JSONObject().put("ok", false).put("error", "no browser available to open $url")
        }
    }

    private fun searchWeb(query: String): JSONObject {
        val q = query.trim()
        if (q.isEmpty()) return JSONObject().put("ok", false).put("error", "query is empty")
        val url = "https://www.bing.com/search?q=" + URLEncoder.encode(q, "UTF-8")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val launched = startActivity(intent)
        return if (launched) {
            JSONObject().put("ok", true).put("opened_url", url)
        } else {
            JSONObject().put("ok", false).put("error", "no browser available for web search")
        }
    }

    private data class AppEntry(val label: String, val pkg: String)

    private fun launcherApps(): List<AppEntry> {
        val pm = appContext.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = runCatching { pm.queryIntentActivities(intent, 0) }.getOrDefault(emptyList())
        return resolved.mapNotNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
            val label = runCatching { info.loadLabel(pm)?.toString()?.trim() }.getOrNull().orEmpty().ifBlank { pkg }
            AppEntry(label, pkg)
        }.distinctBy { it.pkg }.sortedBy { it.label.lowercase() }
    }

    private fun openApp(query: String): JSONObject {
        val q = query.trim()
        if (q.isEmpty()) return JSONObject().put("ok", false).put("error", "query is empty")
        val apps = launcherApps()
        val lower = q.lowercase()
        val pkgQuery = lower.removePrefix("com.").let { if (lower.startsWith("com.")) lower else it }
        val exact = apps.firstOrNull { it.pkg.lowercase() == lower || it.label.lowercase() == lower }
        val match = exact
            ?: apps.firstOrNull { it.pkg.lowercase() == pkgQuery }
            ?: apps.firstOrNull { it.label.lowercase().contains(lower) || it.pkg.lowercase().contains(lower) }
            ?: apps.firstOrNull { app ->
                val words = lower.split(' ', '-', '_').filter { it.isNotBlank() }
                words.isNotEmpty() && words.all { w -> app.label.lowercase().contains(w) || app.pkg.lowercase().contains(w) }
            }
        if (match == null) {
            val candidates = JSONArray()
            apps.filter { it.label.lowercase().startsWith(lower.take(1)) || it.pkg.lowercase().startsWith(lower.take(1)) }
                .take(10)
                .forEach { candidates.put(JSONObject().put("label", it.label).put("package", it.pkg)) }
            return JSONObject().put("ok", false).put("error", "no installed app matches \"$q\"").put("candidates", candidates)
        }
        val launchIntent = appContext.packageManager.getLaunchIntentForPackage(match.pkg)
            ?: return JSONObject().put("ok", false).put("error", "app ${match.label} (${match.pkg}) has no launch intent")
        val launched = startActivity(launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return if (launched) {
            JSONObject().put("ok", true).put("launched_app", match.label).put("package", match.pkg)
        } else {
            JSONObject().put("ok", false).put("error", "failed to launch ${match.label}")
        }
    }

    private fun listApps(): JSONObject {
        val array = JSONArray()
        launcherApps().take(300).forEach { array.put(JSONObject().put("label", it.label).put("package", it.pkg)) }
        return JSONObject().put("ok", true).put("apps", array)
    }

    private fun goHome(): JSONObject {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val launched = startActivity(intent)
        return JSONObject().put("ok", launched).also { if (!launched) it.put("error", "no home activity") }
    }

    private fun getClipboard(): JSONObject = onMain {
        val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return@onMain JSONObject().put("ok", false).put("error", "clipboard unavailable")
        val text = clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(appContext)?.toString().orEmpty()
        JSONObject().put("ok", true).put("text", text)
    }

    private fun setClipboard(text: String): JSONObject = onMain {
        val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return@onMain JSONObject().put("ok", false).put("error", "clipboard unavailable")
        clipboard.setPrimaryClip(ClipData.newPlainText("android_phone", text))
        JSONObject().put("ok", true).put("length", text.length)
    }

    private fun shareText(text: String): JSONObject {
        if (text.isBlank()) return JSONObject().put("ok", false).put("error", "text is empty")
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val launched = startActivity(chooser)
        return JSONObject().put("ok", launched).also { if (!launched) it.put("error", "no app can share text") }
    }

    private fun openSettings(section: String): JSONObject {
        val action = when (section.trim().lowercase()) {
            "wifi", "wi-fi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "apps", "applications" -> Settings.ACTION_APPLICATION_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound" -> Settings.ACTION_SOUND_SETTINGS
            "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        val launched = startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return JSONObject().put("ok", launched).put("section", section.ifBlank { "settings" })
    }

    private fun startActivity(intent: Intent): Boolean =
        runCatching { appContext.startActivity(intent) }.isSuccess

    // ---- accessibility / kzlphoneuse ----

    private fun accessibilityStatus(): JSONObject =
        JSONObject().put("ok", true).put("enabled", AccessibilityStatus.isEnabled(appContext)).put("bound", CodexAccessibilityService.instance != null)

    private fun openAccessibilitySettings(): JSONObject = onMain {
        val launched = AccessibilityStatus.openSettings(appContext)
        JSONObject()
            .put("ok", launched)
            .put("opened", launched)
            .put("message", "Opened the system accessibility settings for Codex. Ask the user to enable it, then call accessibility_status.")
    }

    private fun generateImage(args: JSONObject): JSONObject {
        val capability = imageCapability()
        if (!capability.supported) {
            return JSONObject()
                .put("ok", false)
                .put("error", capability.reason ?: "current model does not support image generation")
                .put("capability", capability.toJson())
        }
        return imageClient.generate(
            prompt = args.optString("prompt"),
            model = args.optString("model").ifBlank { null },
            size = args.optString("size").ifBlank { null },
            quality = args.optString("quality").ifBlank { null },
            background = args.optString("background").ifBlank { null },
        )
    }

    // ---- kzldive realtime listening ----

    private fun kzldiveStatus(): JSONObject {
        val frameAt = KzlDiveState.latestFrameAt
        val age = if (frameAt > 0L) System.currentTimeMillis() - frameAt else -1L
        return JSONObject()
            .put("ok", true)
            .put("active", KzlDiveState.active.value)
            .put("latest_frame_at", if (frameAt > 0L) frameAt else JSONObject.NULL)
            .put("latest_frame_age_ms", if (age >= 0L) age else JSONObject.NULL)
            .put("frame_path", KzlDiveState.latestFramePath ?: JSONObject.NULL)
            .put("event_count", KzlDiveState.eventCount())
            .put("last_error", KzlDiveState.lastError.value ?: JSONObject.NULL)
            .put("audio_active", KzlDiveState.audioActive)
            .put("accessibility_enabled", AccessibilityStatus.isEnabled(appContext))
    }

    private fun kzldiveRequestStart(args: JSONObject): JSONObject {
        if (KzlDiveState.active.value) return kzldiveStatus().put("started", true).put("already_active", true)
        KzlDiveState.clearError()
        val requested = KzlDiveState.requestConsent()
        if (!requested) {
            return JSONObject()
                .put("ok", false)
                .put("active", false)
                .put("needs_consent", true)
                .put("error", "无法显示屏幕录制授权弹窗，请先把 Codex 切到前台后再调用 kzldive.start_session")
        }
        val timeoutMs = args.optLong("timeout_ms", 25_000L).coerceIn(3_000L, 30_000L)
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (KzlDiveState.active.value) return kzldiveStatus().put("started", true)
            val error = KzlDiveState.lastError.value
            if (!error.isNullOrBlank()) {
                return JSONObject().put("ok", false).put("active", false).put("error", error)
            }
            runCatching { Thread.sleep(150) }
        }
        return JSONObject()
            .put("ok", true)
            .put("active", false)
            .put("needs_consent", true)
            .put("message", "已弹出屏幕录制授权，请在手机上点击允许/立即开始，然后调用 kzldive.status 或再次 start_session")
    }

    private fun kzldiveStop(): JSONObject {
        KzlDiveService.stop(appContext)
        return JSONObject().put("ok", true).put("stopping", true)
    }

    private fun kzldiveNextEvent(args: JSONObject): JSONObject {
        val afterId = args.optLong("after_id", 0L)
        val timeoutMs = args.optLong("timeout_ms", 20_000L).coerceIn(0L, 30_000L)
        val event = runBlocking { KzlDiveState.waitForEvent(afterId, timeoutMs) }
        val eventJson = event?.let {
            JSONObject()
                .put("id", it.id)
                .put("type", it.type)
                .put("text", it.text)
                .put("timestamp_ms", it.timestampMs)
                .put("frame_path", it.framePath ?: JSONObject.NULL)
        } ?: JSONObject.NULL
        return JSONObject()
            .put("ok", true)
            .put("active", KzlDiveState.active.value)
            .put("event", eventJson)
            .put("last_error", KzlDiveState.lastError.value ?: JSONObject.NULL)
    }

    private fun kzldiveGetFrame(): JSONObject {
        val path = KzlDiveState.latestFramePath
            ?: return JSONObject().put("ok", false).put("error", "还没有屏幕帧，请先调用 kzldive.start_session 并允许屏幕录制")
        val file = File(path)
        if (!file.isFile) return JSONObject().put("ok", false).put("error", "屏幕帧文件不存在：$path")
        val takenAt = KzlDiveState.latestFrameAt
        val result = JSONObject()
            .put("ok", true)
            .put("path", path)
            .put("taken_at", if (takenAt > 0L) takenAt else JSONObject.NULL)
            .put("age_ms", if (takenAt > 0L) System.currentTimeMillis() - takenAt else JSONObject.NULL)
            .put("mime_type", "image/jpeg")
        // Keep the MCP JSON line under Codex's 64 KiB stdio limit.
        val small = encodeSmallFrame(file, 480, 45) ?: encodeSmallFrame(file, 360, 38) ?: encodeSmallFrame(file, 260, 30)
        if (small != null && small.size <= 38_000) {
            result.put("image_base64", Base64.encodeToString(small, Base64.NO_WRAP))
            result.put("image_bytes", small.size)
        } else {
            result.put("note", "屏幕帧过大，未内嵌图片；可使用 kzlphoneuse.read_screen 或读取 path")
        }
        return result
    }

    private fun encodeSmallFrame(file: File, maxDim: Int, quality: Int): ByteArray? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var sample = 1
        while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) sample *= 2
        val decoded = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return@runCatching null
        val scale = minOf(1f, maxDim.toFloat() / maxOf(decoded.width, decoded.height))
        val scaled = if (scale < 1f) Bitmap.createScaledBitmap(
            decoded,
            (decoded.width * scale).toInt().coerceAtLeast(1),
            (decoded.height * scale).toInt().coerceAtLeast(1),
            true,
        ) else decoded
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        if (scaled !== decoded) scaled.recycle()
        decoded.recycle()
        out.toByteArray()
    }.getOrNull()

    private fun tap(x: Float, y: Float): JSONObject = gesture("tap") { it.tap(x, y) }

    private fun longPress(x: Float, y: Float): JSONObject = gesture("long_press") { it.longPress(x, y) }

    private fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long): JSONObject =
        gesture("swipe") { it.swipe(x1, y1, x2, y2, durationMs) }

    private fun typeText(text: String): JSONObject {
        if (text.isEmpty()) return JSONObject().put("ok", false).put("error", "text is empty")
        return gesture("type_text") { it.typeText(text) }
    }

    private fun back(): JSONObject = gesture("back") { it.back() }

    private fun recents(): JSONObject = gesture("recents") { it.recents() }

    private fun gesture(name: String, block: (CodexAccessibilityService) -> Boolean): JSONObject = onMain {
        val service = CodexAccessibilityService.instance
            ?: return@onMain JSONObject().put("ok", false)
                .put("error", "accessibility service not enabled; open Settings → Accessibility and enable Codex")
        val ok = runCatching { block(service) }.getOrDefault(false)
        JSONObject().put("ok", ok).put("action", name)
    }

    private fun readScreen(maxNodes: Int): JSONObject = onMain {
        val service = CodexAccessibilityService.instance
            ?: return@onMain JSONObject().put("ok", false)
                .put("error", "accessibility service not enabled; open Settings → Accessibility and enable Codex")
        val text = runCatching { service.readScreen(maxNodes) }.getOrDefault("")
        JSONObject().put("ok", text.isNotEmpty()).put("screen", text)
    }

    private fun onMain(block: () -> JSONObject): JSONObject {
        if (Looper.myLooper() == Looper.getMainLooper()) return block()
        var result: JSONObject? = null
        val latch = CountDownLatch(1)
        mainHandler.post {
            result = runCatching(block).getOrElse { JSONObject().put("ok", false).put("error", it.message ?: it.toString()) }
            latch.countDown()
        }
        latch.await(5, TimeUnit.SECONDS)
        return result ?: JSONObject().put("ok", false).put("error", "main thread timeout")
    }
}
