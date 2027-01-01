// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.app

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SlashCommandTest {
    @Test
    fun parses_known_commands_with_and_without_arguments() {
        assertEquals(SlashCommand.COMPACT to "", SlashCommand.parse("/compact"))
        assertEquals(SlashCommand.GOAL to "发布 v0.2.0", SlashCommand.parse("/goal 发布 v0.2.0"))
        assertEquals(SlashCommand.REVIEW to "", SlashCommand.parse("  /review "))
        assertEquals(SlashCommand.KZLDIVE to "", SlashCommand.parse("/kzldive"))
        assertEquals(SlashCommand.KZLDIVE to "打开设置", SlashCommand.parse("/kzldive 打开设置"))
        assertEquals(SlashCommand.KZLPHONEUSE to "打开设置", SlashCommand.parse("/kzlphoneuse 打开设置"))
        assertNull(SlashCommand.parse("hello"))
        assertNull(SlashCommand.parse("/unknown"))
    }

    @Test
    fun full_width_space_and_multiline_inputs_are_tokenized_correctly() {
        assertEquals(SlashCommand.KZLPHONEUSE to "打开设置", SlashCommand.parse("/kzlphoneuse\u3000打开设置"))
        assertEquals(SlashCommand.GOAL to "ship v1", SlashCommand.parse("/goal\tship v1"))
        assertNull(SlashCommand.parse("/kzlphoneuse\n打开设置"))
        assertNull(SlashCommand.parse("/goal\nship v1"))
        assertEquals(listOf(SlashCommand.KZLPHONEUSE), SlashCommand.matching("/kzlphoneuse\u3000打开设置"))
        assertEquals("打开设置", SlashCommand.argument("/kzlphoneuse\u3000打开设置"))
        assertEquals("", SlashCommand.argument("/kz"))
        assertEquals("", SlashCommand.matching("/kzlphoneuse\n打开设置").joinToString { it.command })
    }

    @Test
    fun argument_specs_classify_required_and_optional_arguments() {
        val (phoneUse, phoneArg) = SlashCommand.parse("/kzlphoneuse")!!
        assertEquals(SlashCommand.KZLPHONEUSE, phoneUse)
        assertEquals("", phoneArg)
        assertTrue(phoneUse.requiresArgument)
        assertTrue(phoneUse.acceptsArg)
        assertTrue(SlashCommand.GOAL.requiresArgument)
        assertTrue(SlashCommand.LOOP.requiresArgument)

        assertTrue(SlashCommand.PLAN.acceptsArg)
        assertFalse(SlashCommand.PLAN.requiresArgument)
        assertTrue(SlashCommand.KZLDIVE.acceptsArg)
        assertFalse(SlashCommand.KZLDIVE.requiresArgument)
        assertTrue(SlashCommand.INIT.acceptsArg)
        assertTrue(SlashCommand.DIFF.acceptsArg)
        assertTrue(SlashCommand.PERMISSIONS.acceptsArg)
        assertTrue(SlashCommand.MODEL.acceptsArg)
        assertFalse(SlashCommand.COMPACT.acceptsArg)
        assertFalse(SlashCommand.REVIEW.acceptsArg)
    }

    @Test
    fun every_command_dispatches_to_real_execution_or_argument_prompt() {
        assertEquals(SlashDispatch.Execute, SlashCommand.PLAN.dispatchFor(""))
        assertEquals(SlashDispatch.Execute, SlashCommand.PLAN.dispatchFor("先分析项目"))
        assertEquals(SlashDispatch.RequestArgument, SlashCommand.GOAL.dispatchFor(""))
        assertEquals(SlashDispatch.Execute, SlashCommand.GOAL.dispatchFor("ship it"))
        assertEquals(SlashDispatch.RequestArgument, SlashCommand.KZLPHONEUSE.dispatchFor(""))
        assertEquals(SlashDispatch.Execute, SlashCommand.KZLPHONEUSE.dispatchFor("打开设置"))
        assertEquals(SlashDispatch.RequestArgument, SlashCommand.LOOP.dispatchFor(""))
        assertEquals(SlashDispatch.Execute, SlashCommand.LOOP.dispatchFor("5m check"))
        assertEquals(SlashDispatch.OpenModelPicker, SlashCommand.MODEL.dispatchFor(""))
        assertEquals(SlashDispatch.Execute, SlashCommand.MODEL.dispatchFor("claude-sonnet-5[1m]"))
        assertEquals(SlashDispatch.Execute, SlashCommand.KZLDIVE.dispatchFor(""))
        assertEquals(SlashDispatch.Execute, SlashCommand.INIT.dispatchFor(""))
        assertEquals(SlashDispatch.Execute, SlashCommand.DIFF.dispatchFor(""))
        assertEquals(SlashDispatch.Execute, SlashCommand.PERMISSIONS.dispatchFor(""))
        assertEquals(SlashDispatch.Execute, SlashCommand.COMPACT.dispatchFor(""))
    }

    @Test
    fun argument_validation_rejects_missing_or_invalid_loop_values() {
        assertNotNull(SlashCommand.argumentError(SlashCommand.GOAL, "  "))
        assertNull(SlashCommand.argumentError(SlashCommand.GOAL, "ship it"))
        assertNotNull(SlashCommand.argumentError(SlashCommand.LOOP, "5m"))
        assertNull(SlashCommand.argumentError(SlashCommand.LOOP, "5m check build"))
        assertNull(SlashCommand.argumentError(SlashCommand.LOOP, "stop"))
        assertNull(SlashCommand.argumentError(SlashCommand.LOOP, "status"))
        assertNull(SlashCommand.argumentError(SlashCommand.PLAN, ""))
    }

    @Test
    fun palette_matches_prefix_first_then_contains_and_fuzzy() {
        val mMatches = SlashCommand.matching("/m")
        assertEquals(listOf(SlashCommand.MODEL, SlashCommand.MCP), mMatches.take(2))
        assertTrue(SlashCommand.COMPACT in mMatches)
        assertTrue(SlashCommand.RESUME in mMatches)
        assertEquals(SlashCommand.entries, SlashCommand.matching("/"))
        assertEquals(listOf(SlashCommand.COMPACT), SlashCommand.matching("/com"))
        assertEquals(listOf(SlashCommand.KZLDIVE, SlashCommand.KZLPHONEUSE), SlashCommand.matching("/kz"))
        assertTrue(SlashCommand.KZLDIVE.isBuiltInMcp)
        assertTrue(SlashCommand.KZLPHONEUSE.isBuiltInMcp)
        assertTrue(!SlashCommand.COMPACT.isBuiltInMcp)
        assertEquals(listOf(SlashCommand.KZLPHONEUSE), SlashCommand.matching("/kzlphoneuse 打开设置"))
        assertEquals(listOf(SlashCommand.GOAL), SlashCommand.matching("/goal 发布"))
        assertEquals(listOf(SlashCommand.PLAN), SlashCommand.matching("/plan 先分析"))
        assertEquals(listOf(SlashCommand.KZLDIVE), SlashCommand.matching("/kzldive 打开设置"))
        assertEquals(emptyList<SlashCommand>(), SlashCommand.matching("/review "))
        assertEquals(emptyList<SlashCommand>(), SlashCommand.matching("normal text"))
    }

    @Test
    fun palette_finds_fields_in_the_middle_of_commands() {
        assertEquals(listOf(SlashCommand.KZLDIVE), SlashCommand.matching("/dive"))
        assertEquals(listOf(SlashCommand.KZLPHONEUSE), SlashCommand.matching("/phone"))
        assertEquals(listOf(SlashCommand.STATUS), SlashCommand.matching("/tus"))
        assertEquals(listOf(SlashCommand.REVIEW), SlashCommand.matching("/view"))
        assertEquals(SlashCommand.USAGE, SlashCommand.matching("/us").first())
        assertTrue(SlashCommand.RESUME in SlashCommand.matching("/us"))
    }

    @Test
    fun palette_matches_out_of_order_fuzzy_queries() {
        assertEquals(SlashCommand.KZLDIVE, SlashCommand.matching("/zl").first())
        assertEquals(SlashCommand.KZLDIVE, SlashCommand.matching("/zdk").first())
        assertEquals(SlashCommand.KZLPHONEUSE, SlashCommand.matching("/kzpu").first())
        assertEquals(SlashCommand.MODEL, SlashCommand.matching("/dm").first())
        assertEquals(SlashCommand.PERMISSIONS, SlashCommand.matching("/pms").first())
        assertEquals(emptyList<SlashCommand>(), SlashCommand.matching("/zzz"))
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

    @Test
    fun mcp_status_handles_tools_object_map_and_json_null_runtime() {
        val raw = """{"data":[
            {"name":"android_phone","authStatus":"unsupported","tools":{"open_url":{"name":"open_url"},"open_app":{"name":"open_app"}},"runtimeStatus":null,"pluginId":null},
            {"name":"codex_apps","authStatus":"bearerToken","tools":{"a":{},"b":{},"c":{}},"runtimeStatus":"connected"}
        ]}"""
        val servers = McpParsing.parse(Json.parseToJsonElement(raw).jsonObject)
        assertEquals(McpServerEntry("android_phone", "unsupported", 2, 0, "", null), servers[0])
        assertEquals(McpServerEntry("codex_apps", "bearerToken", 3, 0, "connected", null), servers[1])
    }

    @Test
    fun mcp_error_message_drops_html_pages_and_caps_length() {
        val raw = "failed to login to MCP server 'codex_apps': Registration failed: HTTP 405 Method Not Allowed: <!DOCTYPE html><html class=\"x\"><body>...</body></html>"
        val cleaned = cleanMcpErrorMessage(raw)
        assertEquals("failed to login to MCP server 'codex_apps': Registration failed: HTTP 405 Method Not Allowed (HTTP error)", cleaned)
        assertEquals("short error", cleanMcpErrorMessage("short   error"))
        assertEquals(301, cleanMcpErrorMessage("x".repeat(500)).length)
    }
}
