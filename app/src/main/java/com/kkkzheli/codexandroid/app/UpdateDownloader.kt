// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.app

import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Downloads and validates a GitHub release APK in-app; never follows redirects off GitHub hosts. */
object UpdateDownloader {
    const val MIN_APK_BYTES = 5_000_000L
    private const val MAX_REDIRECTS = 8
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 45_000

    fun looksLikeApk(header: ByteArray): Boolean =
        header.size >= 4 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte() &&
            header[2] == 0x03.toByte() && header[3] == 0x04.toByte()

    /** Returns null when [file] looks like a complete APK, otherwise a stable error code. */
    fun validateApkFile(file: File): String? {
        if (!file.isFile) return "missing"
        if (file.length() < MIN_APK_BYTES) return "too_small"
        val header = ByteArray(4)
        val read = runCatching { file.inputStream().use { it.read(header) } }.getOrDefault(-1)
        if (read < 4 || !looksLikeApk(header)) return "not_apk"
        return null
    }

    private fun openFollowingRedirects(url: String, proxy: Proxy?): HttpURLConnection {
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

    suspend fun download(
        proxy: Proxy?,
        url: String,
        dest: File,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        if (!UpdateChecker.isApkDownloadUrl(url)) throw IllegalArgumentException("not_apk_url")
        dest.parentFile?.mkdirs()
        val temp = File(dest.parentFile, "${dest.name}.part")
        temp.delete()
        val connection = openFollowingRedirects(url, proxy)
        try {
            val total = connection.contentLengthLong.takeIf { it > 0 }
            if (total != null && total < MIN_APK_BYTES) throw IllegalStateException("too_small")
            var downloaded = 0L
            connection.inputStream.use { input ->
                FileOutputStream(temp).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var lastReported = 0L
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
        } catch (t: Throwable) {
            runCatching { temp.delete() }
            throw t
        } finally {
            connection.disconnect()
        }
        val error = validateApkFile(temp)
        if (error != null) {
            runCatching { temp.delete() }
            throw IllegalStateException(error)
        }
        dest.delete()
        if (!temp.renameTo(dest)) {
            runCatching { temp.copyTo(dest, overwrite = true); temp.delete() }
            if (!dest.isFile) throw IllegalStateException("rename_failed")
        }
        dest
    }
}
