// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.dive

import java.io.File

/**
 * Installs the built-in `kzldive` MCP server (realtime realtime voice + screen loop)
 * into the rootfs Codex home:
 *  - /root/.codex/kzldive_mcp.py  (stdlib-only stdio MCP server forwarding to PhoneBridgeServer)
 *  - /root/.codex/config.toml     (managed [mcp_servers.kzldive] section)
 *  - /root/.codex/AGENTS.md       (guidance for the continuous listen/act loop)
 */
object KzlDiveMcp {
    const val SERVER_NAME = "kzldive"
    const val SCRIPT_NAME = "kzldive_mcp.py"
    private const val CONFIG_BEGIN = "# kkkzheli-kzldive begin"
    private const val CONFIG_END = "# kkkzheli-kzldive end"
    private const val AGENTS_BEGIN = "<!-- kkkzheli-kzldive begin -->"
    private const val AGENTS_END = "<!-- kkkzheli-kzldive end -->"

    fun install(rootfs: File, port: Int, token: String): Result<Unit> = runCatching {
        require(port in 1..65535) { "invalid bridge port" }
        require(token.isNotBlank() && token.none { it.isWhitespace() || it == '"' || it == '\\' }) { "invalid bridge token" }
        val dir = File(rootfs, "root/.codex")
        if (!dir.isDirectory && !dir.mkdirs()) error("cannot create ${dir.absolutePath}")
        File(dir, SCRIPT_NAME).writeText(TOOL_SCRIPT, Charsets.UTF_8)

        val configFile = File(dir, "config.toml")
        val existingConfig = if (configFile.isFile) runCatching { configFile.readText(Charsets.UTF_8) }.getOrNull() else null
        configFile.writeText(mergeConfig(existingConfig, port, token), Charsets.UTF_8)

        val agentsFile = File(dir, "AGENTS.md")
        val existingAgents = if (agentsFile.isFile) runCatching { agentsFile.readText(Charsets.UTF_8) }.getOrNull() else null
        agentsFile.writeText(mergeAgents(existingAgents), Charsets.UTF_8)
    }

    fun mergeConfig(existing: String?, port: Int, token: String): String {
        val block = buildString {
            append(CONFIG_BEGIN).append('\n')
            append("[mcp_servers.$SERVER_NAME]\n")
            append("command = \"/usr/bin/python3\"\n")
            append("args = [\"/root/.codex/$SCRIPT_NAME\"]\n")
            append("startup_timeout_sec = 20\n")
            append("tool_timeout_sec = 60\n")
            append("[mcp_servers.$SERVER_NAME.env]\n")
            append("ANDROID_PHONE_BRIDGE = \"http://127.0.0.1:$port\"\n")
            append("ANDROID_PHONE_TOKEN = \"$token\"\n")
            append(CONFIG_END).append('\n')
        }
        val base = stripBlock(existing, CONFIG_BEGIN, CONFIG_END)
        return if (base.isBlank()) block else base.trimEnd() + "\n\n" + block
    }

    fun mergeAgents(existing: String?): String {
        val block = buildString {
            append(AGENTS_BEGIN).append('\n')
            append(AGENTS_GUIDANCE.trim()).append('\n')
            append(AGENTS_END).append('\n')
        }
        val base = stripBlock(existing, AGENTS_BEGIN, AGENTS_END)
        return if (base.isBlank()) block else base.trimEnd() + "\n\n" + block
    }

    private fun stripBlock(existing: String?, begin: String, end: String): String {
        if (existing == null) return ""
        val start = existing.indexOf(begin)
        if (start < 0) return existing
        val endIdx = existing.indexOf(end, start)
        if (endIdx < 0) return existing.substring(0, start)
        var after = endIdx + end.length
        while (after < existing.length && (existing[after] == '\r' || existing[after] == '\n')) after++
        return existing.substring(0, start) + existing.substring(after)
    }

