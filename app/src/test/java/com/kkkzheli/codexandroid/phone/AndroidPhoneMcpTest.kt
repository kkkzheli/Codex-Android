// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.phone

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidPhoneMcpTest {

    @Test
    fun merge_config_replaces_previous_managed_block_and_keeps_user_config() {
        val first = AndroidPhoneMcp.mergeConfig("model = \"gpt-5\"\n", port = 1111, token = "aaa")
        assertTrue(first.contains("model = \"gpt-5\""))
        assertTrue(first.contains("ANDROID_PHONE_BRIDGE = \"http://127.0.0.1:1111\""))
        assertTrue(first.contains("ANDROID_PHONE_TOKEN = \"aaa\""))
        val second = AndroidPhoneMcp.mergeConfig(first, port = 2222, token = "bbb")
        assertEquals(1, Regex("# kkkzheli-android-phone begin").findAll(second).count())
        assertEquals(1, Regex("# kkkzheli-android-phone end").findAll(second).count())
        assertFalse(second.contains("1111"))
        assertFalse(second.contains("\"aaa\""))
        assertTrue(second.contains("\"http://127.0.0.1:2222\""))
        assertTrue(second.contains("model = \"gpt-5\""))
        assertTrue(second.contains("[mcp_servers.kzlphoneuse]"))
    }

    @Test
    fun merge_agents_replaces_previous_guidance_block() {
        val first = AndroidPhoneMcp.mergeAgents("# My custom agents notes\n")
        assertTrue(first.contains("# My custom agents notes"))
        assertTrue(first.contains("kzlphoneuse"))
        val second = AndroidPhoneMcp.mergeAgents(first)
        assertEquals(first, second)
        assertEquals(1, Regex("kkkzheli-android-phone begin").findAll(second).count())
    }

    @Test
    fun install_writes_script_config_and_agents_into_rootfs_codex_home() {
        val root = Files.createTempDirectory("rootfs-test").toFile()
        try {
            val result = AndroidPhoneMcp.install(root, port = 4567, token = "0123abcd")
            assertTrue(result.isSuccess)
            val codexDir = File(root, "root/.codex")
            val script = File(codexDir, AndroidPhoneMcp.SCRIPT_NAME)
            assertTrue(script.isFile)
            val scriptText = script.readText()
            assertTrue(scriptText.contains("\"open_url\""))
            assertTrue(scriptText.contains("\"tools/list\""))
            assertTrue(scriptText.contains("ANDROID_PHONE_BRIDGE"))
            assertTrue(scriptText.contains("\"tap\""))
            assertTrue(scriptText.contains("\"read_screen\""))
            assertTrue(scriptText.contains("\"type_text\""))
            assertTrue(scriptText.contains("\"open_accessibility_settings\""))
            assertTrue(scriptText.contains("\"generate_image\""))
            val config = File(codexDir, "config.toml").readText()
            assertTrue(config.contains("command = \"/usr/bin/python3\""))
            assertTrue(config.contains("args = [\"/root/.codex/kzlphoneuse_mcp.py\"]"))
            assertTrue(config.contains("ANDROID_PHONE_TOKEN = \"0123abcd\""))
            val agents = File(codexDir, "AGENTS.md").readText()
            assertTrue(agents.contains("kzlphoneuse.open_url") || agents.contains("kzlphoneuse`"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun install_rejects_invalid_token() {
        val root = Files.createTempDirectory("rootfs-test").toFile()
        try {
            assertTrue(AndroidPhoneMcp.install(root, port = 1234, token = "bad token\n").isFailure)
            assertTrue(AndroidPhoneMcp.install(root, port = 0, token = "abc").isFailure)
        } finally {
            root.deleteRecursively()
        }
    }
}
