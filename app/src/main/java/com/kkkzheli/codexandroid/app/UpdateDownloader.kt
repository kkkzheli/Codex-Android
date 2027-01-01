// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.app

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal data class ContentRange(val start: Long, val end: Long, val total: Long?)

internal class DownloadHttpException(val code: Int) : IllegalStateException("http_$code")

/** A single HTTP response exposed to the resumable download core. */
internal class DownloadResponse(
    val code: Int,
    val contentLength: Long,
    val contentRange: String?,
    val input: InputStream,
    val close: () -> Unit,
)

/** Downloads and validates a GitHub release APK in-app; never follows redirects off GitHub hosts. */
object UpdateDownloader {
    const val MIN_APK_BYTES = 5_000_000L
    private const val MAX_REDIRECTS = 8
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 45_000
    private const val MAX_DOWNLOAD_ATTEMPTS = 3
    private const val RETRY_DELAY_MS = 600L
    private val CONTENT_RANGE_REGEX = Regex("""^bytes\s+(\d+)-(\d+)/(\d+|\*)$""", RegexOption.IGNORE_CASE)
    private val NON_RETRYABLE = setOf(
        "too_small",
        "not_apk",
        "not_apk_url",
        "untrusted_url",
        "too_many_redirects",
        "redirect_without_location",
        "rename_failed",
    )

    fun looksLikeApk(header: ByteArray): Boolean =
        header.size >= 4 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte() &&
            header[2] == 0x03.toByte() && header[3] == 0x04.toByte()

    /** Returns null when [file] looks like a complete APK, otherwise a stable error code. */
    fun validateApkFile(file: File): String? = validateApkFile(file, MIN_APK_BYTES)

    internal fun validateApkFile(file: File, minBytes: Long): String? {
        if (!file.isFile) return "missing"
        if (file.length() < minBytes) return "too_small"
        val header = ByteArray(4)
        val read = runCatching { file.inputStream().use { it.read(header) } }.getOrDefault(-1)
        if (read < 4 || !looksLikeApk(header)) return "not_apk"
        return null
    }

    internal fun parseContentRange(header: String?): ContentRange? {
        val match = CONTENT_RANGE_REGEX.matchEntire(header?.trim().orEmpty()) ?: return null
        val start = match.groupValues[1].toLongOrNull() ?: return null
        val end = match.groupValues[2].toLongOrNull() ?: return null
        if (start > end) return null
        val total = match.groupValues[3].takeUnless { it == "*" }?.toLongOrNull()
        if (total != null && end >= total) return null
        return ContentRange(start, end, total)
    }

    internal fun isRetryableDownloadFailure(t: Throwable): Boolean {
        if (t is DownloadHttpException) return t.code == 408 || t.code == 429 || t.code in 500..599
        val message = t.message.orEmpty()
        if (message in NON_RETRYABLE) return false
        val httpCode = message.removePrefix("http_").takeIf { message.startsWith("http_") }?.toIntOrNull()
        if (httpCode != null) return httpCode == 408 || httpCode == 429 || httpCode in 500..599
        if (message == "http_416") return true
        return true
    }

