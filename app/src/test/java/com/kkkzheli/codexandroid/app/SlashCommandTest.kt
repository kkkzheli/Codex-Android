// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.app

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SlashCommandTest {
    @Test
    fun parses_known_commands_with_and_without_arguments() {
        assertEquals(SlashCommand.COMPACT to "", SlashCommand.parse("/compact"))
        assertEquals(SlashCommand.GOAL to "发布 v0.2.0", SlashCommand.parse("/goal 发布 v0.2.0"))
        assertEquals(SlashCommand.REVIEW to "", SlashCommand.parse("  /review "))
        assertNull(SlashCommand.parse("hello"))
        assertNull(SlashCommand.parse("/unknown"))
    }

    @Test
    fun palette_matches_prefix_while_typing_commands() {
        assertEquals(
            listOf(SlashCommand.MODEL, SlashCommand.MCP),
            SlashCommand.matching("/m"),
        )
        assertEquals(SlashCommand.entries, SlashCommand.matching("/"))
        assertEquals(listOf(SlashCommand.COMPACT), SlashCommand.matching("/com"))
        assertEquals(listOf(SlashCommand.GOAL), SlashCommand.matching("/goal 发布"))
        assertEquals(emptyList<SlashCommand>(), SlashCommand.matching("/review "))
        assertEquals(emptyList<SlashCommand>(), SlashCommand.matching("normal text"))
    }

    @Test
    fun mcp_status_list_is_parsed() {
        val raw = """{"data":[
            {"name":"github","authStatus":"oAuth","tools":[{"name":"a"},{"name":"b"}],"resources":[]},
            {"name":"local-fs","authStatus":"notRequired","tools":[]}
        ]}"""
        val servers = McpParsing.parse(Json.parseToJsonElement(raw).jsonObject)
        assertEquals(2, servers.size)
        assertEquals(McpServerEntry("github", "oAuth", 2, 0), servers[0])
        assertEquals(McpServerEntry("local-fs", "notRequired", 0, 0), servers[1])
    }
}
