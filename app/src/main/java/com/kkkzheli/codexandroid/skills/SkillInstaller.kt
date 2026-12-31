// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.skills

import com.kkkzheli.codexandroid.protocol.SkillInfo
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

class SkillInstallException(message: String) : Exception(message)

/**
 * Installs Codex skills from a GitHub repository archive into the PRoot rootfs
 * (`/root/.codex/skills/<name>/SKILL.md`). A repository may contain one skill at its root or
 * many `.../SKILL.md` folders; a `/tree/<branch>/<path>` URL installs only that folder.
 */
object SkillInstaller {
    data class GithubRef(val owner: String, val repo: String, val branch: String?, val path: String?)

    private const val MAX_ENTRIES = 800
    private const val MAX_FILE_BYTES = 8 * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 32 * 1024 * 1024

    fun parseGithubRef(input: String): GithubRef? {
        var text = input.trim()
        if (text.isEmpty()) return null
        if (text.contains("://")) {
            val host = text.substringAfter("://").substringBefore('/').lowercase()
            if (host != "github.com" && host != "www.github.com") return null
            text = text.substringAfter("://").substringAfter('/', "")
        } else {
            text = text.removePrefix("github.com/")
        }
        text = text.trim('/').removeSuffix(".git")
        val parts = text.split('/').filter { it.isNotBlank() }
        if (parts.size < 2) return null
        val owner = parts[0]
        val repo = parts[1]
        if (!owner.matches(Regex("[A-Za-z0-9_.-]+")) || !repo.matches(Regex("[A-Za-z0-9_.-]+"))) return null
        if (parts.size >= 4 && (parts[2] == "tree" || parts[2] == "blob")) {
            val branch = parts[3]
            var pathParts = parts.drop(4)
            if (parts[2] == "blob" && pathParts.isNotEmpty()) pathParts = pathParts.dropLast(1)
            val path = pathParts.joinToString("/").trim('/').ifEmpty { null }
            return GithubRef(owner, repo, branch.ifBlank { null }, path)
        }
        return GithubRef(owner, repo, null, null)
    }

    /** Candidate branches in the order they should be tried when the URL did not pin one. */
    fun candidateBranches(ref: GithubRef): List<String> =
        ref.branch?.takeIf { it.isNotBlank() }?.let { listOf(it) } ?: listOf("main", "master")

    fun archiveUrl(ref: GithubRef, branch: String): String =
        "https://github.com/${ref.owner}/${ref.repo}/archive/refs/heads/$branch.zip"

    fun parseSkillName(markdown: String, fallback: String): String {
        val body = markdown.trimStart()
        if (body.startsWith("---")) {
            val end = body.indexOf("\n---", startIndex = 3)
            if (end > 0) {
                val front = body.substring(3, end)
                val match = Regex("(?m)^\\s*name\\s*:\\s*(.+?)\\s*$").find(front)
                val raw = match?.groupValues?.getOrNull(1)?.trim()?.trim('"', '\'')
                if (!raw.isNullOrBlank()) return sanitizeName(raw)
            }
        }
        return fallback
    }

    fun parseSkillDescription(markdown: String): String {
        val body = markdown.trimStart()
        if (!body.startsWith("---")) return ""
        val end = body.indexOf("\n---", startIndex = 3)
        if (end <= 0) return ""
        val front = body.substring(3, end)
        val match = Regex("(?m)^\\s*description\\s*:\\s*(.+?)\\s*$").find(front) ?: return ""
        return match.groupValues[1].trim().trim('"', '\'')
    }

    /** Lists skills already present inside the PRoot rootfs (`.codex/skills`, `.agents/skills`). */
    fun scanInstalled(rootfs: File): List<SkillInfo> {
        val dirs = listOf(
            File(rootfs, "root/.codex/skills"),
            File(rootfs, "root/.agents/skills"),
        )
        val result = mutableListOf<SkillInfo>()
        for (dir in dirs) {
            if (!dir.isDirectory) continue
            for (child in dir.listFiles()?.sortedBy { it.name }.orEmpty()) {
                if (!child.isDirectory) continue
                val skillFile = File(child, "SKILL.md")
                if (!skillFile.isFile) continue
                val md = runCatching { skillFile.readText() }.getOrNull() ?: continue
                val name = sanitizeName(parseSkillName(md, child.name))
                result += SkillInfo(
                    name = name,
                    description = parseSkillDescription(md),
                    scope = "user",
                    path = skillFile.absolutePath,
                    enabled = true,
                )
            }
        }
        return result.distinctBy { it.name }.sortedBy { it.name.lowercase() }
    }

