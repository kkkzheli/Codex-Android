// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.app

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** How a slash command consumes a trailing argument. */
enum class SlashArgument { NONE, OPTIONAL, REQUIRED }

/** What selecting or sending a slash command should do. */
enum class SlashDispatch { Execute, OpenModelPicker, RequestArgument }

/** Desktop Codex slash commands, executed locally against the real engine / dialogs. */
enum class SlashCommand(
    val command: String,
    private val zhTitle: String,
    private val twTitle: String,
    private val enTitle: String,
    private val zhDesc: String,
    private val twDesc: String,
    private val enDesc: String,
    val argument: SlashArgument = SlashArgument.NONE,
) {
    MODEL("/model", "切换模型", "切換模型", "Switch model", "打开模型与推理强度选择", "開啟模型與推理強度選擇", "Open model and reasoning effort selection", SlashArgument.OPTIONAL),
    FAST("/fast", "加速模式", "加速模式", "Fast mode", "切换 Fast/Ultrafast 加速档位（取决于模型与账号）", "切換 Fast/Ultrafast 加速檔位（取決於模型與帳號）", "Toggle Fast/Ultrafast speed tier (depends on model and account)"),
    PLAN("/plan", "计划模式", "計畫模式", "Plan mode", "进入或退出原生计划模式（可附带说明并立即开始规划）", "進入或退出原生計畫模式（可附帶說明並立即開始規劃）", "Enter or leave native plan mode (optional note starts planning immediately)", SlashArgument.OPTIONAL),
    GOAL("/goal", "设置目标", "設定目標", "Set goal", "为当前对话设置持续目标：/goal 目标描述", "為目前對話設定持續目標：/goal 目標描述", "Set a persistent goal for this conversation: /goal <objective>", SlashArgument.REQUIRED),
    REVIEW("/review", "代码审查", "程式碼審查", "Code review", "审查未提交的更改、基础分支或指定提交", "審查未提交的變更、基礎分支或指定提交", "Review uncommitted changes, a base branch, or a commit"),
    COMPACT("/compact", "压缩上下文", "壓縮上下文", "Compact context", "总结当前对话以释放上下文空间", "總結目前對話以釋放上下文空間", "Summarize the conversation to free up context"),
    STATUS("/status", "会话状态", "會話狀態", "Session status", "查看线程 ID、上下文占用与额度", "檢視執行緒 ID、上下文佔用與額度", "View thread ID, context usage and quota"),
    USAGE("/usage", "剩余用量", "剩餘用量", "Remaining usage", "查看额度与 Token 统计", "檢視額度與 Token 統計", "View quota and token statistics"),
    MCP("/mcp", "MCP 服务", "MCP 服務", "MCP servers", "查看已连接的 MCP 服务与工具", "檢視已連線的 MCP 服務與工具", "View connected MCP servers and tools"),
    KZLDIVE("/kzldive", "实时监听 · 内置 MCP", "即時監聽 · 內建 MCP", "Live mode · built-in MCP", "kzldive 内置 MCP：持续监听麦克风并获取屏幕画面，用语音实时操控手机；再次输入可停止", "kzldive 內建 MCP：持續監聽麥克風並取得畫面，用語音即時操控手機；再次輸入可停止", "kzldive built-in MCP: continuously listen to the mic and capture the screen to control the phone by voice; run again to stop", SlashArgument.OPTIONAL),
    KZLPHONEUSE("/kzlphoneuse", "手机操控 · 内置 MCP", "手機操控 · 內建 MCP", "Phone use · built-in MCP", "kzlphoneuse 内置 MCP：无障碍点击、滑动、输入与读屏，直接操控本机 App；/kzlphoneuse 任务描述", "kzlphoneuse 內建 MCP：無障礙點擊、滑動、輸入與讀屏，直接操控本機 App；/kzlphoneuse 任務描述", "kzlphoneuse built-in MCP: accessibility tap, swipe, type and read screen to operate apps on this phone; /kzlphoneuse <task>", SlashArgument.REQUIRED),
    LOOP("/loop", "循环执行", "循環執行", "Loop", "按固定间隔重复执行提示或命令：/loop 5m 任务描述；/loop stop 停止；/loop status 查看", "按固定間隔重複執行提示或命令：/loop 5m 任務描述；/loop stop 停止；/loop status 查看", "Repeat a prompt or command on an interval: /loop 5m <prompt>; /loop stop; /loop status", SlashArgument.REQUIRED),
    SKILLS("/skills", "技能", "技能", "Skills", "查看、安装或创建 Codex 技能（skill）", "檢視、安裝或建立 Codex 技能（skill）", "View, install or create Codex skills"),
    INIT("/init", "初始化 AGENTS.md", "初始化 AGENTS.md", "Initialize AGENTS.md", "分析当前项目并生成或更新 AGENTS.md", "分析目前專案並產生或更新 AGENTS.md", "Analyze this project and generate or update AGENTS.md", SlashArgument.OPTIONAL),
    FORK("/fork", "分叉对话", "分叉對話", "Fork thread", "从当前对话创建分支线程，保留上下文继续尝试", "從目前對話建立分支執行緒，保留上下文繼續嘗試", "Fork the current conversation into a new branch thread"),
    DIFF("/diff", "查看更改", "檢視變更", "View changes", "总结当前工作区的 git 改动", "總結目前工作區的 git 變更", "Summarize uncommitted git changes in the workspace", SlashArgument.OPTIONAL),
    PERMISSIONS("/permissions", "权限模式", "權限模式", "Permissions", "切换审批 / 访问权限模式（手动 → 自动 → 完全访问）", "切換審批 / 存取權限模式（手動 → 自動 → 完全存取）", "Cycle the approval / access mode (manual → auto → full access)", SlashArgument.OPTIONAL),
    APPROVALS("/approvals", "审批策略", "審批策略", "Approvals", "切换审批策略（手动 → 自动 → 完全访问）", "切換審批策略（手動 → 自動 → 完全存取）", "Cycle the approval policy (manual → auto → full access)", SlashArgument.OPTIONAL),
    APPS("/apps", "云端应用", "雲端應用", "Cloud apps", "查看 ChatGPT 云端应用（codex_apps）在当前来源下的启用状态", "檢視 ChatGPT 雲端應用（codex_apps）在目前來源下的啟用狀態", "Show whether ChatGPT cloud apps (codex_apps) are enabled for the current provider"),
    COPY("/copy", "复制回复", "複製回覆", "Copy reply", "复制最后一条助手回复到剪贴板", "複製最後一則助手回覆到剪貼簿", "Copy the last assistant reply to the clipboard"),
    FEEDBACK("/feedback", "问题反馈", "問題回饋", "Feedback", "打开 GitHub 仓库的问题反馈页", "開啟 GitHub 倉庫的問題回饋頁", "Open the GitHub issues page for feedback"),
    PLUGINS("/plugins", "插件", "外掛", "Plugins", "查看已安装的插件", "檢視已安裝的外掛", "View installed plugins"),
    RESUME("/resume", "历史对话", "歷史對話", "Resume thread", "打开对话库，恢复之前的历史对话", "開啟對話庫，恢復之前的歷史對話", "Open the conversation library to resume a previous thread"),
    NEW("/new", "新对话", "新對話", "New chat", "开始一个新的 Codex 对话", "開始一個新的 Codex 對話", "Start a new Codex conversation"),
    CLEAR("/clear", "清空输入", "清空輸入", "Clear input", "清空输入框内容", "清空輸入框內容", "Clear the composer"),
    SETTINGS("/settings", "设置", "設定", "Settings", "打开设置", "開啟設定", "Open settings"),
    HELP("/help", "帮助", "說明", "Help", "查看可用斜杠命令", "檢視可用的斜線命令", "View available slash commands");

    val title: String get() = L10n.t(zhTitle, twTitle, enTitle)
    val description: String get() = L10n.t(zhDesc, twDesc, enDesc)

    /** The two built-in MCPs are highlighted with a distinct color in slash menus. */
    val isBuiltInMcp: Boolean get() = this == KZLDIVE || this == KZLPHONEUSE

    val acceptsArg: Boolean get() = argument != SlashArgument.NONE
    val requiresArgument: Boolean get() = argument == SlashArgument.REQUIRED

    /** Commands never insert text into the composer: they run, open a picker, or ask for an argument. */
    fun dispatchFor(arg: String): SlashDispatch = when {
        this == MODEL && arg.isBlank() -> SlashDispatch.OpenModelPicker
        requiresArgument && arg.isBlank() -> SlashDispatch.RequestArgument
        else -> SlashDispatch.Execute
    }

    fun argumentError(arg: String): String? {
        val trimmed = arg.trim()
        return when {
            requiresArgument && trimmed.isEmpty() ->
                L10n.t("请输入参数", "請輸入參數", "Enter a value")
            this == LOOP && trimmed.isNotEmpty() && LoopParser.parse(trimmed) is LoopAction.Invalid ->
                L10n.t(
                    "用法：/loop 5m 任务描述 · /loop stop · /loop status",
                    "用法：/loop 5m 任務描述 · /loop stop · /loop status",
                    "Usage: /loop 5m <prompt> · /loop stop · /loop status",
                )
            else -> null
        }
    }

    companion object {
        fun argumentError(command: SlashCommand, arg: String): String? = command.argumentError(arg)

        /** Returns the matching command for an input starting with "/", plus the trailing argument. */
        fun parse(input: String): Pair<SlashCommand, String>? {
            val trimmed = input.trimStart()
            if (!trimmed.startsWith("/")) return null
            // Full-width spaces (U+3000) and line breaks from mobile IMEs are token separators too.
            if (trimmed.contains('\n') || trimmed.contains('\r')) return null
            val token = trimmed.takeWhile { !it.isWhitespace() }
            val arg = trimmed.substring(token.length).trim()
            val cmd = entries.firstOrNull { it.command.equals(token, ignoreCase = true) } ?: return null
            return cmd to arg
        }

        /** Command text after the first whitespace run; used to keep typed args when picking from the palette. */
        fun argument(input: String): String {
            val trimmed = input.trimStart()
            val token = trimmed.takeWhile { !it.isWhitespace() }
            return trimmed.substring(token.length).trim()
        }

        /**
         * Commands to show in the composer palette for the current input. Exact/prefix matches
         * rank first, followed by matches anywhere inside the command name, ordered-character
         * subsequences, and finally out-of-order character matches.
         */
        fun matching(input: String): List<SlashCommand> {
            val trimmed = input.trimStart()
            if (!trimmed.startsWith("/") || trimmed.contains('\n')) return emptyList()
            val token = trimmed.takeWhile { !it.isWhitespace() }.lowercase()
            if (token.length < trimmed.length) {
                return entries.filter { it.command.lowercase() == token && it.acceptsArg }
            }
            val query = token.removePrefix("/")
            if (query.isEmpty()) return entries
            return entries
                .mapNotNull { cmd ->
                    val score = fuzzyScore(cmd.command.removePrefix("/"), query)
                    if (score > 0) cmd to score else null
                }
                .sortedWith(
                    compareByDescending<Pair<SlashCommand, Int>> { it.second }
                        .thenBy { it.first.ordinal },
                )
                .map { it.first }
        }

        /** Higher scores mean a closer match; 0 means the command does not match at all. */
        internal fun fuzzyScore(command: String, query: String): Int {
            val name = command.removePrefix("/").lowercase()
            val needle = query.removePrefix("/").lowercase()
            if (needle.isEmpty()) return 1
            if (name == needle) return 10_000
            if (name.startsWith(needle)) return 9_000
            val substringIndex = name.indexOf(needle)
            if (substringIndex >= 0) return 7_000 - substringIndex * 10
            var cursor = 0
            var gaps = 0
            var matched = true
            for (ch in needle) {
                val found = name.indexOf(ch, cursor)
                if (found < 0) {
                    matched = false
                    break
                }
                if (cursor > 0) gaps += found - cursor
                cursor = found + 1
            }
            if (matched) return 5_000 - gaps * 5
            // Unordered fallback: every typed character exists in the command, even if the
            // letters were entered out of order (e.g. "/zdk" -> "/kzldive").
            val remaining = name.toMutableList()
            for (ch in needle) {
                val index = remaining.indexOf(ch)
                if (index < 0) return 0
                remaining.removeAt(index)
            }
            return 3_000
        }
    }
}

