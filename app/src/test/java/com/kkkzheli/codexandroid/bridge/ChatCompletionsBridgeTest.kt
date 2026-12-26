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

class ChatCompletionsBridgeTest {
    @Test
    fun build_request_maps_messages_images_tool_calls_and_reasoning_effort() {
        val request = parseObj(
            """
            {
              "model":"gemini-3.5-flash",
              "stream":true,
              "input":[
                {"type":"message","role":"developer","content":[{"type":"input_text","text":"system prompt"}]},
                {"type":"message","role":"user","content":[{"type":"input_text","text":"look"},{"type":"input_image","image_url":"data:image/png;base64,AAAA"}]},
                {"type":"reasoning","summary":[],"encrypted_content":"ignored"},
                {"type":"message","role":"assistant","content":[{"type":"output_text","text":"sure"}]},
                {"type":"function_call","name":"shell","arguments":"{\"command\":\"ls\"}","call_id":"c1"},
                {"type":"function_call_output","call_id":"c1","output":"ok"},
                {"type":"custom_tool_call","name":"apply_patch","input":"patch text","call_id":"c2"},
                {"type":"custom_tool_call_output","call_id":"c2","output":"done"}
              ],
              "tools":${sampleToolsJson()},
              "tool_choice":"required",
              "parallel_tool_calls":true,
              "reasoning":{"effort":"xhigh"}
            }
            """.trimIndent(),
        )
        val body = ChatCompletionsBridge.buildRequest(request, sampleToolsTable())
        assertEquals("gemini-3.5-flash", body.strVal("model"))
        assertEquals(true, (body["stream"] as JsonPrimitive).content.toBoolean())
        assertEquals("required", body.strVal("tool_choice"))
        assertFalse(body.containsKey("parallel_tool_calls"))
        assertEquals("xhigh", body.strVal("reasoning_effort"))
        assertFalse(body.containsKey("input"))

        val messages = body.arrVal("messages")!!
        assertEquals(6, messages.size)
        assertEquals("system", (messages[0] as JsonObject).strVal("role"))
        assertEquals("system prompt", (messages[0] as JsonObject).strVal("content"))

        val user = messages[1] as JsonObject
        assertEquals("user", user.strVal("role"))
        val parts = user["content"] as JsonArray
        assertEquals(2, parts.size)
        assertEquals("text", (parts[0] as JsonObject).strVal("type"))
        assertEquals("look", (parts[0] as JsonObject).strVal("text"))
        val imagePart = parts[1] as JsonObject
        assertEquals("image_url", imagePart.strVal("type"))
        assertEquals("data:image/png;base64,AAAA", imagePart.objVal("image_url")?.strVal("url"))

        val assistant = messages[2] as JsonObject
        assertEquals("assistant", assistant.strVal("role"))
        assertEquals("sure", assistant.strVal("content"))
        val calls = assistant.arrVal("tool_calls")!!
        assertEquals(1, calls.size)
        assertEquals("c1", (calls[0] as JsonObject).strVal("id"))
        val fn = (calls[0] as JsonObject).objVal("function")!!
        assertEquals("shell", fn.strVal("name"))
        assertEquals("""{"command":"ls"}""", fn.strVal("arguments"))

        val toolMessage = messages[3] as JsonObject
        assertEquals("tool", toolMessage.strVal("role"))
        assertEquals("c1", toolMessage.strVal("tool_call_id"))
        assertEquals("ok", toolMessage.strVal("content"))

        val customAssistant = messages[4] as JsonObject
        val customCall = customAssistant.arrVal("tool_calls")!![0] as JsonObject
        assertEquals("apply_patch", customCall.objVal("function")?.strVal("name"))
        assertEquals("""{"input":"patch text"}""", customCall.objVal("function")?.strVal("arguments"))
        val customResult = messages[5] as JsonObject
        assertEquals("c2", customResult.strVal("tool_call_id"))
        assertEquals("done", customResult.strVal("content"))

        val tools = body.arrVal("tools")!!
        val names = tools.map { (it as JsonObject).objVal("function")?.strVal("name") }
        assertEquals(listOf("shell", "apply_patch", "mcp__android_phone__open_url"), names)
        val customParams = ((tools[1] as JsonObject).objVal("function")?.objVal("parameters"))!!
        assertEquals("object", customParams.strVal("type"))
        assertEquals(listOf("input"), customParams.arrVal("required")!!.map { (it as JsonPrimitive).content })
    }

    @Test
    fun build_request_maps_tool_choice_name_and_omits_none_effort() {
        val request = parseObj(
            """
            {
              "model":"grok-4.6",
              "input":[{"type":"message","role":"user","content":"hi"}],
              "tools":${sampleToolsJson()},
              "tool_choice":"shell",
              "reasoning":{"effort":"none"}
            }
            """.trimIndent(),
        )
        val body = ChatCompletionsBridge.buildRequest(request, sampleToolsTable())
        val choice = body.objVal("tool_choice")!!
        assertEquals("function", choice.strVal("type"))
        assertEquals("shell", choice.objVal("function")?.strVal("name"))
        assertFalse(body.containsKey("reasoning_effort"))
        assertEquals("hi", body.arrVal("messages")!![0].let { ((it as JsonObject)["content"] as JsonPrimitive).content })
    }

