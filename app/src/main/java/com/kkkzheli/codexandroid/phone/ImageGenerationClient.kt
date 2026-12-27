// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.phone

import android.content.Context
import android.util.Base64
import com.kkkzheli.codexandroid.app.L10n
import com.kkkzheli.codexandroid.chatgpt.ChatGptAuth
import com.kkkzheli.codexandroid.chatgpt.ChatGptClient
import com.kkkzheli.codexandroid.runtime.RuntimePaths
import com.kkkzheli.codexandroid.runtime.SystemProxy
import java.io.File
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URI
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.json.JSONObject

/**
 * Calls the ChatGPT-hosted Codex image endpoint with the signed-in OAuth credentials so the
 * app can generate images with GPT Image 2.6 (`gpt-image-2.6-sunburst` / `-flare`), which the
 * bundled Codex 0.180 CLI's built-in tool does not expose (it hardcodes `gpt-image-2`).
 */
class ImageGenerationClient(
    private val context: Context,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val auth: ChatGptAuth = ChatGptAuth(File(RuntimePaths.from(context).rootfs, "root/.codex/auth.json")),
    private val proxy: () -> Proxy? = { systemProxy(context) },
) {
    fun generate(
        prompt: String,
        model: String? = null,
        size: String? = null,
        quality: String? = null,
        background: String? = null,
    ): JSONObject {
        val trimmedPrompt = prompt.trim()
        if (trimmedPrompt.isEmpty()) return error("prompt is empty")
        if (trimmedPrompt.length > MAX_PROMPT_CHARS) return error("prompt is too long (max $MAX_PROMPT_CHARS characters)")
        val codexResult = generateViaCodex(trimmedPrompt, model, size, quality, background)
        if (codexResult.optBoolean("ok")) {
            codexResult.remove("_status")
            return codexResult
        }
        val status = codexResult.optInt("_status", 0)
        codexResult.remove("_status")
        // Codex's image endpoint is gated to paid ChatGPT plans and returns 403 for Free accounts.
        // Fall back to ChatGPT's web Images 2.6 pipeline, which Free accounts can use.
        if (status == 403 || status == 404) {
            val web = generateViaWeb(trimmedPrompt)
            if (web.optBoolean("ok")) return web
            val codexError = codexResult.optString("error")
            val webError = web.optString("error")
            return error(L10n.t(
                "生图失败：$webError（Codex 通道：$codexError）",
                "生圖失敗：$webError（Codex 通道：$codexError）",
                "Image generation failed: $webError (Codex route: $codexError)",
            ))
        }
        return codexResult
    }

    private fun generateViaWeb(prompt: String): JSONObject {
        val creds = auth.read() ?: return error(
            L10n.t("未找到 ChatGPT 登录凭据，请先在 Codex 中登录", "找不到 ChatGPT 登入憑據，請先在 Codex 中登入", "ChatGPT credentials not found. Sign in to Codex first."),
        )
        return try {
            val bytes = kotlinx.coroutines.runBlocking {
                ChatGptClient(credentials = { auth.read() }, proxy = { proxy() }).generateImageViaWeb(prompt)
            }
            if (bytes.isEmpty()) return error(L10n.t("生成的图片为空", "生成的圖片為空", "Generated image is empty"))
            val saved = saveImage(bytes, "png", "ChatGPT Images 2.6 (web pipeline)") ?: return error(
                L10n.t("保存生成的图片失败", "儲存生成的圖片失敗", "Could not save the generated image"),
            )
            saved.put("image_base64", Base64.encodeToString(bytes, Base64.NO_WRAP))
            saved
        } catch (t: Throwable) {
            error(L10n.t(
                "ChatGPT 网页生图失败：${redact(t.message ?: t.toString(), creds.accessToken, creds.accountId)}",
                "ChatGPT 網頁生圖失敗：${redact(t.message ?: t.toString(), creds.accessToken, creds.accountId)}",
                "ChatGPT web image generation failed: ${redact(t.message ?: t.toString(), creds.accessToken, creds.accountId)}",
            ))
        }
    }

    private fun generateViaCodex(
        trimmedPrompt: String,
        model: String?,
        size: String?,
        quality: String?,
        background: String?,
    ): JSONObject {
        val creds = auth.read() ?: return error(
            L10n.t("未找到 ChatGPT 登录凭据，请先在 Codex 中登录", "找不到 ChatGPT 登入憑據，請先在 Codex 中登入", "ChatGPT credentials not found. Sign in to Codex first."),
        )
        val body = buildRequestBody(
            prompt = trimmedPrompt,
            model = normalizeModel(model),
            size = normalizeSize(size),
            quality = normalizeQuality(quality),
            background = normalizeBackground(background),
        ).toString()
        val connection = try {
            openConnection(creds, body)
        } catch (t: Throwable) {
            return error(L10n.t("生图请求创建失败：${t.message ?: t}", "生圖請求建立失敗：${t.message ?: t}", "Could not create image request: ${t.message ?: t}"))
        }
        return try {
            val status = connection.responseCode
            if (status >= 400) {
                val raw = runCatching { connection.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull().orEmpty()
                return error(redact(errorMessage(status, raw, creds.accessToken, creds.accountId), creds)).put("_status", status)
            }
            val raw = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val parsed = runCatching { JSONObject(raw) }.getOrNull() ?: return error(
                L10n.t("生图接口返回了无法解析的响应", "生圖介面回傳了無法解析的回應", "Image endpoint returned an unreadable response"),
            )
            val data = parsed.optJSONArray("data")
            val first = data?.optJSONObject(0) ?: return error(
                extractedError(parsed) ?: L10n.t("生图接口没有返回图片", "生圖介面沒有回傳圖片", "Image endpoint returned no image"),
            )
            val b64 = first.optString("b64_json").takeIf { it.isNotBlank() } ?: return error(
                L10n.t("生图接口响应缺少 b64_json", "生圖介面回應缺少 b64_json", "Image response is missing b64_json"),
            )
            val bytes = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
                ?: return error(L10n.t("图片解码失败", "圖片解碼失敗", "Could not decode the generated image"))
            if (bytes.isEmpty()) return error(L10n.t("生成的图片为空", "生成的圖片為空", "Generated image is empty"))
            saveImage(bytes, first.optString("output_format").ifBlank { "png" }, DEFAULT_MODEL)
                ?.also { saved ->
                    saved.put("image_base64", b64)
                    if (!saved.has("mime_type")) saved.put("mime_type", "image/png")
                }
                ?: error(L10n.t("保存生成的图片失败", "儲存生成的圖片失敗", "Could not save the generated image"))
        } catch (t: Throwable) {
            error(L10n.t("生图请求失败：${redact(t.message ?: t.toString(), creds)}", "生圖請求失敗：${redact(t.message ?: t.toString(), creds)}", "Image request failed: ${redact(t.message ?: t.toString(), creds)}"))
        } finally {
            runCatching { connection.disconnect() }
        }
    }

    private fun openConnection(creds: ChatGptAuth.Credentials, body: String): HttpURLConnection {
        val url = URL(baseUrl.trimEnd('/') + GENERATIONS_PATH)
        val connection = (if (proxy() != null) url.openConnection(proxy()) else url.openConnection()) as HttpURLConnection
        connection.requestMethod = "POST"
        connection.connectTimeout = 20_000
        connection.readTimeout = 180_000
        connection.instanceFollowRedirects = false
        connection.useCaches = false
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("Authorization", "Bearer ${creds.accessToken}")
        if (creds.accountId.isNotBlank()) connection.setRequestProperty("ChatGPT-Account-ID", creds.accountId)
        connection.setRequestProperty("originator", "codex_cli_rs")
        connection.setRequestProperty("User-Agent", "codex_android/0.180.0")
        connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        return connection
    }

    private fun saveImage(bytes: ByteArray, formatHint: String, modelLabel: String): JSONObject? = runCatching {
        val dir = File(RuntimePaths.from(context).rootfs, "root/workspace/generated").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).format(Date())
        val ext = when (formatHint.lowercase(Locale.US)) {
            "jpeg", "jpg" -> "jpg"
            "webp" -> "webp"
            "gif" -> "gif"
            else -> "png"
        }
        val mime = when (ext) {
            "jpg" -> "image/jpeg"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            else -> "image/png"
        }
        val file = File(dir, "image-$stamp.$ext")
        file.writeBytes(bytes)
        JSONObject()
            .put("ok", true)
            .put("path", "/root/workspace/generated/${file.name}")
            .put("relative_path", "generated/${file.name}")
            .put("mime_type", mime)
            .put("bytes", bytes.size)
            .put("model", modelLabel)
            .put("message", "Image generated with $modelLabel and saved to ${file.name}")
    }.getOrNull()

    private fun errorMessage(status: Int, raw: String, accessToken: String, accountId: String): String {
        val parsed = runCatching { JSONObject(raw) }.getOrNull()
        val detail = parsed?.let { extractedError(it) }
            ?: when (status) {
                401 -> L10n.t("ChatGPT 登录状态已失效，请重新登录", "ChatGPT 登入狀態已失效，請重新登入", "Your ChatGPT session has expired. Please sign in again.")
                403 -> L10n.t("ChatGPT 拒绝了生图请求（HTTP 403）", "ChatGPT 拒絕了生圖請求（HTTP 403）", "ChatGPT rejected the image request (HTTP 403)")
                429 -> L10n.t("生图请求过于频繁或额度不足，请稍后再试", "生圖請求過於頻繁或額度不足，請稍後再試", "Image request was rate-limited or out of quota. Try again later.")
                else -> L10n.t("生图请求失败（HTTP $status）", "生圖請求失敗（HTTP $status）", "Image request failed (HTTP $status)")
            }
        return redact(detail, accessToken, accountId)
    }

    private fun extractedError(parsed: JSONObject): String? {
        val error = parsed.optJSONObject("error")
        val detail = parsed.opt("detail")
        return when {
            error != null -> error.optString("message").ifBlank { error.optString("code").ifBlank { null } }
            detail is JSONObject -> detail.optString("message").ifBlank { detail.optString("code").ifBlank { null } }
            detail is String && detail.isNotBlank() -> detail
            parsed.optString("message").isNotBlank() -> parsed.optString("message")
            else -> null
        }
    }

    private fun error(message: String): JSONObject = JSONObject().put("ok", false).put("error", message)

    companion object {
        const val DEFAULT_BASE_URL = "https://chatgpt.com"
        const val GENERATIONS_PATH = "/backend-api/codex/images/generations"
        const val DEFAULT_MODEL = "gpt-image-2.6-sunburst"
        const val FLARE_MODEL = "gpt-image-2.6-flare"
        private const val MAX_PROMPT_CHARS = 32_000

        fun normalizeModel(raw: String?): String {
            val value = raw?.trim()?.lowercase(Locale.US).orEmpty()
            return when (value) {
                "", "gpt-image-2.6", "gpt-image-2-6", "2.6", "images-2.6", "sunburst", "gpt-image-2.6-sunburst" -> DEFAULT_MODEL
                "flare", "fast", "gpt-image-2.6-flare" -> FLARE_MODEL
                else -> value
            }
        }

        fun normalizeSize(raw: String?): String {
            val value = raw?.trim()?.lowercase(Locale.US).orEmpty()
            return value.ifEmpty { "auto" }
        }

        fun normalizeQuality(raw: String?): String {
            val value = raw?.trim()?.lowercase(Locale.US).orEmpty()
            return when (value) {
                "", "auto", "low", "medium", "high", "xhigh", "max" -> value.ifEmpty { "auto" }
                else -> "auto"
            }
        }

        fun normalizeBackground(raw: String?): String {
            val value = raw?.trim()?.lowercase(Locale.US).orEmpty()
            return if (value == "transparent") "transparent" else "opaque"
        }

        fun buildRequestBody(
            prompt: String,
            model: String,
            size: String,
            quality: String,
            background: String,
        ): JsonObject = buildJsonObject {
            put("prompt", prompt)
            put("model", model)
            put("size", size)
            put("quality", quality)
            put("background", background)
        }

        fun redact(text: String, creds: ChatGptAuth.Credentials): String = redact(text, creds.accessToken, creds.accountId)

        fun redact(text: String, accessToken: String, accountId: String): String {
            var out = text
            if (accessToken.isNotBlank()) out = out.replace(accessToken, "***")
            if (accountId.isNotBlank()) out = out.replace(accountId, "***")
            return out.take(1200)
        }

        private fun systemProxy(context: Context): Proxy? {
            val url = SystemProxy.detect(context) ?: return null
            return runCatching {
                val uri = URI(url)
                Proxy(Proxy.Type.HTTP, InetSocketAddress(uri.host, uri.port))
            }.getOrNull()
        }
    }
}
