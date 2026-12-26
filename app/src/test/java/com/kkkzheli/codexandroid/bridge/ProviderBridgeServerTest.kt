// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.bridge

import com.kkkzheli.codexandroid.providers.CustomModelProvider
import com.kkkzheli.codexandroid.providers.ProviderFormat
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URL
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderBridgeServerTest {
    private class FakeUpstream(
        private val status: Int = 200,
        private val contentType: String = "text/event-stream",
        private val responseBody: String,
    ) {
        val server = ServerSocket(0, 2, InetAddress.getByName("127.0.0.1"))
        val port: Int get() = server.localPort
        @Volatile var requestLine: String = ""
        @Volatile var headers: Map<String, String> = emptyMap()
        @Volatile var body: String = ""

        private val thread = Thread {
            runCatching {
                server.accept().use { socket ->
                    socket.soTimeout = 10_000
                    val input = BufferedInputStream(socket.getInputStream())
                    val headerText = readHeaderBlock(input)
                    val lines = headerText.split("\r\n")
                    requestLine = lines.firstOrNull().orEmpty()
                    headers = lines.drop(1).mapNotNull { line ->
                        val idx = line.indexOf(':')
                        if (idx > 0) line.substring(0, idx).trim().lowercase() to line.substring(idx + 1).trim() else null
                    }.toMap()
                    val length = headers["content-length"]?.toInt() ?: 0
                    body = if (length > 0) {
                        val bytes = ByteArray(length)
                        var read = 0
                        while (read < length) {
                            val n = input.read(bytes, read, length - read)
                            if (n < 0) break
                            read += n
                        }
                        String(bytes, 0, read, Charsets.UTF_8)
                    } else ""
                    val out = socket.getOutputStream()
                    val statusText = if (status == 200) "OK" else "Error"
                    val bodyBytes = responseBody.toByteArray(Charsets.UTF_8)
                    val head = "HTTP/1.1 $status $statusText\r\nContent-Type: $contentType\r\nContent-Length: ${bodyBytes.size}\r\nConnection: close\r\n\r\n"
                    out.write(head.toByteArray(Charsets.US_ASCII))
                    out.write(bodyBytes)
                    out.flush()
                }
            }
        }.apply { isDaemon = true; start() }

        fun close() {
            runCatching { server.close() }
        }

        private fun readHeaderBlock(input: InputStream): String {
            val out = ByteArrayOutputStream()
            var matched = 0
            val terminator = byteArrayOf(13, 10, 13, 10)
            while (out.size() < 65_536) {
                val b = input.read()
                if (b < 0) break
                out.write(b)
                if (b.toByte() == terminator[matched]) {
                    matched++
                    if (matched == terminator.size) break
                } else {
                    matched = if (b.toByte() == terminator[0]) 1 else 0
                }
            }
            return out.toString("ISO-8859-1")
        }
    }

    private fun post(url: String, token: String, body: String): Pair<Int, String> {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 5000
            readTimeout = 10_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $token")
        }
        connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream ?: connection.inputStream
        val text = stream?.use { String(it.readBytes(), Charsets.UTF_8) }.orEmpty()
        connection.disconnect()
        return code to text
    }

    @Test
    fun forwards_anthropic_request_and_streams_responses_sse() {
        val sse = """
            event: message_start
            data: {"type":"message_start","message":{"id":"msg_mock","usage":{"input_tokens":5,"output_tokens":0}}}

            event: content_block_start
            data: {"type":"content_block_start","index":0,"content_block":{"type":"text","text":""}}

            event: content_block_delta
            data: {"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"Hello from mock"}}

            event: content_block_stop
            data: {"type":"content_block_stop","index":0}

            event: message_delta
            data: {"type":"message_delta","delta":{"stop_reason":"end_turn"},"usage":{"output_tokens":3}}

            event: message_stop
            data: {"type":"message_stop"}

        """.trimIndent() + "\n\n"
        val upstream = FakeUpstream(responseBody = sse)
        val logs = CopyOnWriteArrayList<String>()
        val bridge = ProviderBridgeServer(
            proxyUrl = { "http://127.0.0.1:1" },
            logger = { level, message -> logs += "$level $message" },
        )
        bridge.updateProviders(
            listOf(
                CustomModelProvider(
                    id = "anthropic",
                    name = "Anthropic Claude",
                    baseUrl = "http://127.0.0.1:${upstream.port}",
                    apiKey = "bridge-secret-key",
                    models = listOf("claude-sonnet-5-6"),
                    format = ProviderFormat.ANTHROPIC,
                ),
            ),
        )
        bridge.ensureStarted()
        try {
            val request = """
                {"model":"claude-sonnet-5-6","stream":true,"input":[
                  {"type":"message","role":"developer","content":[{"type":"input_text","text":"sys"}]},
                  {"type":"message","role":"user","content":[{"type":"input_text","text":"hi"}]}
                ],"tools":[],"tool_choice":"auto","parallel_tool_calls":true}
            """.trimIndent()
            val (code, responseText) = post("http://127.0.0.1:${bridge.port}/proxy/anthropic/responses", "bridge-secret-key", request)
            assertEquals(200, code)
            val events = parseSsePayloads(responseText.toByteArray())
            val completed = events.last()
            assertEquals("response.completed", completed.strVal("type"))
            val doneMessage = events.filter { it.strVal("type") == "response.output_item.done" }
                .mapNotNull { it["item"] as? JsonObject }
                .first { it.strVal("type") == "message" }
            assertEquals("Hello from mock", ((doneMessage.arrVal("content")!![0]) as JsonObject).strVal("text"))

            assertTrue(upstream.requestLine.startsWith("POST /v1/messages "))
            assertEquals("bridge-secret-key", upstream.headers["x-api-key"])
            assertEquals("2023-06-01", upstream.headers["anthropic-version"])
            assertTrue(upstream.headers["content-type"].orEmpty().startsWith("application/json"))
            val upstreamBody = parseObj(upstream.body)
            assertEquals("claude-sonnet-5-6", upstreamBody.strVal("model"))
            assertEquals("sys", upstreamBody.strVal("system"))
            val messages = upstreamBody.arrVal("messages")!!
            assertEquals(1, messages.size)
            assertEquals("hi", (((messages[0] as JsonObject).arrVal("content")!![0]) as JsonObject).strVal("text"))
            assertTrue(logs.none { it.contains("bridge-secret-key") })
            assertTrue(logs.any { it.contains("Bridge request provider=anthropic") })

            // Wrong bearer token is rejected locally; upstream is not needed anymore.
            val (unauthorizedCode, unauthorizedBody) = post("http://127.0.0.1:${bridge.port}/proxy/anthropic/responses", "wrong-key", request)
            assertEquals(401, unauthorizedCode)
            assertTrue(unauthorizedBody.contains("Invalid API key"))
        } finally {
            bridge.stop()
            upstream.close()
        }
    }

    @Test
    fun forwards_chat_completions_request_and_handles_unknown_provider() {
        val sse = "data: {\"choices\":[{\"delta\":{\"content\":\"chat ok\"},\"finish_reason\":\"stop\"}]}\n\ndata: [DONE]\n\n"
        val upstream = FakeUpstream(responseBody = sse)
        val bridge = ProviderBridgeServer()
        bridge.updateProviders(
            listOf(
                CustomModelProvider(
                    id = "gemini",
                    name = "Google Gemini",
                    baseUrl = "http://127.0.0.1:${upstream.port}/v1beta/openai",
                    apiKey = "chat-key",
                    models = listOf("gemini-3.5-flash"),
                    format = ProviderFormat.OPENAI_CHAT,
                ),
            ),
        )
        bridge.ensureStarted()
        try {
            val request = """{"model":"gemini-3.5-flash","stream":true,"input":[{"type":"message","role":"user","content":"hi"}],"reasoning":{"effort":"medium"}}"""
            val (code, responseText) = post("http://127.0.0.1:${bridge.port}/proxy/gemini/responses", "chat-key", request)
            assertEquals(200, code)
            val events = parseSsePayloads(responseText.toByteArray())
            assertEquals("response.completed", events.last().strVal("type"))
            val doneMessage = events.filter { it.strVal("type") == "response.output_item.done" }
                .mapNotNull { it["item"] as? JsonObject }
                .first { it.strVal("type") == "message" }
            assertEquals("chat ok", ((doneMessage.arrVal("content")!![0]) as JsonObject).strVal("text"))
            assertTrue(upstream.requestLine.startsWith("POST /v1beta/openai/chat/completions "))
            assertEquals("Bearer chat-key", upstream.headers["authorization"])
            assertEquals("medium", parseObj(upstream.body).strVal("reasoning_effort"))

            val (missingCode, _) = post("http://127.0.0.1:${bridge.port}/proxy/missing/responses", "chat-key", request)
            assertEquals(404, missingCode)
        } finally {
            bridge.stop()
            upstream.close()
        }
    }

    @Test
    fun upstream_http_errors_are_forwarded_with_key_redacted() {
        val upstream = FakeUpstream(
            status = 429,
            contentType = "application/json",
            responseBody = """{"error":{"message":"rate limited for bridge-secret-key","type":"rate_limit_error"}}""",
        )
        val logs = CopyOnWriteArrayList<String>()
        val bridge = ProviderBridgeServer(logger = { level, message -> logs += "$level $message" })
        bridge.updateProviders(
            listOf(
                CustomModelProvider(
                    id = "anthropic",
                    name = "Anthropic Claude",
                    baseUrl = "http://127.0.0.1:${upstream.port}",
                    apiKey = "bridge-secret-key",
                    models = listOf("claude-sonnet-5-6"),
                    format = ProviderFormat.ANTHROPIC,
                ),
            ),
        )
        bridge.ensureStarted()
        try {
            val request = """{"model":"claude-sonnet-5-6","input":[{"type":"message","role":"user","content":"hi"}]}"""
            val (code, body) = post("http://127.0.0.1:${bridge.port}/proxy/anthropic/responses", "bridge-secret-key", request)
            assertEquals(429, code)
            assertTrue(body.contains("rate limited"))
            assertFalse(body.contains("bridge-secret-key"))
            assertTrue(body.contains("[redacted]"))
            assertTrue(logs.none { it.contains("bridge-secret-key") })
            assertNotNull(parseObj(body).objVal("error")?.strVal("message"))
        } finally {
            bridge.stop()
            upstream.close()
        }
    }
}
