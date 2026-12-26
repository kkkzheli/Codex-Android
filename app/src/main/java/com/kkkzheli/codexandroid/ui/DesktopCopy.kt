package com.kkkzheli.codexandroid.ui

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
