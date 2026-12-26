// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.bridge

import com.kkkzheli.codexandroid.providers.CustomModelProvider
import com.kkkzheli.codexandroid.providers.ModelProviders
import com.kkkzheli.codexandroid.providers.ProviderFormat
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.concurrent.Executors
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Loopback HTTP bridge for custom providers that do not speak the OpenAI Responses wire format.
 * Codex connects to http://127.0.0.1:<port>/proxy/<providerId>/responses with the provider API key
 * as bearer token; this server translates to Anthropic Messages or OpenAI-compatible Chat
 * Completions, streams the upstream SSE back as Codex Responses SSE, and keeps API keys local.
 */
class ProviderBridgeServer(
    private val proxyUrl: () -> String? = { null },
    private val logger: (level: String, message: String) -> Unit = { _, _ -> },
) {
    private val workers = Executors.newCachedThreadPool { r ->
        Thread(r, "provider-bridge-worker").apply { isDaemon = true }
    }

    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var providers: List<CustomModelProvider> = emptyList()

    @Volatile var port: Int = 0
        private set

    fun updateProviders(list: List<CustomModelProvider>) {
        providers = list.toList()
    }

    @Synchronized
    fun ensureStarted(): ProviderBridgeServer {
        if (serverSocket?.isClosed == false) return this
        val socket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        port = socket.localPort
        serverSocket = socket
        Thread({ acceptLoop(socket) }, "provider-bridge-accept").apply { isDaemon = true }.start()
        return this
    }

    @Synchronized
    fun stop() {
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    private fun acceptLoop(server: ServerSocket) {
        while (!server.isClosed) {
            val client = try {
                server.accept()
            } catch (_: Throwable) {
                break
            }
            workers.execute { handleConnection(client) }
        }
    }

    private data class RequestHead(val method: String, val path: String, val headers: Map<String, String>)

    private fun handleConnection(socket: Socket) {
        try {
            socket.soTimeout = 30_000
            val input = BufferedInputStream(socket.getInputStream())
            val output = socket.getOutputStream()
            val head = readHead(input) ?: return
            if (head.headers["expect"]?.equals("100-continue", ignoreCase = true) == true) {
                output.write("HTTP/1.1 100 Continue\r\n\r\n".toByteArray(Charsets.US_ASCII))
                output.flush()
            }
            val body = try {
                readBody(input, head.headers)
            } catch (t: Throwable) {
                writeJsonError(output, 413, t.message ?: "request body too large")
                return
            }
            val path = head.path.substringBefore('?')
            val segments = path.trim('/').split('/')
            if (head.method != "POST" || segments.size != 3 || segments[0] != "proxy" || segments[2] != "responses") {
                writeJsonError(output, 404, "Not found: ${head.method} $path")
                return
            }
            val providerId = runCatching { URLDecoder.decode(segments[1], "UTF-8") }.getOrDefault(segments[1])
            val provider = providers.firstOrNull { it.id == providerId }
            if (provider == null) {
                writeJsonError(output, 404, "Unknown provider: $providerId")
                return
            }
            if (provider.format == ProviderFormat.RESPONSES) {
                writeJsonError(output, 400, "Provider $providerId is configured for direct Responses, not bridging")
                return
            }
            if (!authorized(head.headers["authorization"], provider.apiKey)) {
                logger("WARN", "Bridge rejected request for provider=$providerId: invalid API key")
                writeJsonError(output, 401, "Invalid API key for provider ${provider.name}")
                return
            }
            val request = runCatching {
                Json.parseToJsonElement(body) as? JsonObject
            }.getOrNull()
            if (request == null) {
                writeJsonError(output, 400, "Request body must be a JSON object")
                return
            }
            forward(provider, request, output)
        } catch (t: Throwable) {
            logger("WARN", "Bridge connection error: ${t.javaClass.simpleName}: ${t.message.orEmpty().take(300)}")
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun forward(provider: CustomModelProvider, request: JsonObject, output: OutputStream) {
        val model = request.str("model").orEmpty()
        val tools = ToolAliasTable(request["tools"] as? JsonArray)
        val upstreamBody = when (provider.format) {
            ProviderFormat.ANTHROPIC -> AnthropicBridge.buildRequest(request, tools)
            ProviderFormat.OPENAI_CHAT -> ChatCompletionsBridge.buildRequest(request, tools)
            ProviderFormat.RESPONSES -> return
        }
        val url = when (provider.format) {
            ProviderFormat.ANTHROPIC -> AnthropicBridge.endpoint(provider.baseUrl)
            ProviderFormat.OPENAI_CHAT -> ChatCompletionsBridge.endpoint(provider.baseUrl)
            ProviderFormat.RESPONSES -> provider.baseUrl
        }
        logger(
            "INFO",
            "Bridge request provider=${provider.id} format=${provider.format.storageKey} model=$model input=${(request["input"] as? JsonArray)?.size ?: 0} tools=${tools.aliases.size}",
        )
        val connection = try {
            openUpstream(url, provider, upstreamBody.toString().toByteArray(Charsets.UTF_8))
        } catch (t: Throwable) {
            val message = redact("Cannot reach ${provider.name}: ${t.message ?: t.javaClass.simpleName}", provider.apiKey)
            logger("WARN", "Bridge upstream connection failed provider=${provider.id}: ${t.javaClass.simpleName}: ${t.message.orEmpty().take(300)}")
            writeJsonError(output, 502, message)
            return
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) {
                val errorText = runCatching {
                    val stream = connection.errorStream ?: connection.inputStream
                    if (stream == null) "" else String(stream.readBounded(1_000_000), Charsets.UTF_8)
                }.getOrDefault("")
                val parsed = runCatching { Json.parseToJsonElement(errorText) }.getOrNull()
                val rawMessage = extractErrorMessage(parsed)
                    ?: errorText.trim().takeIf { it.isNotEmpty() }
                    ?: "HTTP $status from ${provider.name}"
                val message = redact(rawMessage, provider.apiKey)
                logger("WARN", "Bridge upstream error provider=${provider.id} status=$status: ${message.replace(Regex("\\s+"), " ").take(400)}")
                writeJsonError(output, if (status in 400..599) status else 502, message)
                return
            }
            writeSseHead(output)
            val writer = ResponsesStreamWriter(output)
            try {
                val reader = SseReader(connection.inputStream)
                when (provider.format) {
                    ProviderFormat.ANTHROPIC -> {
                        val translator = AnthropicBridge.translator(writer, tools, model)
                        while (true) {
                            val frame = reader.next() ?: break
                            translator.onFrame(frame)
                        }
                        translator.onEof()
                    }
                    ProviderFormat.OPENAI_CHAT -> {
                        val translator = ChatCompletionsBridge.translator(writer, tools, model)
                        while (true) {
                            val frame = reader.next() ?: break
                            translator.onFrame(frame)
                        }
                        translator.onEof()
                    }
                    ProviderFormat.RESPONSES -> Unit
                }
            } catch (t: Throwable) {
                val message = redact("Upstream stream interrupted: ${t.message ?: t.javaClass.simpleName}", provider.apiKey)
                logger("WARN", "Bridge stream error provider=${provider.id}: ${t.javaClass.simpleName}: ${t.message.orEmpty().take(300)}")
                runCatching { writer.failed(message) }
            }
            runCatching { output.flush() }
            logger("INFO", "Bridge stream finished provider=${provider.id} model=$model")
        } catch (t: Throwable) {
            val message = redact("Upstream request failed: ${t.message ?: t.javaClass.simpleName}", provider.apiKey)
            logger("WARN", "Bridge upstream failure provider=${provider.id}: ${t.javaClass.simpleName}: ${t.message.orEmpty().take(300)}")
            runCatching { writeJsonError(output, 502, message) }
        } finally {
            runCatching { connection.disconnect() }
        }
    }

    private fun openUpstream(url: String, provider: CustomModelProvider, body: ByteArray): HttpURLConnection {
        val host = runCatching { URI(url).host }.getOrNull()?.lowercase()
        val loopback = host == "127.0.0.1" || host == "localhost" || host == "::1" || host == "[::1]"
        val proxy = if (loopback) Proxy.NO_PROXY else parseProxy(proxyUrl())
        val connection = (URL(url).openConnection(proxy) as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 600_000
            doOutput = true
            instanceFollowRedirects = false
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "text/event-stream")
            setRequestProperty("User-Agent", "kkkzheli-codex-android-bridge")
            when (provider.format) {
                ProviderFormat.ANTHROPIC -> {
                    if (provider.apiKey.isNotBlank()) setRequestProperty("x-api-key", provider.apiKey)
                    setRequestProperty("anthropic-version", AnthropicBridge.ANTHROPIC_VERSION)
                }
                ProviderFormat.OPENAI_CHAT -> {
                    if (provider.apiKey.isNotBlank()) setRequestProperty("Authorization", "Bearer ${provider.apiKey}")
                }
                ProviderFormat.RESPONSES -> Unit
            }
            setFixedLengthStreamingMode(body.size)
        }
        connection.outputStream.use { it.write(body) }
        return connection
    }

    private fun parseProxy(raw: String?): Proxy {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return Proxy.NO_PROXY
        return runCatching {
            val uri = URI(value)
            val host = uri.host ?: return Proxy.NO_PROXY
            val port = if (uri.port > 0) uri.port else 80
            Proxy(Proxy.Type.HTTP, InetSocketAddress(host, port))
        }.getOrDefault(Proxy.NO_PROXY)
    }

    private fun authorized(header: String?, expected: String): Boolean {
        if (expected.isBlank()) return true
        val provided = header?.trim()?.takeIf { it.startsWith("Bearer ", ignoreCase = true) }
            ?.substring(7)?.trim().orEmpty()
        if (provided.isEmpty()) return false
        return MessageDigest.isEqual(provided.toByteArray(Charsets.UTF_8), expected.toByteArray(Charsets.UTF_8))
    }

    private fun redact(message: String, apiKey: String): String {
        if (apiKey.isBlank()) return message
        return message.replace(apiKey, "[redacted]")
    }

    private fun readHead(input: InputStream): RequestHead? {
        var total = 0
        fun readLine(): String? {
            val buffer = ByteArrayOutputStream()
            while (true) {
                val b = input.read()
                if (b < 0) return if (buffer.size() == 0) null else buffer.toString("ISO-8859-1")
                total++
                if (total > 65_536) return null
                if (b == '\n'.code) {
                    val bytes = buffer.toByteArray()
                    val len = if (bytes.isNotEmpty() && bytes.last() == '\r'.code.toByte()) bytes.size - 1 else bytes.size
                    return String(bytes, 0, len, Charsets.ISO_8859_1)
                }
                buffer.write(b)
            }
        }
        val requestLine = readLine()?.takeIf { it.isNotBlank() } ?: return null
        val parts = requestLine.split(' ')
        if (parts.size < 2) return null
        val headers = linkedMapOf<String, String>()
        while (true) {
            val line = readLine() ?: return null
            if (line.isEmpty()) break
            val colon = line.indexOf(':')
            if (colon > 0) headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
        }
        return RequestHead(parts[0].uppercase(), parts[1], headers)
    }

    private fun readBody(input: InputStream, headers: Map<String, String>): String {
        val maxBody = 64 * 1024 * 1024
        val transferEncoding = headers["transfer-encoding"]?.lowercase().orEmpty()
        if (transferEncoding.contains("chunked")) {
            val out = ByteArrayOutputStream()
            while (true) {
                val sizeLine = readCrlfLine(input) ?: break
                val size = sizeLine.substringBefore(';').trim().toLongOrNull(16) ?: throw IllegalArgumentException("invalid chunk size")
                if (size == 0L) {
                    while (true) {
                        val trailer = readCrlfLine(input) ?: break
                        if (trailer.isEmpty()) break
                    }
                    break
                }
                if (size < 0 || out.size() + size > maxBody) throw IllegalArgumentException("request body too large")
                val chunk = ByteArray(size.toInt())
                var read = 0
                while (read < chunk.size) {
                    val n = input.read(chunk, read, chunk.size - read)
                    if (n < 0) throw IllegalArgumentException("truncated chunked body")
                    read += n
                }
                out.write(chunk)
                readCrlfLine(input)
            }
            return out.toString("UTF-8")
        }
        val length = headers["content-length"]?.toLongOrNull() ?: 0L
        if (length < 0 || length > maxBody) throw IllegalArgumentException("request body too large")
        if (length == 0L) return ""
        val bytes = ByteArray(length.toInt())
        var read = 0
        while (read < bytes.size) {
            val n = input.read(bytes, read, bytes.size - read)
            if (n < 0) break
            read += n
        }
        return String(bytes, 0, read, Charsets.UTF_8)
    }

    private fun readCrlfLine(input: InputStream): String? {
        val buffer = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b < 0) return if (buffer.size() == 0) null else buffer.toString("ISO-8859-1")
            if (b == '\n'.code) {
                val bytes = buffer.toByteArray()
                val len = if (bytes.isNotEmpty() && bytes.last() == '\r'.code.toByte()) bytes.size - 1 else bytes.size
                return String(bytes, 0, len, Charsets.ISO_8859_1)
            }
            if (buffer.size() > 16_384) return null
            buffer.write(b)
        }
    }

    private fun InputStream.readBounded(limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (out.size() < limit) {
            val n = read(buffer, 0, minOf(buffer.size, limit - out.size()))
            if (n < 0) break
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    private fun writeSseHead(output: OutputStream) {
        val head = "HTTP/1.1 200 OK\r\n" +
            "Content-Type: text/event-stream; charset=utf-8\r\n" +
            "Cache-Control: no-cache\r\n" +
            "X-Accel-Buffering: no\r\n" +
            "Connection: close\r\n\r\n"
        output.write(head.toByteArray(Charsets.US_ASCII))
        output.flush()
    }

    private fun writeJsonError(output: OutputStream, status: Int, message: String) {
        runCatching {
            val body = buildString {
                append("{\"error\":{\"message\":")
                append(JsonPrimitive(message).toString())
                append(",\"type\":\"upstream_error\",\"code\":")
                append(JsonPrimitive("http_$status"))
                append("}}")
            }.toByteArray(Charsets.UTF_8)
            val head = "HTTP/1.1 $status ${statusText(status)}\r\n" +
                "Content-Type: application/json; charset=utf-8\r\n" +
                "Content-Length: ${body.size}\r\n" +
                "Connection: close\r\n\r\n"
            output.write(head.toByteArray(Charsets.US_ASCII))
            output.write(body)
            output.flush()
        }
    }

    private fun statusText(status: Int): String = when (status) {
        400 -> "Bad Request"
        401 -> "Unauthorized"
        403 -> "Forbidden"
        404 -> "Not Found"
        413 -> "Payload Too Large"
        429 -> "Too Many Requests"
        500 -> "Internal Server Error"
        502 -> "Bad Gateway"
        503 -> "Service Unavailable"
        504 -> "Gateway Timeout"
        else -> "Error"
    }
}