    fun sanitizeName(raw: String): String {
        val cleaned = raw.trim().lowercase()
            .replace(Regex("[^a-z0-9._-]+"), "-")
            .replace(Regex("-+"), "-")
            .trim('-', '.', '_')
        return cleaned.ifEmpty { "skill" }
    }

    /**
     * Extracts skills from a GitHub zip archive into [skillsRoot]. Returns the installed skill
     * directory names. Throws [SkillInstallException] when no SKILL.md is found.
     */
    fun installZip(zip: InputStream, skillsRoot: File, ref: GithubRef): List<String> {
        val files = readArchive(zip)
        if (files.isEmpty()) throw SkillInstallException("压缩包为空")
        val skills = mutableListOf<String>()
        val filterPrefix = ref.path?.trim('/')?.takeIf { it.isNotEmpty() }?.let { "$it/" }
        if (filterPrefix != null) {
            val key = files.keys.firstOrNull { it == "${filterPrefix}SKILL.md" }
                ?: throw SkillInstallException("仓库中未找到 $filterPrefix" + "SKILL.md")
            skills += installOne(files, skillsRoot, key.removeSuffix("SKILL.md"))
            return skills.distinct()
        }
        val candidates = files.keys.filter { it == "SKILL.md" || it.endsWith("/SKILL.md") }
        if (candidates.isEmpty()) throw SkillInstallException("仓库中未找到 SKILL.md")
        val prefixes = if ("SKILL.md" in candidates) {
            listOf("")
        } else {
            candidates.map { it.removeSuffix("SKILL.md") }
        }
        for (prefix in prefixes) {
            skills += installOne(files, skillsRoot, prefix)
        }
        return skills.distinct()
    }

    private fun installOne(files: Map<String, ByteArray>, skillsRoot: File, prefix: String): String {
        val skillMd = files["${prefix}SKILL.md"]?.toString(Charsets.UTF_8)
            ?: throw SkillInstallException("缺少 SKILL.md")
        val folder = prefix.trimEnd('/').substringAfterLast('/').ifEmpty { "skill" }
        val name = sanitizeName(parseSkillName(skillMd, folder))
        val targetDir = File(skillsRoot, name)
        if (!targetDir.exists() && !targetDir.mkdirs()) throw SkillInstallException("无法创建技能目录：${targetDir.absolutePath}")
        for ((path, bytes) in files) {
            if (!path.startsWith(prefix)) continue
            val relative = path.removePrefix(prefix)
            if (relative.isEmpty() || relative.endsWith("/")) continue
            if (relative.split('/').any { it == ".." || it == "." }) continue
            val target = File(targetDir, relative)
            val canonical = target.canonicalFile
            if (!canonical.path.startsWith(targetDir.canonicalPath + File.separator)) continue
            canonical.parentFile?.mkdirs()
            canonical.writeBytes(bytes)
        }
        return name
    }

    /** Reads zip entries into memory, stripping the single top-level archive folder. */
    private fun readArchive(input: InputStream): Map<String, ByteArray> {
        val files = LinkedHashMap<String, ByteArray>()
        var total = 0
        var count = 0
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory) continue
                count++
                if (count > MAX_ENTRIES) throw SkillInstallException("压缩包文件数超过限制")
                val normalized = entry.name.replace('\\', '/').trimStart('/')
                if (normalized.isEmpty() || normalized.contains("..")) continue
                val stripped = normalized.substringAfter('/', "")
                if (stripped.isEmpty()) continue
                val bytes = readLimited(zip, MAX_FILE_BYTES)
                total += bytes.size
                if (total > MAX_TOTAL_BYTES) throw SkillInstallException("压缩包解压后体积过大")
                files[stripped] = bytes
            }
        }
        return files
    }

    private fun readLimited(input: InputStream, max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (out.size() + read > max) throw SkillInstallException("压缩包内单个文件过大")
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }
}