data class McpServerEntry(
    val name: String,
    val authStatus: String,
    val tools: Int,
    val resources: Int,
    val runtimeStatus: String = "",
    val pluginId: String? = null,
)

/** Trims engine error strings, dropping raw HTML error pages (e.g. OAuth 405 responses) and limiting length. */
fun cleanMcpErrorMessage(message: String): String {
    val cut = listOf(message.indexOf("<!DOCTYPE", ignoreCase = true), message.indexOf("<html", ignoreCase = true))
        .filter { it > 0 }
        .minOrNull()
    val base = (if (cut != null) message.take(cut).trim().trimEnd(':', ' ', '-') + " (HTTP error)" else message)
        .replace(Regex("\\s+"), " ")
        .trim()
    return if (base.length > 300) base.take(300) + "…" else base
}

object McpParsing {
    fun parse(result: JsonObject): List<McpServerEntry> {
        val data = (result["data"] as? JsonArray) ?: (result["servers"] as? JsonArray) ?: return emptyList()
        return data.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val name = (obj["name"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            val auth = (obj["authStatus"] as? JsonPrimitive)?.contentOrNull
                ?: (obj["authStatus"] as? JsonObject)?.let { (it["type"] as? JsonPrimitive)?.contentOrNull }
                ?: ""
            val tools = when (val t = obj["tools"]) {
                is JsonArray -> t.size
                is JsonObject -> t.size
                else -> 0
            }
            val resources = (obj["resources"] as? JsonArray)?.size ?: 0
            val runtime = (obj["runtimeStatus"] as? JsonPrimitive)?.contentOrNull ?: ""
            val pluginId = (obj["pluginId"] as? JsonPrimitive)?.contentOrNull
            McpServerEntry(name, auth, tools, resources, runtime, pluginId)
        }
    }
}
