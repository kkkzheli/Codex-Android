// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.phone

import java.io.File

/**
 * Installs the `kzlphoneuse` MCP server into the rootfs Codex home:
 *  - /root/.codex/kzlphoneuse_mcp.py  (stdlib-only stdio MCP server that forwards to PhoneBridgeServer)
 *  - /root/.codex/config.toml         (managed [mcp_servers.kzlphoneuse] section, other user config preserved)
 *  - /root/.codex/AGENTS.md           (global guidance telling the model to use the phone tools)
 */
object AndroidPhoneMcp {
    const val SERVER_NAME = "kzlphoneuse"
    const val SCRIPT_NAME = "kzlphoneuse_mcp.py"
    private const val CONFIG_BEGIN = "# kkkzheli-android-phone begin"
    private const val CONFIG_END = "# kkkzheli-android-phone end"
    private const val AGENTS_BEGIN = "<!-- kkkzheli-android-phone begin -->"
    private const val AGENTS_END = "<!-- kkkzheli-android-phone end -->"

    fun codexDir(rootfs: File): File = File(rootfs, "root/.codex")

    fun install(rootfs: File, port: Int, token: String): Result<Unit> = runCatching {
        require(port in 1..65535) { "invalid bridge port" }
        require(token.isNotBlank() && token.none { it.isWhitespace() || it == '"' || it == '\\' }) { "invalid bridge token" }
        val dir = codexDir(rootfs)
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
## Phone use (kzlphoneuse MCP server)

You are running inside an Android app on the user's own phone. The `kzlphoneuse` MCP server
(`mcp__kzlphoneuse__*` tools) directly controls THIS phone. Always use it when the user asks to
control the phone, open a browser or website, open an app, operate an app (tap / type / scroll),
check the clipboard, share text, or open Android settings.

Launch and navigation:
- `open_url` - open a URL in the phone's default browser. Use it for requests like "打开浏览器访问 baidu.com", "open example.com in the browser", "在手机上打开某个网页".
- `search_web` - run a web search in the phone's browser.
- `open_app` - launch an installed app by name (Chinese or English label) or package name. Call `list_apps` first if unsure of the exact name.
- `go_home` - return to the home screen.
- `back` - press the Android back button.
- `recents` - open the recent-apps overview.
- `open_settings` - open Android settings (wifi, bluetooth, apps, display, sound, battery, location, accessibility).

Operating the screen (requires the accessibility service; use `accessibility_status` to check):
- `read_screen` - dump the current screen's UI hierarchy as text (labels, classes, bounds, clickable/scrollable flags) to find what to act on.
- `tap` - tap a pixel coordinate. Read `read_screen` first, then tap the center of the target element.
- `long_press` - long-press a pixel coordinate.
- `swipe` - swipe from (x1,y1) to (x2,y2) to scroll or drag.
- `type_text` - type text into the currently focused field.
- `accessibility_status` - returns `enabled: true/false`. If false, call `open_accessibility_settings` to jump to the system Accessibility settings and ask the user to enable "Codex", then call `accessibility_status` again.

Clipboard / share:
- `get_clipboard` / `set_clipboard` - read or write the phone clipboard.
- `share_text` - open the Android share sheet with the given text.

Image generation:
- `image_capability` - check whether the current text model/provider can generate images (only OpenAI GPT models can; custom text-only providers like DeepSeek cannot). Call this FIRST whenever the user asks to draw/generate an image.
- `generate_image` - generate a picture with OpenAI's built-in GPT Image 2.6 model (`gpt-image-2.6-sunburst` by default, `gpt-image-2.6-flare` for speed) using the signed-in ChatGPT account. Only call it when `image_capability` returns `supported: true`; it also re-checks and returns a clear error if the current model cannot generate images (in that case tell the user to switch to a GPT model such as gpt-6-luna, do not pretend you drew it). Pass `prompt` (describe the image in detail), optional `size` (e.g. 1024x1024, 1536x1024), `quality`, `background` and `model`. The image is saved under `/root/workspace/generated/` and shown inline in the chat as a tool result card. Never claim you cannot generate images when a GPT model is active.

Important:
- When the user wants something opened or done on their phone, call the `kzlphoneuse` tool directly; do not just describe steps and do not claim you cannot control the phone.
- The cloud `browser_use` plugin (`mcp__codex_apps__browser_use_*`) drives a remote cloud browser, NOT the phone. Prefer `kzlphoneuse.open_url` / `search_web` for anything on the user's phone. If the user explicitly asks for Browser Use and the tool returns an authorization error, tell them to open `/mcp` in the app and tap the re-auth button next to `codex_apps`.
- To read web page contents from the phone's network, use `curl` or `python3` in the shell.
""".trimIndent()

    val TOOL_SCRIPT: String = """
#!/usr/bin/env python3
# © 2026 kkkzheli — Codex for Android (kkkzheli)
# Minimal stdio MCP server that forwards kzlphoneuse tools to the Android PhoneBridgeServer.
import json
import os
import sys
import urllib.parse

PROTOCOL_VERSION = "2025-06-18"
SERVER_INFO = {"name": "kzlphoneuse", "version": "1.1.0"}

TOOLS = [
    {
        "name": "open_url",
        "description": "Open a web URL in the phone's default browser (Adb/Intent ACTION_VIEW). Use this to open websites the user asks for.",
        "inputSchema": {
            "type": "object",
            "properties": {"url": {"type": "string", "description": "http(s) URL, e.g. https://www.baidu.com"}},
            "required": ["url"],
        },
    },
    {
        "name": "search_web",
        "description": "Search the web in the phone's default browser (Bing search results page).",
        "inputSchema": {
            "type": "object",
            "properties": {"query": {"type": "string", "description": "search keywords"}},
            "required": ["query"],
        },
    },
    {
        "name": "open_app",
        "description": "Launch an installed app on the phone by display name (Chinese or English) or package name. Returns candidates if no app matches.",
        "inputSchema": {
            "type": "object",
            "properties": {"query": {"type": "string", "description": "app name or package name, e.g. 微信, Chrome, com.android.settings"}},
            "required": ["query"],
        },
    },
    {
        "name": "list_apps",
        "description": "List launchable apps installed on the phone (label and package name).",
        "inputSchema": {"type": "object", "properties": {}},
    },
    {
        "name": "go_home",
        "description": "Go to the phone's home screen.",
        "inputSchema": {"type": "object", "properties": {}},
    },
    {
        "name": "get_clipboard",
        "description": "Read the current text from the phone's clipboard.",
        "inputSchema": {"type": "object", "properties": {}},
    },
    {
        "name": "set_clipboard",
        "description": "Copy text to the phone's clipboard.",
        "inputSchema": {
            "type": "object",
            "properties": {"text": {"type": "string", "description": "text to copy"}},
            "required": ["text"],
        },
    },
    {
        "name": "share_text",
        "description": "Open the Android share sheet with the given text.",
        "inputSchema": {
            "type": "object",
            "properties": {"text": {"type": "string", "description": "text to share"}},
            "required": ["text"],
        },
    },
    {
        "name": "open_settings",
        "description": "Open Android Settings to a section: wifi, bluetooth, apps, display, sound, battery, location, accessibility, or the main settings page.",
        "inputSchema": {
            "type": "object",
            "properties": {"section": {"type": "string", "description": "settings section, e.g. wifi"}},
        },
    },
    {
        "name": "tap",
        "description": "Tap the screen at a pixel coordinate. Use read_screen first to find the element's bounds, then tap its center.",
        "inputSchema": {
            "type": "object",
            "properties": {"x": {"type": "number", "description": "x pixel coordinate"}, "y": {"type": "number", "description": "y pixel coordinate"}},
            "required": ["x", "y"],
        },
    },
    {
        "name": "long_press",
        "description": "Long-press the screen at a pixel coordinate.",
        "inputSchema": {
            "type": "object",
            "properties": {"x": {"type": "number"}, "y": {"type": "number"}},
            "required": ["x", "y"],
        },
    },
    {
        "name": "swipe",
        "description": "Swipe from (x1,y1) to (x2,y2) to scroll or drag, with an optional duration in milliseconds.",
        "inputSchema": {
            "type": "object",
            "properties": {"x1": {"type": "number"}, "y1": {"type": "number"}, "x2": {"type": "number"}, "y2": {"type": "number"}, "duration_ms": {"type": "number"}},
            "required": ["x1", "y1", "x2", "y2"],
        },
    },
    {
        "name": "type_text",
        "description": "Type text into the currently focused text field.",
        "inputSchema": {
            "type": "object",
            "properties": {"text": {"type": "string", "description": "text to type"}},
            "required": ["text"],
        },
    },
    {
        "name": "back",
        "description": "Press the Android back button.",
        "inputSchema": {"type": "object", "properties": {}},
    },
    {
        "name": "recents",
        "description": "Open the Android recent-apps overview.",
        "inputSchema": {"type": "object", "properties": {}},
    },
    {
        "name": "read_screen",
        "description": "Dump the on-screen UI hierarchy as text (element labels, classes, bounds, clickable/scrollable flags) so you can decide where to tap.",
        "inputSchema": {
            "type": "object",
            "properties": {"max_nodes": {"type": "number", "description": "max nodes to return, default 160"}},
        },
    },
    {
        "name": "accessibility_status",
        "description": "Check whether the accessibility service is enabled (required for tap / type_text / swipe / read_screen).",
        "inputSchema": {"type": "object", "properties": {}},
    },
    {
        "name": "open_accessibility_settings",
        "description": "Open the system Accessibility settings page so the user can enable Codex. Call this when accessibility_status returns enabled=false.",
        "inputSchema": {"type": "object", "properties": {}},
    },
    {
        "name": "image_capability",
        "description": "Check whether the currently selected model/provider can generate images (requires an OpenAI GPT model). Call this before generate_image or when the user asks to draw something.",
        "inputSchema": {"type": "object", "properties": {}},
    },
    {
        "name": "generate_image",
        "description": "Generate an image with OpenAI's built-in GPT Image 2.6 model (gpt-image-2.6-sunburst, or gpt-image-2.6-flare for speed) using the signed-in ChatGPT account. Requires a GPT model as the current model; check image_capability first. Use this whenever the user asks to draw, paint, or generate a picture. The image is saved into the workspace and returned as an image.",
        "inputSchema": {
            "type": "object",
            "properties": {
                "prompt": {"type": "string", "description": "detailed description of the image to generate"},
                "model": {"type": "string", "description": "optional: gpt-image-2.6-sunburst (default, quality) or gpt-image-2.6-flare (fast)"},
                "size": {"type": "string", "description": "optional size, e.g. 1024x1024, 1536x1024, 1024x1536, auto"},
                "quality": {"type": "string", "description": "optional: auto, low, medium, high, xhigh, max"},
                "background": {"type": "string", "description": "optional: opaque (default) or transparent"},
            },
            "required": ["prompt"],
        },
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
        return {"content": [{"type": "text", "text": "unknown kzlphoneuse tool: %s" % name}], "isError": True}
    try:
        timeout = 180 if name == "generate_image" else 25
        out = _call_bridge(name, args, timeout)
        if name == "generate_image" and isinstance(out, dict):
            out.pop("image_base64", None)
        text = json.dumps(out, ensure_ascii=False)
        is_err = isinstance(out, dict) and out.get("ok") is False
        return {"content": [{"type": "text", "text": text}], "isError": is_err}
    except Exception as exc:
        return {"content": [{"type": "text", "text": "kzlphoneuse bridge error: %s" % exc}], "isError": True}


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