    @Test
    fun chat_endpoint_normalizes_base_url() {
        assertEquals("https://api.x.ai/v1/chat/completions", ChatCompletionsBridge.endpoint("https://api.x.ai/v1"))
        assertEquals("https://generativelanguage.googleapis.com/v1beta/openai/chat/completions", ChatCompletionsBridge.endpoint("https://generativelanguage.googleapis.com/v1beta/openai/"))
        assertEquals("https://api.test/chat/completions", ChatCompletionsBridge.endpoint("https://api.test/chat/completions"))
    }

    @Test
    fun translator_streams_reasoning_text_and_tool_calls() {
        val out = ByteArrayOutputStream()
        val translator = ChatCompletionsBridge.translator(ResponsesStreamWriter(out), sampleToolsTable(), "grok-4.6")
        fun feed(json: String) = translator.onFrame(SseReader.Frame(null, json))
        feed("""{"choices":[{"delta":{"role":"assistant","reasoning_content":"Think "}}]}""")
        feed("""{"choices":[{"delta":{"reasoning_content":"more"}}]}""")
        feed("""{"choices":[{"delta":{"content":"Hi"}}]}""")
        feed("""{"choices":[{"delta":{"content":" there"}}]}""")
        feed("""{"choices":[{"delta":{"tool_calls":[{"index":0,"id":"call_1","type":"function","function":{"name":"mcp__android_phone__open_url","arguments":"{\"url\":"}}]}}]}""")
        feed("""{"choices":[{"delta":{"tool_calls":[{"index":0,"function":{"arguments":"\"https://example.test\"}"}}]}}]}""")
        feed("""{"choices":[{"delta":{"tool_calls":[{"index":1,"id":"call_2","type":"function","function":{"name":"apply_patch","arguments":"{\"input\":\"*** Begin Patch\"}"}}]}}]}""")
        feed("""{"choices":[{"delta":{},"finish_reason":"tool_calls"}]}""")
        feed("""{"choices":[],"usage":{"prompt_tokens":20,"completion_tokens":5,"prompt_tokens_details":{"cached_tokens":3},"completion_tokens_details":{"reasoning_tokens":2}}}""")
        translator.onFrame(SseReader.Frame(null, "[DONE]"))
        translator.onEof()

        val events = parseSsePayloads(out.toByteArray())
        val types = events.mapNotNull { it.strVal("type") }
        assertEquals("response.created", types.first())
        assertEquals("response.completed", types.last())
        assertTrue(types.contains("response.reasoning_summary_text.delta"))
        val reasoningAdded = events.indexOfFirst {
            it.strVal("type") == "response.output_item.added" &&
                (it["item"] as? JsonObject)?.strVal("type") == "reasoning"
        }
        val summaryPartAdded = events.indexOfFirst { it.strVal("type") == "response.reasoning_summary_part.added" }
        assertTrue(reasoningAdded >= 0)
        assertTrue(summaryPartAdded > reasoningAdded)
        assertEquals(2, types.count { it == "response.output_text.delta" })

        val doneItems = events.filter { it.strVal("type") == "response.output_item.done" }
            .mapNotNull { it["item"] as? JsonObject }
        val reasoning = doneItems.first { it.strVal("type") == "reasoning" }
        assertEquals("Think more", (reasoning.arrVal("summary")!![0] as JsonObject).strVal("text"))
        val message = doneItems.first { it.strVal("type") == "message" }
        assertEquals("Hi there", ((message.arrVal("content")!![0]) as JsonObject).strVal("text"))
        val functionCall = doneItems.first { it.strVal("type") == "function_call" }
        assertEquals("call_1", functionCall.strVal("call_id"))
        assertEquals("open_url", functionCall.strVal("name"))
        assertEquals("mcp__android_phone", functionCall.strVal("namespace"))
        assertEquals("https://example.test", parseObj(functionCall.strVal("arguments")!!).strVal("url"))
        val customCall = doneItems.first { it.strVal("type") == "custom_tool_call" }
        assertEquals("apply_patch", customCall.strVal("name"))
        assertEquals("*** Begin Patch", customCall.strVal("input"))
        assertEquals("call_2", customCall.strVal("call_id"))

        val usage = events.last().objVal("response")!!.objVal("usage")!!
        assertEquals("20", usage["input_tokens"].toString())
        assertEquals("5", usage["output_tokens"].toString())
        assertEquals("25", usage["total_tokens"].toString())
        assertEquals("3", usage.objVal("input_tokens_details")?.get("cached_tokens").toString())
        assertEquals("2", usage.objVal("output_tokens_details")?.get("reasoning_tokens").toString())
    }

    @Test
    fun translator_finalizes_on_eof_without_done_marker() {
        val out = ByteArrayOutputStream()
        val translator = ChatCompletionsBridge.translator(ResponsesStreamWriter(out), ToolAliasTable(), "mistral")
        translator.onFrame(SseReader.Frame(null, """{"choices":[{"delta":{"content":"ok"},"finish_reason":"stop"}]}"""))
        translator.onEof()
        val events = parseSsePayloads(out.toByteArray())
        assertEquals("response.completed", events.last().strVal("type"))
    }

    @Test
    fun translator_maps_error_chunk_to_failed() {
        val out = ByteArrayOutputStream()
        val translator = ChatCompletionsBridge.translator(ResponsesStreamWriter(out), ToolAliasTable(), "mistral")
        translator.onFrame(SseReader.Frame(null, """{"error":{"message":"quota exceeded","type":"insufficient_quota"}}"""))
        translator.onEof()
        val events = parseSsePayloads(out.toByteArray())
        val message = events[0].objVal("response")?.objVal("error")?.strVal("message")
        assertNotNull(message)
        assertTrue(message!!.contains("quota exceeded"))
    }
}
