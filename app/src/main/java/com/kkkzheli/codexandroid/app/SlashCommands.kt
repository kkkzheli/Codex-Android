// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.app

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Desktop Codex slash commands, executed locally against the real engine / dialogs. */
enum class SlashCommand(
    val command: String,
    private val zhTitle: String,
    private val twTitle: String,
    private val enTitle: String,
    private val zhDesc: String,
    private val twDesc: String,
    private val enDesc: String,
    val takesArg: Boolean = false,
) {
    MODEL("/model", "切换模型", "切換模型", "Switch model", "打开模型与推理强度选择", "開啟模型與推理強度選擇", "Open model and reasoning effort selection"),
    PLAN("/plan", "计划模式", "計畫模式", "Plan mode", "让 Codex 先制定计划再执行（可附带说明）", "讓 Codex 先制定計畫再執行（可附帶說明）", "Have Codex plan before executing (optional note)"),
    GOAL("/goal", "设置目标", "設定目標", "Set goal", "为当前对话设置持续目标：/goal 目标描述", "為目前對話設定持續目標：/goal 目標描述", "Set a persistent goal for this conversation: /goal <objective>", takesArg = true),
    REVIEW("/review", "代码审查", "程式碼審查", "Code review", "审查未提交的更改、基础分支或指定提交", "審查未提交的變更、基礎分支或指定提交", "Review uncommitted changes, a base branch, or a commit"),
    COMPACT("/compact", "压缩上下文", "壓縮上下文", "Compact context", "总结当前对话以释放上下文空间", "總結目前對話以釋放上下文空間", "Summarize the conversation to free up context"),
    STATUS("/status", "会话状态", "會話狀態", "Session status", "查看线程 ID、上下文占用与额度", "檢視執行緒 ID、上下文佔用與額度", "View thread ID, context usage and quota"),
    USAGE("/usage", "剩余用量", "剩餘用量", "Remaining usage", "查看额度与 Token 统计", "檢視額度與 Token 統計", "View quota and token statistics"),
    MCP("/mcp", "MCP 服务", "MCP 服務", "MCP servers", "查看已连接的 MCP 服务与工具", "檢視已連線的 MCP 服務與工具", "View connected MCP servers and tools"),
    NEW("/new", "新对话", "新對話", "New chat", "开始一个新的 Codex 对话", "開始一個新的 Codex 對話", "Start a new Codex conversation"),
    CLEAR("/clear", "清空输入", "清空輸入", "Clear input", "清空输入框内容", "清空輸入框內容", "Clear the composer"),
    SETTINGS("/settings", "设置", "設定", "Settings", "打开设置", "開啟設定", "Open settings"),
    HELP("/help", "帮助", "說明", "Help", "查看可用斜杠命令", "檢視可用的斜線命令", "View available slash commands");

    val title: String get() = L10n.t(zhTitle, twTitle, enTitle)
    val description: String get() = L10n.t(zhDesc, twDesc, enDesc)

    companion object {
        /** Returns the matching command for an input starting with "/", plus the trailing argument. */
        fun parse(input: String): Pair<SlashCommand, String>? {
            val trimmed = input.trimStart()
            if (!trimmed.startsWith("/")) return null
            val token = trimmed.substringBefore(' ')
            val arg = trimmed.substringAfter(' ', "").trim()
            val cmd = entries.firstOrNull { it.command.equals(token, ignoreCase = true) } ?: return null
            return cmd to arg
        }

        /** Commands to show in the composer palette for the current input. */
        fun matching(input: String): List<SlashCommand> {
            val trimmed = input.trimStart()
            if (!trimmed.startsWith("/") || trimmed.contains('\n')) return emptyList()
            val token = trimmed.substringBefore(' ').lowercase()
            if (trimmed.contains(' ')) {
                return entries.filter { it.command.lowercase() == token && it.takesArg }
            }
            return entries.filter { it.command.lowercase().startsWith(token) }
        }
    }
}

data class McpServerEntry(
    val name: String,
    val authStatus: String,
    val tools: Int,
    val resources: Int,
)

object McpParsing {
    fun parse(result: JsonObject): List<McpServerEntry> {
        val data = result["data"] as? JsonArray ?: return emptyList()
        return data.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val name = (obj["name"] as? JsonPrimitive)?.content ?: return@mapNotNull null
            val auth = (obj["authStatus"] as? JsonPrimitive)?.content
                ?: (obj["authStatus"] as? JsonObject)?.let { (it["type"] as? JsonPrimitive)?.content }
                ?: ""
            val tools = (obj["tools"] as? JsonArray)?.size ?: 0
            val resources = (obj["resources"] as? JsonArray)?.size ?: 0
            McpServerEntry(name, auth, tools, resources)
        }
    }
}
