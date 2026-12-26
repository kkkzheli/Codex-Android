// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
             "assets":[{"name":"Codex-Android-0.3.0-release.apk","browser_download_url":"https://example.com/app.apk"}]}
        """.trimIndent()
        val update = UpdateChecker.parseGitHubRelease(raw, "0.2.0")!!
        assertEquals("0.3.0", update.version)
        assertEquals("- 新功能 A\n- 修复 B", update.notes)
        assertEquals("https://example.com/app.apk", update.downloadUrl)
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
    fun npm_registry_metadata_reports_newer_codex_engine() {
        assertEquals("0.181.0", UpdateChecker.parseCodexUpdate("""{"name":"@openai/codex","version":"0.181.0"}""", "0.180.0"))
        assertNull(UpdateChecker.parseCodexUpdate("""{"name":"@openai/codex","version":"0.180.0"}""", "0.180.0"))
        assertNull(UpdateChecker.parseCodexUpdate("""{"name":"@openai/codex","version":"0.179.9"}""", "0.180.0"))
        assertNull(UpdateChecker.parseCodexUpdate("garbage", "0.180.0"))
    }
}
