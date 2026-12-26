// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.bridge

import java.io.ByteArrayOutputStream
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnthropicBridgeTest {
    @Test
    fun build_request_maps_system_messages_thinking_tools_and_effort() {
        val encrypted = AnthropicThinkingCodec.encodeThinking("previous thought", "sig-prev")
        val request = parseObj(
            """
            {
              "model":"claude-sonnet-5-6",
              "stream":true,
              "input":[
                {"type":"message","role":"developer","content":[{"type":"input_text","text":"base system"}]},
                {"type":"message","role":"system","content":[{"type":"input_text","text":"second system"}]},
                {"type":"message","role":"user","content":[{"type":"input_text","text":"hi"}]},
                {"type":"reasoning","summary":[],"encrypted_content":"$encrypted"},
                {"type":"message","role":"assistant","content":[{"type":"output_text","text":"Let me check"}]},
                {"type":"function_call","name":"shell","namespace":"functions","arguments":"{\"command\":\"ls\"}","call_id":"c1"},
                {"type":"function_call_output","call_id":"c1","output":"file.txt"},
                {"type":"custom_tool_call","name":"apply_patch","input":"*** Begin Patch","call_id":"c2"},
                {"type":"custom_tool_call_output","call_id":"c2","output":"patch done"},
                {"type":"function_call","name":"open_url","namespace":"mcp__android_phone","arguments":"{\"url\":\"https://example.test\"}","call_id":"c3"},
                {"type":"function_call_output","call_id":"c3","output":[{"type":"input_text","text":"opened"}]}
              ],
              "tools":${sampleToolsJson()},
              "tool_choice":"auto",
              "parallel_tool_calls":false,
              "reasoning":{"effort":"high","summary":"auto"},
              "store":false
            }
            """.trimIndent(),
        )
        val body = AnthropicBridge.buildRequest(request, sampleToolsTable())

        assertEquals("claude-sonnet-5-6", body.strVal("model"))
        assertEquals(32_000L, (body["max_tokens"] as JsonPrimitive).content.toLong())
        assertEquals(true, (body["stream"] as JsonPrimitive).content.toBoolean())
        assertEquals("base system\n\nsecond system", body.strVal("system"))
        assertEquals("high", body.objVal("output_config")?.strVal("effort"))
        assertFalse(body.containsKey("store"))
        assertFalse(body.containsKey("instructions"))

        val messages = body.arrVal("messages")!!
        assertEquals(7, messages.size)
        val user = messages[0] as JsonObject
        assertEquals("user", user.strVal("role"))
        assertEquals("hi", ((user.arrVal("content")!![0]) as JsonObject).strVal("text"))

        val assistant = messages[1] as JsonObject
        assertEquals("assistant", assistant.strVal("role"))
        val blocks = assistant.arrVal("content")!!
        assertEquals(3, blocks.size)
        val thinking = blocks[0] as JsonObject
        assertEquals("thinking", thinking.strVal("type"))
        assertEquals("previous thought", thinking.strVal("thinking"))
        assertEquals("sig-prev", thinking.strVal("signature"))
        assertEquals("Let me check", (blocks[1] as JsonObject).strVal("text"))
        val toolUse = blocks[2] as JsonObject
        assertEquals("tool_use", toolUse.strVal("type"))
        assertEquals("shell", toolUse.strVal("name"))
        assertEquals("c1", toolUse.strVal("id"))
        assertEquals("ls", toolUse.objVal("input")?.strVal("command"))

        val firstToolResult = messages[2] as JsonObject
        assertEquals("user", firstToolResult.strVal("role"))
        val resultBlock = firstToolResult.arrVal("content")!![0] as JsonObject
        assertEquals("tool_result", resultBlock.strVal("type"))
        assertEquals("c1", resultBlock.strVal("tool_use_id"))
        assertEquals("file.txt", (resultBlock["content"] as JsonPrimitive).content)

        val customAssistant = messages[3] as JsonObject
        val customToolUse = customAssistant.arrVal("content")!![0] as JsonObject
        assertEquals("tool_use", customToolUse.strVal("type"))
        assertEquals("apply_patch", customToolUse.strVal("name"))
        assertEquals("*** Begin Patch", customToolUse.objVal("input")?.strVal("input"))

        val namespaceAssistant = messages[5] as JsonObject
        val nsUse = namespaceAssistant.arrVal("content")!![0] as JsonObject
        assertEquals("mcp__android_phone__open_url", nsUse.strVal("name"))
        assertEquals("https://example.test", nsUse.objVal("input")?.strVal("url"))

        val tools = body.arrVal("tools")!!
        val toolNames = tools.map { (it as JsonObject).strVal("name") }
        assertEquals(listOf("shell", "apply_patch", "mcp__android_phone__open_url"), toolNames)
        val customDef = tools[1] as JsonObject
        val schema = customDef.objVal("input_schema")!!
        assertEquals("object", schema.strVal("type"))
        assertEquals(listOf("input"), schema.arrVal("required")!!.map { (it as JsonPrimitive).content })
        assertEquals("object", (tools[0] as JsonObject).objVal("input_schema")?.strVal("type"))

        val choice = body.objVal("tool_choice")!!
        assertEquals("auto", choice.strVal("type"))
        assertEquals(true, (choice["disable_parallel_tool_use"] as JsonPrimitive).content.toBoolean())
    }

    @Test
    fun build_request_ignores_unsigned_thinking_and_maps_effort_aliases() {
        val request = parseObj(
            """
            {
              "model":"claude-haiku-5-5",
              "input":[
                {"type":"message","role":"user","content":"hi"},
                {"type":"reasoning","summary":[],"encrypted_content":"bm90LWpzb24"},
                {"type":"message","role":"assistant","content":[{"type":"output_text","text":"hello"}]}
              ],
              "reasoning":{"effort":"ultra"}
            }
            """.trimIndent(),
        )
        val body = AnthropicBridge.buildRequest(request, ToolAliasTable())
        val assistant = body.arrVal("messages")!![1] as JsonObject
        assertEquals(1, assistant.arrVal("content")!!.size)
        assertEquals("max", body.objVal("output_config")?.strVal("effort"))
        assertFalse(body.containsKey("tools"))
        assertFalse(body.containsKey("tool_choice"))
    }

    @Test
    fun anthropic_endpoint_normalizes_base_url() {
        assertEquals("https://api.anthropic.com/v1/messages", AnthropicBridge.endpoint("https://api.anthropic.com"))
        assertEquals("https://api.anthropic.com/v1/messages", AnthropicBridge.endpoint("https://api.anthropic.com/"))
        assertEquals("https://proxy.test/anthropic/v1/messages", AnthropicBridge.endpoint("https://proxy.test/anthropic"))
        assertEquals("https://proxy.test/v1/messages", AnthropicBridge.endpoint("https://proxy.test/v1"))
    }

    @Test
    fun translator_emits_responses_events_for_thinking_text_tools_and_usage() {
        val out = ByteArrayOutputStream()
        val writer = ResponsesStreamWriter(out)
        val translator = AnthropicBridge.translator(writer, sampleToolsTable(), "claude-sonnet-5-6")
        fun feed(json: String) = translator.onFrame(SseReader.Frame(null, json))

        feed("""{"type":"message_start","message":{"id":"msg_upstream_1","usage":{"input_tokens":10,"cache_read_input_tokens":5,"cache_creation_input_tokens":2,"output_tokens":0}}}""")
        feed("""{"type":"content_block_start","index":0,"content_block":{"type":"thinking","thinking":""}}""")
        feed("""{"type":"content_block_delta","index":0,"delta":{"type":"thinking_delta","thinking":"Plan the answer"}}""")
        feed("""{"type":"content_block_delta","index":0,"delta":{"type":"signature_delta","signature":"sig-abc"}}""")
        feed("""{"type":"content_block_stop","index":0}""")
        feed("""{"type":"content_block_start","index":1,"content_block":{"type":"text","text":""}}""")
        feed("""{"type":"content_block_delta","index":1,"delta":{"type":"text_delta","text":"Hel"}}""")
        feed("""{"type":"content_block_delta","index":1,"delta":{"type":"text_delta","text":"lo"}}""")
        feed("""{"type":"content_block_stop","index":1}""")
        feed("""{"type":"content_block_start","index":2,"content_block":{"type":"tool_use","id":"toolu_1","name":"shell","input":{}}}""")
        feed("""{"type":"content_block_delta","index":2,"delta":{"type":"input_json_delta","partial_json":"{\"command\":"}}""")
        feed("""{"type":"content_block_delta","index":2,"delta":{"type":"input_json_delta","partial_json":"\"ls\"}"}}""")
        feed("""{"type":"content_block_stop","index":2}""")
        feed("""{"type":"content_block_start","index":3,"content_block":{"type":"tool_use","id":"toolu_2","name":"apply_patch","input":{}}}""")
        feed("""{"type":"content_block_delta","index":3,"delta":{"type":"input_json_delta","partial_json":"{\"input\":\"*** Begin Patch\"}"}}""")
        feed("""{"type":"content_block_stop","index":3}""")
        feed("""{"type":"content_block_start","index":4,"content_block":{"type":"tool_use","id":"toolu_3","name":"mcp__android_phone__open_url","input":{}}}""")
        feed("""{"type":"content_block_delta","index":4,"delta":{"type":"input_json_delta","partial_json":"{\"url\":\"https://example.test\"}"}}""")
        feed("""{"type":"content_block_stop","index":4}""")
        feed("""{"type":"content_block_start","index":5,"content_block":{"type":"redacted_thinking","data":"redacted-data"}}""")
        feed("""{"type":"message_delta","delta":{"stop_reason":"tool_use"},"usage":{"output_tokens":7}}""")
        feed("""{"type":"message_stop"}""")
        translator.onEof()

        val events = parseSsePayloads(out.toByteArray())
        val types = events.mapNotNull { it.strVal("type") }
        assertEquals("response.created", types.first())
        assertEquals("response.completed", types.last())
        assertEquals("msg_upstream_1", events.first().objVal("response")?.strVal("id"))
        assertTrue(types.contains("response.reasoning_summary_text.delta"))
        val reasoningAdded = events.indexOfFirst {
            it.strVal("type") == "response.output_item.added" &&
                (it["item"] as? JsonObject)?.strVal("type") == "reasoning"
        }
        val summaryPartAdded = events.indexOfFirst { it.strVal("type") == "response.reasoning_summary_part.added" }
        assertTrue(reasoningAdded >= 0)
        assertTrue(summaryPartAdded > reasoningAdded)
        assertTrue(types.contains("response.output_text.delta"))
        assertEquals(2, types.count { it == "response.output_text.delta" })

        val doneItems = events.filter { it.strVal("type") == "response.output_item.done" }
            .mapNotNull { it["item"] as? JsonObject }
        val reasoning = doneItems.first { it.strVal("type") == "reasoning" }
        assertEquals("Plan the answer", (reasoning.arrVal("summary")!![0] as JsonObject).strVal("text"))
        val replay = AnthropicThinkingCodec.blocksForHistory(reasoning.strVal("encrypted_content"))
        assertEquals(1, replay.size)
        assertEquals("thinking", replay[0].strVal("type"))
        assertEquals("Plan the answer", replay[0].strVal("thinking"))
        assertEquals("sig-abc", replay[0].strVal("signature"))

        val message = doneItems.first { it.strVal("type") == "message" }
        assertEquals("Hello", ((message.arrVal("content")!![0]) as JsonObject).strVal("text"))

        val calls = doneItems.filter { it.strVal("type") == "function_call" }
        assertEquals(2, calls.size)
        assertEquals("shell", calls[0].strVal("name"))
        assertEquals("toolu_1", calls[0].strVal("call_id"))
        assertEquals("""{"command":"ls"}""", calls[0].strVal("arguments"))
        assertEquals("open_url", calls[1].strVal("name"))
        assertEquals("mcp__android_phone", calls[1].strVal("namespace"))
        assertEquals("https://example.test", parseObj(calls[1].strVal("arguments")!!).strVal("url"))

        val customCall = doneItems.first { it.strVal("type") == "custom_tool_call" }
        assertEquals("apply_patch", customCall.strVal("name"))
        assertEquals("*** Begin Patch", customCall.strVal("input"))
        assertEquals("toolu_2", customCall.strVal("call_id"))

        val redacted = doneItems.last { it.strVal("type") == "reasoning" }
        val redactedReplay = AnthropicThinkingCodec.blocksForHistory(redacted.strVal("encrypted_content"))
        assertEquals("redacted_thinking", redactedReplay[0].strVal("type"))
        assertEquals("redacted-data", redactedReplay[0].strVal("data"))

        val completed = events.last().objVal("response")!!
        val usage = completed.objVal("usage")!!
        assertEquals("17", usage["input_tokens"].toString())
        assertEquals("7", usage["output_tokens"].toString())
        assertEquals("24", usage["total_tokens"].toString())
        assertEquals("5", usage.objVal("input_tokens_details")?.get("cached_tokens").toString())
        assertEquals("2", usage.objVal("input_tokens_details")?.get("cache_write_tokens").toString())
    }

    @Test
    fun translator_reports_error_events_as_failed() {
        val out = ByteArrayOutputStream()
        val translator = AnthropicBridge.translator(ResponsesStreamWriter(out), ToolAliasTable(), "claude")
        translator.onFrame(SseReader.Frame(null, """{"type":"error","error":{"type":"overloaded_error","message":"Overloaded"}}"""))
        translator.onEof()
        val events = parseSsePayloads(out.toByteArray())
        assertEquals(1, events.size)
        assertEquals("response.failed", events[0].strVal("type"))
        val message = events[0].objVal("response")?.objVal("error")?.strVal("message")
        assertNotNull(message)
        assertTrue(message!!.contains("Overloaded"))
    }
}
