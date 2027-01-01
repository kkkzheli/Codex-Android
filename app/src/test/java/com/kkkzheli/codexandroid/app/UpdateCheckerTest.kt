// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.app

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    @Test
    fun compareVersions_handles_numeric_and_prerelease() {
        assertEquals(1, UpdateChecker.compareVersions("0.3.0", "0.2.0"))
        assertEquals(0, UpdateChecker.compareVersions("v0.2.0", "0.2.0"))
        assertEquals(-1, UpdateChecker.compareVersions("0.2.0", "0.10.0"))
        assertEquals(1, UpdateChecker.compareVersions("1.0.0", "1.0.0-beta.1"))
        assertEquals(-1, UpdateChecker.compareVersions("0.2.0", "0.2.1"))
    }

    @Test
    fun github_release_newer_version_yields_update_with_apk_asset() {
        val raw = """
            {"tag_name":"v0.3.0","draft":false,"html_url":"https://github.com/kkkzheli/Codex-Android/releases/tag/v0.3.0",
             "body":"- 新功能 A\n- 修复 B",
             "assets":[{"name":"Codex-Android-0.3.0.apk","browser_download_url":"https://example.com/app.apk"}]}
        """.trimIndent()
        val update = UpdateChecker.parseGitHubRelease(raw, "0.2.0")!!
        assertEquals("0.3.0", update.version)
        assertEquals("- 新功能 A\n- 修复 B", update.notes)
        assertEquals("https://example.com/app.apk", update.downloadUrl)
        assertEquals("https://github.com/kkkzheli/Codex-Android/releases/tag/v0.3.0", update.htmlUrl)
    }

    @Test
    fun github_release_same_or_older_version_is_ignored() {
        val raw = """{"tag_name":"v0.2.0","body":"x","assets":[]}"""
        assertNull(UpdateChecker.parseGitHubRelease(raw, "0.2.0"))
        assertNull(UpdateChecker.parseGitHubRelease("""{"tag_name":"v0.1.0","body":"x"}""", "0.2.0"))
        assertNull(UpdateChecker.parseGitHubRelease("not json", "0.2.0"))
    }

    @Test
    fun github_release_without_apk_falls_back_to_release_page() {
        val raw = """{"tag_name":"v0.4.0","html_url":"https://github.com/kkkzheli/Codex-Android/releases/tag/v0.4.0","assets":[]}"""
        val update = UpdateChecker.parseGitHubRelease(raw, "0.2.0")!!
        assertEquals("https://github.com/kkkzheli/Codex-Android/releases/tag/v0.4.0", update.downloadUrl)
    }

    @Test
    fun github_release_prefers_standard_release_apk_over_debug_or_other_assets() {
        val raw = """
            {"tag_name":"v0.4.0","draft":false,"html_url":"https://github.com/kkkzheli/Codex-Android/releases/tag/v0.4.0",
             "assets":[
               {"name":"Codex-Android-0.4.0-debug.apk","browser_download_url":"https://github.com/kkkzheli/Codex-Android/releases/download/v0.4.0/Codex-Android-0.4.0-debug.apk"},
               {"name":"other.apk","browser_download_url":"https://github.com/kkkzheli/Codex-Android/releases/download/v0.4.0/other.apk"},
               {"name":"Codex-Android-0.4.0.apk","browser_download_url":"https://github.com/kkkzheli/Codex-Android/releases/download/v0.4.0/Codex-Android-0.4.0.apk"}
             ]}
        """.trimIndent()
        val update = UpdateChecker.parseGitHubRelease(raw, "0.3.0")!!
        assertEquals(
            "https://github.com/kkkzheli/Codex-Android/releases/download/v0.4.0/Codex-Android-0.4.0.apk",
            update.downloadUrl,
        )
        assertTrue(UpdateChecker.isApkDownloadUrl(update.downloadUrl))

        val noExact = """
            {"tag_name":"v0.4.1","assets":[
              {"name":"app-debug.apk","browser_download_url":"https://github.com/kkkzheli/Codex-Android/releases/download/v0.4.1/app-debug.apk"},
              {"name":"app-release.apk","browser_download_url":"https://github.com/kkkzheli/Codex-Android/releases/download/v0.4.1/app-release.apk"}
            ]}
        """.trimIndent()
        assertEquals(
            "https://github.com/kkkzheli/Codex-Android/releases/download/v0.4.1/app-release.apk",
            UpdateChecker.parseGitHubRelease(noExact, "0.3.0")!!.downloadUrl,
        )
        assertEquals(
            "https://github.com/kkkzheli/Codex-Android/releases/download/v0.4.0/Codex-Android-0.4.0.apk",
            UpdateChecker.standardApkUrl("v0.4.0"),
        )
    }

    @Test
    fun npm_registry_metadata_reports_newer_codex_engine() {
        assertEquals("0.181.0", UpdateChecker.parseCodexUpdate("""{"name":"@openai/codex","version":"0.181.0"}""", "0.180.0"))
        assertNull(UpdateChecker.parseCodexUpdate("""{"name":"@openai/codex","version":"0.180.0"}""", "0.180.0"))
        assertNull(UpdateChecker.parseCodexUpdate("""{"name":"@openai/codex","version":"0.179.9"}""", "0.180.0"))
        assertNull(UpdateChecker.parseCodexUpdate("garbage", "0.180.0"))
    }

    @Test
    fun latest_commit_json_is_parsed_with_message_time_and_fallback_url() {
        val raw = """
            {"sha":"abcdef1234567890","html_url":"https://github.com/kkkzheli/Codex-Android/commit/abcdef1234567890",
             "commit":{"message":"feat: add call logs\n\nbody",
               "author":{"date":"2026-12-30T10:20:30Z"},
               "committer":{"date":"2026-12-31T01:02:03Z"}}}
        """.trimIndent()
        val commit = UpdateChecker.parseLatestCommit(raw)!!
        assertEquals("abcdef1234567890", commit.sha)
        assertEquals("abcdef1", commit.shortSha)
        assertEquals("feat: add call logs\n\nbody", commit.message)
        assertEquals("feat: add call logs", commit.summary)
        assertEquals(Instant.parse("2026-12-31T01:02:03Z").toEpochMilli(), commit.dateMs)
        assertEquals("https://github.com/kkkzheli/Codex-Android/commit/abcdef1234567890", commit.htmlUrl)

        val noUrl = UpdateChecker.parseLatestCommit("""{"sha":"deadbeef","commit":{"message":"m","author":{"date":"2026-12-30T00:00:00Z"}}}""")!!
        assertEquals("https://github.com/kkkzheli/Codex-Android/commit/deadbeef", noUrl.htmlUrl)
        assertNull(UpdateChecker.parseLatestCommit("""{"commit":{"message":"m"}}"""))
        assertNull(UpdateChecker.parseLatestCommit("not json"))
    }

    @Test
    fun trusted_github_and_apk_url_checks_reject_non_https_and_foreign_hosts() {
        assertTrue(UpdateChecker.isTrustedGitHubUrl("https://github.com/kkkzheli/Codex-Android/releases/download/v0.3.0/app.apk"))
        assertTrue(UpdateChecker.isTrustedGitHubUrl("https://objects.githubusercontent.com/github-production-release-asset/x"))
        assertTrue(UpdateChecker.isTrustedGitHubUrl("https://api.github.com/repos/kkkzheli/Codex-Android/releases/latest"))
        assertFalse(UpdateChecker.isTrustedGitHubUrl("http://github.com/kkkzheli/Codex-Android/app.apk"))
        assertFalse(UpdateChecker.isTrustedGitHubUrl("https://github.com.evil.example/app.apk"))
        assertFalse(UpdateChecker.isTrustedGitHubUrl("https://evilgithubusercontent.com/app.apk"))
        assertFalse(UpdateChecker.isTrustedGitHubUrl("https://example.com/app.apk"))
        assertFalse(UpdateChecker.isTrustedGitHubUrl("javascript:alert(1)"))
        assertFalse(UpdateChecker.isTrustedGitHubUrl(null))

        assertTrue(UpdateChecker.isApkDownloadUrl("https://github.com/kkkzheli/Codex-Android/releases/download/v0.3.0/Codex-Android.apk?download=1"))
        assertFalse(UpdateChecker.isApkDownloadUrl("https://github.com/kkkzheli/Codex-Android/releases/tag/v0.3.0"))
        assertFalse(UpdateChecker.isApkDownloadUrl("https://example.com/app.apk"))
        assertFalse(UpdateChecker.isApkDownloadUrl(null))
    }

    @Test
    fun commits_atom_feed_parses_latest_push_without_github_api() {
        val raw = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <title>Recent Commits to Codex-Android:main</title>
              <entry>
                <id>tag:github.com,2008:Grit::Commit/75b577a9924efa7274dcabbb8b055b6adae07b15</id>
                <link type="text/html" rel="alternate" href="https://github.com/kkkzheli/Codex-Android/commit/75b577a9924efa7274dcabbb8b055b6adae07b15"/>
                <title>
                    feat: keep accessibility alive &amp; add loop/skills commands
                </title>
                <updated>2026-12-31T13:10:06Z</updated>
              </entry>
            </feed>
        """.trimIndent()
        val commit = UpdateChecker.parseLatestCommitAtom(raw)!!
        assertEquals("75b577a9924efa7274dcabbb8b055b6adae07b15", commit.sha)
        assertEquals("75b577a", commit.shortSha)
        assertEquals("feat: keep accessibility alive & add loop/skills commands", commit.message)
        assertEquals(Instant.parse("2026-12-31T13:10:06Z").toEpochMilli(), commit.dateMs)
        assertEquals("https://github.com/kkkzheli/Codex-Android/commit/75b577a9924efa7274dcabbb8b055b6adae07b15", commit.htmlUrl)
        assertNull(UpdateChecker.parseLatestCommitAtom("<feed></feed>"))
        assertNull(UpdateChecker.parseLatestCommitAtom("not xml"))
    }

    @Test
    fun commit_update_ignores_commits_already_included_in_build_even_after_upgrade() {
        assertFalse(UpdateChecker.shouldNotifyCommit("new", "old", buildTimeMs = 2_000L, commitDateMs = 1_500L))
        assertTrue(UpdateChecker.shouldNotifyCommit("new", "old", buildTimeMs = 1_000L, commitDateMs = 1_500L))
        assertFalse(UpdateChecker.shouldNotifyCommit("same", "same", buildTimeMs = 1_000L, commitDateMs = 1_500L))
        assertTrue(UpdateChecker.shouldNotifyCommit("new", null, buildTimeMs = 1_000L, commitDateMs = 1_500L))
        assertFalse(UpdateChecker.shouldNotifyCommit("new", null, buildTimeMs = 2_000L, commitDateMs = 1_500L))
        assertFalse(UpdateChecker.shouldNotifyCommit("new", null, buildTimeMs = null, commitDateMs = 1_500L))
        assertTrue(UpdateChecker.shouldNotifyCommit("new", "old", buildTimeMs = null, commitDateMs = 1_500L))
    }

    @Test
    fun releases_atom_feed_detects_newer_version_and_builds_apk_url() {
        val raw = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <id>tag:github.com,2008:Repository/1512048428/v0.2.7</id>
                <updated>2026-12-31T12:34:43Z</updated>
                <link rel="alternate" type="text/html" href="https://github.com/kkkzheli/Codex-Android/releases/tag/v0.2.7"/>
                <title>v0.2.7 — fixes</title>
                <content type="html">&lt;p&gt;Notes &amp;amp; fixes&lt;/p&gt;</content>
              </entry>
            </feed>
        """.trimIndent()
        val update = UpdateChecker.parseReleasesAtom(raw, "0.2.6")!!
        assertEquals("0.2.7", update.version)
        assertTrue(update.notes.contains("Notes"))
        assertEquals(
            "https://github.com/kkkzheli/Codex-Android/releases/download/v0.2.7/Codex-Android-0.2.7.apk",
            update.downloadUrl,
        )
        assertTrue(UpdateChecker.isApkDownloadUrl(update.downloadUrl))
        assertNull(UpdateChecker.parseReleasesAtom(raw, "0.2.7"))
        assertNull(UpdateChecker.parseReleasesAtom("<feed><entry><id>bad</id></entry></feed>", "0.2.6"))
    }
}
