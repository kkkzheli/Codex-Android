// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.protocol

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionItemTypesTest {

    private fun msg(json: String): JsonObject = Json.parseToJsonElement(json).jsonObject

    private fun viewWithTurn(): ThreadView = ThreadEventReducer.apply(
        ThreadView("t1"),
        msg("""{"method":"turn/started","params":{"threadId":"t1","turn":{"id":"u1","status":"inProgress","items":[]}}}"""),
    )

    private fun completed(itemJson: String): ThreadView = ThreadEventReducer.apply(
        viewWithTurn(),
        msg("""{"method":"item/completed","params":{"threadId":"t1","turnId":"u1","item":$itemJson,"completedAtMs":5}}"""),
    )

    @Test
    fun mcp_tool_call_parses_arguments_result_error_and_app_context() {
        val view = completed(
            """{"id":"m1","type":"mcpToolCall","server":"codex_apps","tool":"browser_use.automate_browser","status":"failed",
               "arguments":{"task":"open baidu.com","timeout_seconds":60},
               "result":{"content":[{"type":"text","text":"UNAUTHORIZED"}],"structuredContent":{"error":"requires reauthentication"}},
               "error":{"message":"requires reauthentication"},
               "durationMs":1234,
               "appContext":{"appName":"Browser Use","actionName":"Automate browser"}}""",
        )
        val item = view.turns.single().items.single() as ChatItem.McpToolCall
        assertEquals("codex_apps", item.server)
        assertEquals("browser_use.automate_browser", item.tool)
        assertEquals("failed", item.status)
        assertTrue(item.arguments.contains("open baidu.com"))
        assertEquals("UNAUTHORIZED", item.resultText)
        assertEquals("requires reauthentication", item.error)
        assertEquals(1234L, item.durationMs)
        assertEquals("Browser Use", item.appName)
        assertEquals("Automate browser", item.actionName)
    }

    @Test
    fun mcp_tool_call_extracts_codex_apps_reauth_link_and_fallback_error() {
        val view = completed(
            """{"id":"m2","type":"mcpToolCall","server":"codex_apps","tool":"browser_use.automate_browser","status":"failed","arguments":{},
               "result":{"content":[{"type":"text","text":"This app connection requires reauthentication before other actions on this app can succeed."}],
               "structuredContent":{"error":"This app connection requires reauthentication before other actions on this app can succeed.","error_code":"UNAUTHORIZED"},
               "_meta":{"_codex_apps":{"connector_auth_failure":{"is_auth_failure":true,"install_url":"https://chatgpt.com/plugins/plugin_asdk_app_1","message":"Reconnect this app on ChatGPT to use it in Codex."}}}}}""",
        )
        val item = view.turns.single().items.single() as ChatItem.McpToolCall
        assertEquals("Reconnect this app on ChatGPT to use it in Codex.", item.error)
        assertEquals("https://chatgpt.com/plugins/plugin_asdk_app_1", item.reauthUrl)
    }

    @Test
    fun mcp_tool_call_ignores_untrusted_reauth_link_and_uses_structured_error() {
        val view = completed(
            """{"id":"m3","type":"mcpToolCall","server":"codex_apps","tool":"demo","status":"failed","arguments":{},
               "result":{"content":[{"type":"text","text":"UNAUTHORIZED"}],"structuredContent":{"error":"token expired"},
               "_meta":{"_codex_apps":{"connector_auth_failure":{"install_url":"https://evil.example/steal"}}}}}""",
        )
        val item = view.turns.single().items.single() as ChatItem.McpToolCall
        assertNull(item.reauthUrl)
        assertEquals("token expired", item.error)
    }

    @Test
    fun mcp_progress_notification_is_appended_to_existing_call() {
        var view = completed(
            """{"id":"m1","type":"mcpToolCall","server":"codex_apps","tool":"browser_use.automate_browser","status":"inProgress","arguments":{}}""",
        )
        view = ThreadEventReducer.apply(
            view,
            msg("""{"method":"item/mcpToolCall/progress","params":{"threadId":"t1","turnId":"u1","itemId":"m1","message":"Opening page"}}"""),
        )
        view = ThreadEventReducer.apply(
            view,
            msg("""{"method":"item/mcpToolCall/progress","params":{"threadId":"t1","turnId":"u1","itemId":"m1","message":"Taking screenshot"}}"""),
        )
        val item = view.turns.single().items.single() as ChatItem.McpToolCall
        assertEquals(listOf("Opening page", "Taking screenshot"), item.progress)
    }

    @Test
    fun context_compaction_item_is_recognised() {
        val view = completed("""{"id":"c1","type":"contextCompaction"}""")
        assertTrue(view.turns.single().items.single() is ChatItem.ContextCompaction)
        assertFalse(view.turns.single().items.single() is ChatItem.Unknown)
    }

    @Test
    fun web_search_parses_action_and_results() {
        val view = completed(
            """{"id":"w1","type":"webSearch","query":"kotlin","action":{"type":"search","query":"kotlin","queries":["kotlin"]},
               "results":[{"title":"Kotlin","url":"https://kotlinlang.org"}]}""",
        )
        val item = view.turns.single().items.single() as ChatItem.WebSearch
        assertEquals("kotlin", item.query)
        assertEquals("search", item.actionType)
        assertEquals(listOf("Kotlin\nhttps://kotlinlang.org"), item.results)
    }

    @Test
    fun web_search_open_page_action_carries_url() {
        val view = completed(
            """{"id":"w2","type":"webSearch","query":"baidu","action":{"type":"openPage","url":"https://www.baidu.com"}}""",
        )
        val item = view.turns.single().items.single() as ChatItem.WebSearch
        assertEquals("openPage", item.actionType)
        assertEquals("https://www.baidu.com", item.url)
    }

    @Test
    fun dynamic_tool_call_collects_text_content() {
        val view = completed(
            """{"id":"d1","type":"dynamicToolCall","tool":"lookup","namespace":"demo","status":"completed","success":true,
               "contentItems":[{"type":"inputText","text":"first"},{"type":"inputImage","imageUrl":"data:image/png;base64,AAAA"}],
               "durationMs":12,"arguments":{}}""",
        )
        val item = view.turns.single().items.single() as ChatItem.DynamicToolCall
        assertEquals("lookup", item.tool)
        assertEquals("demo", item.namespace)
        assertEquals(true, item.success)
        assertTrue(item.output!!.contains("first"))
        assertTrue(item.output!!.contains("data:image/png"))
    }

    @Test
    fun image_generation_failure_and_saved_path_parse() {
        val failed = completed(
            """{"id":"i1","type":"imageGeneration","status":"failed","failure":{"type":"usageLimitExceeded","limitId":"image_gen"}}""",
        ).turns.single().items.single() as ChatItem.ImageGeneration
        assertEquals("failed", failed.status)
        assertEquals("usageLimitExceeded: image_gen", failed.failure)
        assertNull(failed.savedPath)

        val ok = completed(
            """{"id":"i2","type":"imageGeneration","status":"completed","revisedPrompt":"a cat","savedPath":"/root/workspace/cat.png"}""",
        ).turns.single().items.single() as ChatItem.ImageGeneration
        assertEquals("a cat", ok.revisedPrompt)
        assertEquals("/root/workspace/cat.png", ok.savedPath)
    }

    @Test
    fun review_mode_items_parse_entered_and_exited() {
        val entered = completed("""{"id":"rv1","type":"enteredReviewMode","review":"Looks good"}""")
            .turns.single().items.single() as ChatItem.ReviewMode
        assertTrue(entered.entered)
        assertEquals("Looks good", entered.review)
        val exited = completed("""{"id":"rv2","type":"exitedReviewMode","review":"Done"}""")
            .turns.single().items.single() as ChatItem.ReviewMode
        assertFalse(exited.entered)
    }

    @Test
    fun collab_agent_call_parses_receivers() {
        val view = completed(
            """{"id":"a1","type":"collabAgentToolCall","tool":"spawnAgent","status":"completed","prompt":"do it",
               "receiverThreadIds":["x","y"],"senderThreadId":"t1","model":"gpt-5"}""",
        )
        val item = view.turns.single().items.single() as ChatItem.CollabAgentCall
        assertEquals("spawnAgent", item.tool)
        assertEquals(2, item.agentCount)
        assertEquals("gpt-5", item.model)
    }

    @Test
    fun sleep_and_hook_prompt_are_hidden_not_unknown() {
        val view = completed(
            """{"id":"s1","type":"sleep","durationMs":1000}""",
        )
        assertTrue(view.turns.single().items.single() is ChatItem.Hidden)
        val hook = completed("""{"id":"h1","type":"hookPrompt","fragments":[]}""")
        assertTrue(hook.turns.single().items.single() is ChatItem.Hidden)
    }
}