    private fun openFollowingRedirects(url: String, proxy: Proxy?, rangeFrom: Long?): HttpURLConnection {
        var current = url.trim()
        repeat(MAX_REDIRECTS + 1) { hop ->
            if (!UpdateChecker.isTrustedGitHubUrl(current)) throw IllegalStateException("untrusted_url")
            val target = URL(current)
            val connection = (if (proxy != null) target.openConnection(proxy) else target.openConnection()) as HttpURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.setRequestProperty("User-Agent", "Codex-Android-kkzheli")
            connection.setRequestProperty("Accept", "application/octet-stream")
            connection.setRequestProperty("Accept-Encoding", "identity")
            if (rangeFrom != null && rangeFrom > 0) {
                connection.setRequestProperty("Range", "bytes=$rangeFrom-")
            }
            val code = connection.responseCode
            if (code in 300..399) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                if (location.isNullOrBlank()) throw IllegalStateException("redirect_without_location")
                current = URL(target, location).toString()
                return@repeat
            }
            if (code !in 200..299) {
                connection.disconnect()
                throw IllegalStateException("http_$code")
            }
            return connection
        }
        throw IllegalStateException("too_many_redirects")
    }

    private fun moveIntoPlace(temp: File, dest: File) {
        dest.delete()
        if (!temp.renameTo(dest)) {
            runCatching { temp.copyTo(dest, overwrite = true); temp.delete() }
            if (!dest.isFile) throw IllegalStateException("rename_failed")
        }
    }

    /**
     * Downloads into `dest` while keeping `dest.part` across transient failures and sending HTTP
     * Range requests to continue from the bytes already stored.
     */
    internal suspend fun downloadResumable(
        dest: File,
        minBytes: Long = MIN_APK_BYTES,
        maxAttempts: Int = MAX_DOWNLOAD_ATTEMPTS,
        retryDelayMs: Long = RETRY_DELAY_MS,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
        open: (rangeFrom: Long?) -> DownloadResponse,
    ): File {
        dest.parentFile?.mkdirs()
        val temp = File(dest.parentFile, "${dest.name}.part")
        if (temp.isFile && temp.length() > 0) {
            val header = ByteArray(4)
            val read = runCatching { temp.inputStream().use { it.read(header) } }.getOrDefault(-1)
            if (read < 4 || !looksLikeApk(header)) temp.delete()
        }
        var lastFailure: Throwable? = null
        val attempts = maxAttempts.coerceAtLeast(1)
        for (attempt in 1..attempts) {
            coroutineContext.ensureActive()
            val existing = if (temp.isFile) temp.length() else 0L
            try {
                val response = open(existing.takeIf { it > 0 })
                try {
                    val code = response.code
                    if (code != 200 && code != 206) throw DownloadHttpException(code)
                    val append = code == 206 && existing > 0
                    val range = if (append) {
                        parseContentRange(response.contentRange) ?: throw IllegalStateException("range_mismatch")
                    } else {
                        null
                    }
                    if (append && range!!.start != existing) throw IllegalStateException("range_mismatch")
                    val total = when {
                        append -> range?.total ?: response.contentLength.takeIf { it > 0 }?.plus(existing)
                        else -> response.contentLength.takeIf { it > 0 }
                    }
                    if (total != null && total < minBytes) throw IllegalStateException("too_small")
                    if (append && total != null && total < existing) throw IllegalStateException("range_mismatch")
                    var downloaded = if (append) existing else 0L
                    var lastReported = downloaded
                    if (append) onProgress(downloaded, total)
                    response.input.use { input ->
                        FileOutputStream(temp, append).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                coroutineContext.ensureActive()
                                val count = input.read(buffer)
                                if (count < 0) break
                                output.write(buffer, 0, count)
                                downloaded += count
                                if (downloaded - lastReported >= 1024 * 1024 || downloaded == total) {
                                    lastReported = downloaded
                                    onProgress(downloaded, total)
                                }
                            }
                            output.flush()
                            onProgress(downloaded, total ?: downloaded)
                        }
                    }
                    if (total != null && downloaded < total) throw IllegalStateException("incomplete")
                } finally {
                    runCatching { response.close() }
                }
                val error = validateApkFile(temp, minBytes)
                if (error != null) {
                    runCatching { temp.delete() }
                    throw IllegalStateException(error)
                }
                moveIntoPlace(temp, dest)
                return dest
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (t: Throwable) {
                lastFailure = t
                val message = t.message.orEmpty()
                if (message == "http_416") {
                    if (validateApkFile(temp, minBytes) == null) {
                        moveIntoPlace(temp, dest)
                        return dest
                    }
                    runCatching { temp.delete() }
                } else if (message == "range_mismatch") {
                    runCatching { temp.delete() }
                }
                if (!isRetryableDownloadFailure(t)) throw t
                if (attempt < attempts && retryDelayMs > 0L) delay(retryDelayMs * attempt)
            }
        }
        throw lastFailure ?: IllegalStateException("download_failed")
    }

    suspend fun download(
        proxy: Proxy?,
        url: String,
        dest: File,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        if (!UpdateChecker.isApkDownloadUrl(url)) throw IllegalArgumentException("not_apk_url")
        downloadResumable(
            dest = dest,
            onProgress = onProgress,
            open = { rangeFrom ->
                val connection = openFollowingRedirects(url, proxy, rangeFrom)
                DownloadResponse(
                    code = connection.responseCode,
                    contentLength = connection.contentLengthLong,
                    contentRange = connection.getHeaderField("Content-Range"),
                    input = connection.inputStream,
                    close = { connection.disconnect() },
                )
            },
        )
    }
}
