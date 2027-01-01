// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.app

import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URI
import java.net.URL
import java.time.OffsetDateTime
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
    val htmlUrl: String? = null,
)

data class CommitUpdate(
    val sha: String,
    val message: String,
    val dateMs: Long,
    val htmlUrl: String,
) {
    val shortSha: String get() = sha.take(7)
    val summary: String get() = message.lineSequence().firstOrNull()?.trim().orEmpty().ifBlank { message.trim() }
}

data class UpdateCheckResult(
    val appUpdate: AppUpdate? = null,
    val latestCodexVersion: String? = null,
    val commitUpdate: CommitUpdate? = null,
    val latestCommitSha: String? = null,
)

/**
 * Talks to the real upstream services to find updates:
 *  - GitHub releases of kkkzheli/Codex-Android for the APK itself;
 *  - the latest push to main of kkkzheli/Codex-Android;
 *  - the npm registry metadata published by OpenAI for @openai/codex (the bundled engine).
 */
object UpdateChecker {
    const val CODEX_ENGINE_VERSION = "0.180.0"
    const val REPO = "kkkzheli/Codex-Android"
    private const val GITHUB_LATEST = "https://api.github.com/repos/$REPO/releases/latest"
    private const val GITHUB_LATEST_COMMIT = "https://api.github.com/repos/$REPO/commits/main"
    private const val GITHUB_RELEASES_ATOM = "https://github.com/$REPO/releases.atom"
    private const val GITHUB_COMMITS_ATOM = "https://github.com/$REPO/commits/main.atom"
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

    fun standardApkUrl(version: String): String {
        val tag = version.trim().removePrefix("v")
        return "https://github.com/$REPO/releases/download/v$tag/Codex-Android-$tag.apk"
    }

    private fun pickApkDownloadUrl(tag: String, assets: List<JsonObject>): String? {
        val named = assets.mapNotNull { asset ->
            val name = (asset["name"] as? JsonPrimitive)?.content?.trim().orEmpty()
            val url = (asset["browser_download_url"] as? JsonPrimitive)?.content?.trim().orEmpty()
            if (!name.endsWith(".apk", ignoreCase = true) || url.isBlank()) null else name to url
        }
        val preferred = named.firstOrNull { it.first.equals("Codex-Android-$tag.apk", ignoreCase = true) }
            ?: named.firstOrNull { !it.first.contains("debug", ignoreCase = true) }
            ?: named.firstOrNull()
        return preferred?.second
    }