    val AGENTS_GUIDANCE: String = """
## Realtime phone control (kzldive MCP server + kzlphoneuse)

`kzldive` is a realtime realtime loop: a foreground service continuously listens to the
microphone and the screen. Use it when the user asks to start realtime listening / hands-free /
voice-controlled phone operation ("实时监听", "实时操控", "realtime", "kzldive", "语音操作手机").

Lifecycle:
1. Call `kzldive.start_session`. The app shows the system screen-capture consent dialog; the
   call waits up to ~25s for the user to approve. If the result has `active: false` /
   `needs_consent: true`, tell the user to approve the screen recording dialog in the app and
   call `kzldive.status` before continuing. If an error mentions microphone permission, ask the
   user to grant it.
2. While `kzldive.status` reports `active: true`, run a continuous loop:
   - Call `kzldive.next_event` with `after_id` = the last event id you received (start with 0)
     and `timeout_ms` 20000. It long-polls and returns `{ "event": {id,type,text,...} }` or
     `event: null` on timeout. On `event: null`, just call `kzldive.next_event` again.
   - On a `voice` event, that `text` is the user's spoken command. Perform it on the phone using
     `kzlphoneuse.*` tools: `kzlphoneuse.read_screen` (text UI tree), `kzldive.get_frame`
     (latest screenshot image), then `kzlphoneuse.tap` / `long_press` / `swipe` / `type_text` /
     `back` / `recents` / `open_app` / `open_url`. Check the result with `read_screen` /
     `get_frame` and fix mistakes.
   - On `voice_error`, tell the user briefly what failed and keep listening.
   - If the spoken command says 停止 / 退出 / stop listening, or a command clearly asks to stop,
     call `kzldive.stop_session` and finish with a short summary.
3. Never end your turn while `kzldive` is still active unless the user asked to stop; the user
   expects continuous listening and real-time action. If the user explicitly says stop, call
   `stop_session` immediately.
4. `kzldive.get_frame` returns the latest screen frame (image + JSON with path/dimensions); if
   image content is not visible to you, use `kzlphoneuse.read_screen` or tell the user.

Other tools: `kzldive.status` (active, frame time, event count, last error), `kzldive.stop_session`.
""".trimIndent()

