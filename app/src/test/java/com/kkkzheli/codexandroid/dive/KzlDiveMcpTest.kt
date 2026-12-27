// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.dive

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KzlDiveMcpTest {

    @Test
    fun mergeConfigKeepsOtherServersAndReplacesOwnBlock() {
        val existing = "[mcp_servers.kzlphoneuse]\ncommand = \"/usr/bin/python3\"\n"
        val first = KzlDiveMcp.mergeConfig(existing, port = 1111, token = "aaa")
        assertTrue(first.contains("[mcp_servers.kzlphoneuse]"))
        assertTrue(first.contains("[mcp_servers.kzldive]"))
        assertTrue(first.contains("ANDROID_PHONE_BRIDGE = \"http://127.0.0.1:1111\""))
        val second = KzlDiveMcp.mergeConfig(first, port = 2222, token = "bbb")
        assertEquals(1, Regex("# kkkzheli-kzldive begin").findAll(second).count())
        assertFalse(second.contains("1111"))
        assertTrue(second.contains("\"http://127.0.0.1:2222\""))
        assertTrue(second.contains("[mcp_servers.kzlphoneuse]"))
    }

    @Test
    fun mergeAgentsKeepsExistingGuidanceAndReplacesOwnBlock() {
        val existing = "<!-- kkkzheli-android-phone begin -->\nkzlphoneuse guidance\n<!-- kkkzheli-android-phone end -->\n"
        val first = KzlDiveMcp.mergeAgents(existing)
        assertTrue(first.contains("kzlphoneuse guidance"))
        assertTrue(first.contains("kzldive"))
        val second = KzlDiveMcp.mergeAgents(first)
        assertEquals(first, second)
        assertEquals(1, Regex("kkkzheli-kzldive begin").findAll(second).count())
    }

    @Test
    fun installWritesScriptConfigAndAgents() {
        val root = Files.createTempDirectory("rootfs-dive").toFile()
        try {
            val result = KzlDiveMcp.install(root, port = 4567, token = "0123abcd")
            assertTrue(result.isSuccess)
            val codexDir = File(root, "root/.codex")
            val script = File(codexDir, KzlDiveMcp.SCRIPT_NAME).readText()
            for (tool in listOf("start_session", "stop_session", "status", "next_event", "get_frame")) {
                assertTrue(script.contains("\"$tool\""))
            }
            // MCP tool names must be mapped to the bridge's kzldive_* endpoints.
            for (endpoint in listOf("kzldive_request_start", "kzldive_stop", "kzldive_status", "kzldive_next_event", "kzldive_get_frame")) {
                assertTrue(script.contains("\"$endpoint\""))
            }
            val config = File(codexDir, "config.toml").readText()
            assertTrue(config.contains("[mcp_servers.kzldive]"))
            assertTrue(config.contains("args = [\"/root/.codex/kzldive_mcp.py\"]"))
            val agents = File(codexDir, "AGENTS.md").readText()
            assertTrue(agents.contains("kzldive.start_session"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun installRejectsInvalidToken() {
        val root = Files.createTempDirectory("rootfs-dive").toFile()
        try {
            assertTrue(KzlDiveMcp.install(root, port = 1234, token = "bad token\n").isFailure)
            assertTrue(KzlDiveMcp.install(root, port = 0, token = "abc").isFailure)
        } finally {
            root.deleteRecursively()
        }
    }
}