    fun parseGitHubRelease(raw: String, currentVersion: String): AppUpdate? = runCatching {
        val root = json.parseToJsonElement(raw) as? JsonObject ?: return null
        val tag = (root["tag_name"] as? JsonPrimitive)?.content?.trim()?.removePrefix("v") ?: return null
        if ((root["draft"] as? JsonPrimitive)?.content == "true") return null
        if (compareVersions(tag, currentVersion) <= 0) return null
        val notes = (root["body"] as? JsonPrimitive)?.content.orEmpty()
        val assets = (root["assets"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        val html = (root["html_url"] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }
        val url = pickApkDownloadUrl(tag, assets) ?: html
        AppUpdate(tag, notes, url, html)
    }.getOrNull()

    fun parseLatestCommit(raw: String): CommitUpdate? = runCatching {
        val root = json.parseToJsonElement(raw) as? JsonObject ?: return null
        val sha = (root["sha"] as? JsonPrimitive)?.content?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val commit = root["commit"] as? JsonObject ?: return null
        val message = (commit["message"] as? JsonPrimitive)?.content?.trim().orEmpty()
        val author = commit["author"] as? JsonObject
        val committer = commit["committer"] as? JsonObject
        val dateText = ((committer?.get("date") ?: author?.get("date")) as? JsonPrimitive)?.content.orEmpty()
        val dateMs = runCatching { OffsetDateTime.parse(dateText).toInstant().toEpochMilli() }.getOrDefault(0L)
        val html = (root["html_url"] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }
            ?: "https://github.com/$REPO/commit/$sha"
        CommitUpdate(sha = sha, message = message, dateMs = dateMs, htmlUrl = html)
    }.getOrNull()

    fun parseCodexUpdate(raw: String, currentVersion: String = CODEX_ENGINE_VERSION): String? = runCatching {
        val root = json.parseToJsonElement(raw) as? JsonObject ?: return null
        val version = (root["version"] as? JsonPrimitive)?.content?.trim() ?: return null
        if (compareVersions(version, currentVersion) > 0) version else null
    }.getOrNull()

    private fun atomEntries(raw: String): List<String> =
        Regex("""<entry>(.*?)</entry>""", RegexOption.DOT_MATCHES_ALL).findAll(raw).map { it.groupValues[1] }.toList()

    private fun atomTag(entry: String, tag: String): String? =
        Regex("""<$tag(?:\s[^>]*)?>(.*?)</$tag>""", RegexOption.DOT_MATCHES_ALL)
            .find(entry)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }

    private fun atomLink(entry: String): String? =
        Regex("""<link[^>]*href="([^"]+)"""").find(entry)?.groupValues?.get(1)?.trim()

    private fun xmlUnescape(raw: String): String {
        var text = raw
        for (i in 0 until 2) {
            text = text.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
                .replace("&#39;", "'").replace("&apos;", "'").replace("&amp;", "&")
        }
        return text.replace(Regex("""&#(\d+);""")) { match ->
            match.groupValues[1].toIntOrNull()?.let { code -> code.toChar().toString() } ?: match.value
        }
    }

    private fun htmlToPlainText(raw: String): String = xmlUnescape(raw)
        .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("""</(p|li|h\d|div)>""", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("""<[^>]+>"""), "")
        .lines()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .joinToString("\n")
        .trim()

    private fun atomUpdatedMs(entry: String): Long =
        atomTag(entry, "updated")?.let { runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() } ?: 0L

    /** Fallback for rate-limited GitHub API: commits/main.atom needs no auth and has much looser limits. */
    fun parseLatestCommitAtom(raw: String): CommitUpdate? = runCatching {
        val first = atomEntries(raw).firstOrNull() ?: return null
        val id = atomTag(first, "id").orEmpty()
        val link = atomLink(first)?.takeIf { it.startsWith("https://github.com/") }
        val sha = Regex("""Commit/([0-9a-fA-F]{7,40})""").find(id)?.groupValues?.get(1)
            ?: Regex("""/commit/([0-9a-fA-F]{7,40})""").find(link.orEmpty())?.groupValues?.get(1)
            ?: return null
        val message = atomTag(first, "title")?.let { htmlToPlainText(it).replace(Regex("""\s+"""), " ").trim() }.orEmpty()
        CommitUpdate(
            sha = sha,
            message = message,
            dateMs = atomUpdatedMs(first),
            htmlUrl = link ?: "https://github.com/$REPO/commit/$sha",
        )
    }.getOrNull()

    /** Fallback for rate-limited GitHub API: releases.atom detects a new tag and builds the standard APK URL. */
    fun parseReleasesAtom(raw: String, currentVersion: String): AppUpdate? = runCatching {
        val first = atomEntries(raw).firstOrNull() ?: return null
        val link = atomLink(first)?.takeIf { it.startsWith("https://github.com/") }
        val id = atomTag(first, "id").orEmpty()
        val rawTag = id.substringAfterLast('/').ifBlank { link?.substringAfterLast('/').orEmpty() }
        val tag = rawTag.trim().removePrefix("v")
        if (!Regex("""\d+(\.\d+)+""").matches(tag)) return null
        if (compareVersions(tag, currentVersion) <= 0) return null
        val notes = atomTag(first, "content")?.let { htmlToPlainText(it) }.orEmpty().take(1600)
        val apkUrl = standardApkUrl(tag)
        AppUpdate(
            version = tag,
            notes = notes,
            downloadUrl = apkUrl,
            htmlUrl = link ?: "https://github.com/$REPO/releases/tag/v$tag",
        )
    }.getOrNull()

    /** Only GitHub-hosted HTTPS URLs are eligible for the in-app APK downloader. */
    fun isTrustedGitHubUrl(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        val uri = runCatching { URI(raw.trim()) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase().orEmpty()
        if (host == "github.com" || host == "www.github.com" || host == "api.github.com") return true
        return host == "githubusercontent.com" || host.endsWith(".githubusercontent.com")
    }

    fun isApkDownloadUrl(raw: String?): Boolean {
        if (!isTrustedGitHubUrl(raw)) return false
        val path = runCatching { URI(raw!!.trim()).path }.getOrNull()?.lowercase().orEmpty()
        return path.endsWith(".apk")
    }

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

    fun shouldNotifyCommit(
        latestSha: String,
        lastNotifiedSha: String?,
        buildTimeMs: Long?,
        commitDateMs: Long,
    ): Boolean {
        if (latestSha == lastNotifiedSha) return false
        if (buildTimeMs != null && buildTimeMs > 0L) return commitDateMs > buildTimeMs
        return lastNotifiedSha != null
    }

    suspend fun check(
        proxy: Proxy?,
        currentAppVersion: String,
        currentCodexVersion: String = CODEX_ENGINE_VERSION,
        lastNotifiedCommitSha: String? = null,
        buildTimeMs: Long? = null,
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val appUpdate = runCatching {
            val raw = get(GITHUB_LATEST, proxy, "application/vnd.github+json")
            val fromApi = raw?.let { parseGitHubRelease(it, currentAppVersion) }
            fromApi ?: run {
                if (raw != null) return@run null
                val atom = get(GITHUB_RELEASES_ATOM, proxy, "application/atom+xml")
                atom?.let { parseReleasesAtom(it, currentAppVersion) }
            }
        }.getOrNull()
        val commit = runCatching {
            val raw = get(GITHUB_LATEST_COMMIT, proxy, "application/vnd.github+json")
            val fromApi = raw?.let { parseLatestCommit(it) }
            fromApi ?: run {
                if (raw != null) return@run null
                val atom = get(GITHUB_COMMITS_ATOM, proxy, "application/atom+xml")
                atom?.let { parseLatestCommitAtom(it) }
            }
        }.getOrNull()
        val commitUpdate = commit?.takeIf { latest ->
            shouldNotifyCommit(latest.sha, lastNotifiedCommitSha, buildTimeMs, latest.dateMs)
        }
        val codexUpdate = runCatching {
            val raw = get(NPM_CODEX_LATEST, proxy, "application/json") ?: return@runCatching null
            parseCodexUpdate(raw, currentCodexVersion)
        }.getOrNull()
        UpdateCheckResult(
            appUpdate = appUpdate,
            latestCodexVersion = codexUpdate,
            commitUpdate = commitUpdate,
            latestCommitSha = commit?.sha,
        )
    }
}
