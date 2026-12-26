// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.app

import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

data class AppUpdate(
    val version: String,
    val notes: String,
    val downloadUrl: String?,
)

data class UpdateCheckResult(
    val appUpdate: AppUpdate? = null,
    val latestCodexVersion: String? = null,
)

/**
 * Talks to the real upstream services to find updates:
 *  - GitHub releases of kkkzheli/Codex-Android for the APK itself;
 *  - the npm registry metadata published by OpenAI for @openai/codex (the bundled engine).
 */
object UpdateChecker {
    const val CODEX_ENGINE_VERSION = "0.180.0"
    private const val GITHUB_LATEST = "https://api.github.com/repos/kkkzheli/Codex-Android/releases/latest"
    private const val NPM_CODEX_LATEST = "https://registry.npmjs.org/@openai/codex/latest"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Compares dotted versions numerically; non-numeric suffixes (e.g. -beta.1) sort lower. */
    fun compareVersions(a: String, b: String): Int {
        fun parts(v: String): List<Int> = v.trim().removePrefix("v").substringBefore('-').substringBefore('+')
            .split('.').map { it.toIntOrNull() ?: 0 }
        val pa = parts(a)
        val pb = parts(b)
        val n = maxOf(pa.size, pb.size)
        for (i in 0 until n) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return if (x > y) 1 else -1
        }
        val aPre = a.contains('-')
        val bPre = b.contains('-')
        return when {
            aPre == bPre -> 0
            aPre -> -1
            else -> 1
        }
    }

    fun parseGitHubRelease(raw: String, currentVersion: String): AppUpdate? = runCatching {
        val root = json.parseToJsonElement(raw) as? JsonObject ?: return null
        val tag = (root["tag_name"] as? JsonPrimitive)?.content?.trim()?.removePrefix("v") ?: return null
        if ((root["draft"] as? JsonPrimitive)?.content == "true") return null
        if (compareVersions(tag, currentVersion) <= 0) return null
        val notes = (root["body"] as? JsonPrimitive)?.content.orEmpty()
        val assets = (root["assets"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        val apk = assets.firstOrNull { ((it["name"] as? JsonPrimitive)?.content ?: "").endsWith(".apk") }
        val url = (apk?.get("browser_download_url") as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }
            ?: (root["html_url"] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }
        AppUpdate(tag, notes, url)
    }.getOrNull()

    fun parseCodexUpdate(raw: String, currentVersion: String = CODEX_ENGINE_VERSION): String? = runCatching {
        val root = json.parseToJsonElement(raw) as? JsonObject ?: return null
        val version = (root["version"] as? JsonPrimitive)?.content?.trim() ?: return null
        if (compareVersions(version, currentVersion) > 0) version else null
    }.getOrNull()

    private fun get(url: String, proxy: Proxy?, accept: String): String? {
        val target = URL(url)
        val connection = (if (proxy != null) target.openConnection(proxy) else target.openConnection()) as HttpURLConnection
        connection.connectTimeout = 8000
        connection.readTimeout = 8000
        connection.setRequestProperty("User-Agent", "Codex-Android-kkkzheli")
        connection.setRequestProperty("Accept", accept)
        return try {
            if (connection.responseCode in 200..299) {
                connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                null
            }
        } catch (t: Throwable) {
            null
        } finally {
            connection.disconnect()
        }
    }

    suspend fun check(
        proxy: Proxy?,
        currentAppVersion: String,
        currentCodexVersion: String = CODEX_ENGINE_VERSION,
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val appUpdate = runCatching {
            val raw = get(GITHUB_LATEST, proxy, "application/vnd.github+json") ?: return@runCatching null
            parseGitHubRelease(raw, currentAppVersion)
        }.getOrNull()
        val codexUpdate = runCatching {
            val raw = get(NPM_CODEX_LATEST, proxy, "application/json") ?: return@runCatching null
            parseCodexUpdate(raw, currentCodexVersion)
        }.getOrNull()
        UpdateCheckResult(appUpdate = appUpdate, latestCodexVersion = codexUpdate)
    }
}
