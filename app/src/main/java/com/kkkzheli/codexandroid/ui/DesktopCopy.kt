// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import com.kkkzheli.codexandroid.app.AppMode
import com.kkkzheli.codexandroid.app.L10n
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
    val fallback = L10n.t("默认项目", "預設專案", "Default project")
    if (trimmed.isEmpty()) return fallback
    return trimmed.substringAfterLast('/').ifBlank { fallback }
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
    if (hasThread) {
        L10n.t("和 Codex 一起工作", "和 Codex 一起工作", "Work with Codex")
    } else {
        L10n.t("随心输入", "隨心輸入", "Ask anything")
    }

fun effortOptions(model: ModelInfo?): List<String> =
    model?.supportedReasoningEfforts.orEmpty()

/** Label for the currently selected model; never falls back to the misleading generic "Custom". */
fun modelPickerLabel(model: ModelInfo?, selectedSlug: String?): String {
    if (model != null) {
        if (model.providerId != null) return model.displayName.ifBlank { model.model }
        return desktopModelName(model.displayName).ifBlank { model.model }
    }
    val slug = selectedSlug?.trim().orEmpty()
    if (slug.isNotEmpty()) return slug
    return L10n.t("未选择模型", "未選擇模型", "No model selected")
}

fun effortIndex(efforts: List<String>, current: String?): Int {
    if (current == null) return -1
    return efforts.indexOfFirst { it.equals(current, ignoreCase = true) }
}

fun accessModeTitle(mode: RunMode): String = when (mode) {
    RunMode.MANUAL -> L10n.t("请求批准", "請求批准", "Ask for approval")
    RunMode.AUTO -> L10n.t("帮我批准", "幫我批准", "Approve for me")
    RunMode.FULL_ACCESS -> L10n.t("完全访问权限", "完全存取權限", "Full access")
}

fun accessModeDescription(mode: RunMode): String = when (mode) {
    RunMode.MANUAL -> L10n.t(
        "编辑外部文件和使用互联网时始终询问",
        "編輯外部檔案和使用網際網路時始終詢問",
        "Always asks before editing external files or using the internet",
    )
    RunMode.AUTO -> L10n.t(
        "仅对检测到的风险操作请求批准",
        "僅對偵測到的風險操作請求批准",
        "Asks only for detected risky actions",
    )
    RunMode.FULL_ACCESS -> L10n.t(
        "可不受限制地访问互联网和你电脑上的任何文件",
        "可不受限制地存取網際網路和你電腦上的任何檔案",
        "Unrestricted access to the internet and any file on your computer",
    )
}

fun accessModeIsWarning(mode: RunMode): Boolean = mode == RunMode.FULL_ACCESS

// ---- ChatGPT / Codex mode switcher (desktop sidebar header dropdown) --------------------------

enum class SidebarNav { NEW_CHAT, LIBRARY, CODE_REVIEW, PLUGINS, FINANCE, MORE }

fun modeLabel(mode: AppMode): String = when (mode) {
    AppMode.CHATGPT -> "ChatGPT"
    AppMode.CODEX -> "Codex"
}

fun modeDescription(mode: AppMode): String = when (mode) {
    AppMode.CHATGPT -> L10n.t("创建、学习和探索", "建立、學習和探索", "Create, learn and explore")
    AppMode.CODEX -> L10n.t("构建、调试和发布", "建構、除錯和發布", "Build, debug and ship")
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

fun chatGptEmptyTitle(): String = L10n.t("随时可以开始。", "隨時可以開始。", "Ready when you are.")

fun workEmptyTitle(): String = L10n.t("我们要做什么?", "我們要做什麼?", "What are we working on?")

fun chatGptPlaceholder(): String = L10n.t("询问 ChatGPT", "詢問 ChatGPT", "Ask ChatGPT")

fun workPlaceholder(): String = L10n.t("使用 ChatGPT 工作", "使用 ChatGPT 工作", "Work with ChatGPT")

fun chatGptModelLabel(slug: String): String = com.kkkzheli.codexandroid.chatgpt.chatGptModelLabel(slug)

fun chatGptConversationTitle(title: String): String {
    val t = title.trim()
    if (t.isEmpty() || t.equals("New chat", ignoreCase = true)) return L10n.t("新聊天", "新聊天", "New chat")
    return t
}

// ---- Work tab plus-menu labels (shared by the popup and the click handler in SessionScreen) ----

fun workAddLabelFiles(): String = L10n.t("文件和文件夹", "檔案和資料夾", "Files and folders")

fun workAddLabelProject(): String = L10n.t("在项目中工作", "在專案中工作", "Work in a project")

fun workAddLabelDraw(): String = L10n.t("绘图", "繪圖", "Draw")

fun workAddLabelGoal(): String = L10n.t("目标", "目標", "Goal")

fun workAddLabelPlan(): String = L10n.t("计划模式", "計畫模式", "Plan mode")

/** Installed + enabled plugins from `plugin/list`, shown as (name, description) entries in composer menus. */
fun installedPluginItems(plugins: List<com.kkkzheli.codexandroid.app.PluginEntry>): List<Pair<String, String>> =
    plugins.filter { it.installed && it.enabled && it.name.isNotBlank() }
        .distinctBy { it.name.lowercase() }
        .map { it.name to it.description.trim() }

/** Label to subtitle pairs of the desktop ChatGPT "工作" tab plus menu. */
fun workAddMenuItems(plugins: List<Pair<String, String>> = emptyList()): List<Pair<String, String>> = buildList {
    add(workAddLabelFiles() to "")
    add(workAddLabelProject() to L10n.t("在项目中开始聊天", "在專案中開始聊天", "Start a chat in a project"))
    add(workAddLabelDraw() to L10n.t("绘制草图", "繪製草圖", "Sketch a drawing"))
    addAll(plugins)
    add(workAddLabelGoal() to L10n.t("设置要持续追求的目标", "設定要持續追求的目標", "Set a goal to keep pursuing"))
    add(workAddLabelPlan() to L10n.t("开启计划模式", "開啟計畫模式", "Turn on plan mode"))
}