    val TOOL_SCRIPT: String = """
#!/usr/bin/env python3
# © 2026 kkkzheli — Codex for Android (kkkzheli)
# Minimal stdio MCP server that forwards kzldive tools to the Android PhoneBridgeServer.
import json
import os
import sys
import urllib.parse

PROTOCOL_VERSION = "2025-06-18"
SERVER_INFO = {"name": "kzldive", "version": "1.0.0"}

TOOLS = [
    {
        "name": "start_session",
        "description": "Start kzldive realtime listening: continuously captures screen frames and microphone speech, transcribing each utterance into events. The app shows a system screen-capture consent dialog; waits up to ~25s for the user to approve.",
        "inputSchema": {"type": "object", "properties": {}},
    },
    {
        "name": "stop_session",
        "description": "Stop the kzldive realtime listening service.",
        "inputSchema": {"type": "object", "properties": {}},
    },
    {
        "name": "status",
        "description": "Return kzldive status: active, latest frame time, event count, last error, accessibility bound.",
        "inputSchema": {"type": "object", "properties": {}},
    },
    {
        "name": "next_event",
        "description": "Long-poll for the next voice event with id > after_id. Returns event {id,type,text,timestamp_ms} for a spoken command (type=voice) or voice_error, or event=null after timeout. Call repeatedly in a loop while the session is active.",
        "inputSchema": {
            "type": "object",
            "properties": {
                "after_id": {"type": "number", "description": "last processed event id; start with 0"},
                "timeout_ms": {"type": "number", "description": "long-poll timeout, default 20000, max 30000"},
            },
        },
    },
    {
        "name": "get_frame",
        "description": "Get the latest screen frame captured by kzldive (JPEG image + JSON with path and timestamp). Use it to see what is currently on screen before deciding where to tap.",
        "inputSchema": {"type": "object", "properties": {}},
    },
]


def _bridge_base():
    base = (os.environ.get("ANDROID_PHONE_BRIDGE") or "").strip()
    token = (os.environ.get("ANDROID_PHONE_TOKEN") or "").strip()
    if not base or not token:
        raise RuntimeError("ANDROID_PHONE_BRIDGE / ANDROID_PHONE_TOKEN not set")
    return base.rstrip("/"), token


def _call_bridge(tool, args, timeout=25):
    import http.client

    base, token = _bridge_base()
    parsed = urllib.parse.urlparse(base)
    host = parsed.hostname or "127.0.0.1"
    port = parsed.port or 80
    body = json.dumps(args if isinstance(args, dict) else {}, ensure_ascii=False).encode("utf-8")
    conn = http.client.HTTPConnection(host, port, timeout=timeout)
    try:
        conn.request(
            "POST",
            "/tool/" + tool,
            body=body,
            headers={
                "Content-Type": "application/json; charset=utf-8",
                "Content-Length": str(len(body)),
                "X-Phone-Token": token,
            },
        )
        resp = conn.getresponse()
        raw = resp.read().decode("utf-8", "replace")
    finally:
        try:
            conn.close()
        except Exception:
            pass
    try:
        data = json.loads(raw)
    except Exception:
        data = {"ok": resp.status == 200, "status": resp.status, "raw": raw}
    if isinstance(data, dict) and resp.status >= 400 and "ok" not in data:
        data["ok"] = False
    return data


def _handle_tools_call(params):
    name = params.get("name")
    args = params.get("arguments") or {}
    known = {t["name"] for t in TOOLS}
    if name not in known:
        return {"content": [{"type": "text", "text": "unknown kzldive tool: %s" % name}], "isError": True}
    bridge_tools = {
        "start_session": "kzldive_request_start",
        "stop_session": "kzldive_stop",
        "status": "kzldive_status",
        "next_event": "kzldive_next_event",
        "get_frame": "kzldive_get_frame",
    }
    try:
        timeout = 25
        if name == "start_session":
            timeout = 40
        elif name == "next_event":
            try:
                wait_ms = int(args.get("timeout_ms") or 20000)
            except Exception:
                wait_ms = 20000
            wait_ms = max(0, min(30000, wait_ms))
            args = dict(args)
            args["timeout_ms"] = wait_ms
            timeout = wait_ms / 1000.0 + 15
        out = _call_bridge(bridge_tools.get(name, name), args, timeout)
        b64 = None
        if name == "get_frame" and isinstance(out, dict):
            b64 = out.pop("image_base64", None)
        text = json.dumps(out, ensure_ascii=False)
        is_err = isinstance(out, dict) and out.get("ok") is False
        content = [{"type": "text", "text": text}]
        # Keep the MCP response line under Codex's 64 KiB stdio limit; large frames fall back
        # to the saved path (the model can still use kzlphoneuse.read_screen).
        if b64 and len(b64) <= 52000:
            content.append({"type": "image", "data": b64, "mimeType": out.get("mime_type") or "image/jpeg"})
        return {"content": content, "isError": is_err}
    except Exception as exc:
        return {"content": [{"type": "text", "text": "kzldive bridge error: %s" % exc}], "isError": True}


def _handle(msg):
    method = msg.get("method")
    params = msg.get("params") or {}
    if method == "initialize":
        version = params.get("protocolVersion") if isinstance(params, dict) else None
        return {
            "protocolVersion": version or PROTOCOL_VERSION,
            "capabilities": {"tools": {"listChanged": False}},
            "serverInfo": SERVER_INFO,
        }
    if method == "ping":
        return {}
    if method == "tools/list":
        return {"tools": TOOLS}
    if method == "tools/call":
        return _handle_tools_call(params if isinstance(params, dict) else {})
    if method in ("resources/list", "prompts/list"):
        key = "resources" if method.startswith("resources") else "prompts"
        return {key: []}
    raise LookupError(method)


def main():
    for raw in sys.stdin:
        line = raw.strip()
        if not line:
            continue
        try:
            msg = json.loads(line)
        except Exception:
            continue
        if not isinstance(msg, dict):
            continue
        mid = msg.get("id")
        if mid is None:
            continue
        try:
            result = _handle(msg)
            reply = {"jsonrpc": "2.0", "id": mid, "result": result}
        except LookupError as exc:
            reply = {"jsonrpc": "2.0", "id": mid, "error": {"code": -32601, "message": "Method not found: %s" % exc}}
        except Exception as exc:
            reply = {"jsonrpc": "2.0", "id": mid, "error": {"code": -32603, "message": str(exc)}}
        try:
            sys.stdout.write(json.dumps(reply, ensure_ascii=False) + "\n")
            sys.stdout.flush()
        except Exception:
            return


if __name__ == "__main__":
    main()
""".trimIndent() + "\n"
}
