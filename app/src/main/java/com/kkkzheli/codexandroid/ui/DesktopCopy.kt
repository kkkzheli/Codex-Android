package com.kkkzheli.codexandroid.ui

import com.kkkzheli.codexandroid.app.AppMode
import com.kkkzheli.codexandroid.protocol.ModelInfo
import com.kkkzheli.codexandroid.protocol.RunMode
import com.kkkzheli.codexandroid.protocol.ThreadSummary

data class ProjectGroup(
    val cwd: String,
    val name: String,
    val threads: List<ThreadSummary>,
)

fun desktopModelName(displayName: String): String {
    var name = displayName.trim()
    if (name.startsWith("GPT-", ignoreCase = true)) name = name.substring(4)
    return name.replace('-', ' ').replace(Regex("\\s+"), " ").trim()
}

fun workspaceName(cwd: String): String {
    val trimmed = cwd.trim().trimEnd('/')
    if (trimmed.isEmpty()) return "默认项目"
    return trimmed.substringAfterLast('/').ifBlank { "默认项目" }
}

fun groupThreadsByProject(threads: List<ThreadSummary>): List<ProjectGroup> =
    threads.groupBy { it.cwd.trim() }
        .map { (cwd, items) ->
            ProjectGroup(
                cwd = cwd,
                name = workspaceName(cwd),
                threads = items.sortedByDescending { it.updatedAt },
            )
        }
        .sortedByDescending { group -> group.threads.firstOrNull()?.updatedAt ?: 0L }

fun composerPlaceholder(hasThread: Boolean): String =
    if (hasThread) "和 Codex 一起工作" else "随心输入"

fun effortOptions(model: ModelInfo?): List<String> =
    model?.supportedReasoningEfforts.orEmpty()

fun effortIndex(efforts: List<String>, current: String?): Int {
    if (current == null) return -1
    return efforts.indexOfFirst { it.equals(current, ignoreCase = true) }
}

fun accessModeTitle(mode: RunMode): String = when (mode) {
    RunMode.MANUAL -> "请求批准"
    RunMode.AUTO -> "帮我批准"
    RunMode.FULL_ACCESS -> "完全访问权限"
}

fun accessModeDescription(mode: RunMode): String = when (mode) {
    RunMode.MANUAL -> "编辑外部文件和使用互联网时始终询问"
    RunMode.AUTO -> "仅对检测到的风险操作请求批准"
    RunMode.FULL_ACCESS -> "可不受限制地访问互联网和你电脑上的任何文件"
}

fun accessModeIsWarning(mode: RunMode): Boolean = mode == RunMode.FULL_ACCESS

// ---- ChatGPT / Codex mode switcher (desktop sidebar header dropdown) --------------------------

enum class SidebarNav { NEW_CHAT, LIBRARY, CODE_REVIEW, PLUGINS, FINANCE, MORE }

fun modeLabel(mode: AppMode): String = when (mode) {
    AppMode.CHATGPT -> "ChatGPT"
    AppMode.CODEX -> "Codex"
}

fun modeDescription(mode: AppMode): String = when (mode) {
    AppMode.CHATGPT -> "创建、学习和探索"
    AppMode.CODEX -> "构建、调试和发布"
}

fun sidebarNavFor(mode: AppMode): List<SidebarNav> = when (mode) {
    AppMode.CHATGPT -> listOf(
        SidebarNav.NEW_CHAT,
        SidebarNav.LIBRARY,
        SidebarNav.PLUGINS,
        SidebarNav.FINANCE,
        SidebarNav.MORE,
    )

    AppMode.CODEX -> listOf(
        SidebarNav.NEW_CHAT,
        SidebarNav.LIBRARY,
        SidebarNav.CODE_REVIEW,
        SidebarNav.PLUGINS,
        SidebarNav.FINANCE,
        SidebarNav.MORE,
    )
}

fun chatGptEmptyTitle(): String = "随时可以开始。"

fun workEmptyTitle(): String = "我们要做什么?"

fun chatGptPlaceholder(): String = "询问 ChatGPT"

fun workPlaceholder(): String = "使用 ChatGPT 工作"

fun chatGptModelLabel(slug: String): String = com.kkkzheli.codexandroid.chatgpt.chatGptModelLabel(slug)

fun chatGptConversationTitle(title: String): String {
    val t = title.trim()
    if (t.isEmpty() || t.equals("New chat", ignoreCase = true)) return "新聊天"
    return t
}

/** Label to subtitle pairs of the desktop ChatGPT "工作" tab plus menu. */
fun workAddMenuItems(): List<Pair<String, String>> = listOf(
    "文件和文件夹" to "",
    "在项目中工作" to "在项目中开始聊天",
    "绘图" to "绘制草图",
    "Finances" to "Personalized finance insights",
    "Canva" to "Editable designs, made in chat",
    "Browser Use" to "Browse and automate websites",
    "Google Calendar" to "Manage Google Calendar events",
    "Outlook Email" to "Triage Outlook inboxes",
    "Hugging Face" to "Explore Hugging Face",
    "目标" to "设置要持续追求的目标",
    "计划模式" to "开启计划模式",
)
