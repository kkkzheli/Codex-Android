// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.protocol

sealed interface ChatItem {
    val id: String

    data class UserMessage(override val id: String, val text: String) : ChatItem

    data class AgentMessage(
        override val id: String,
        val text: String,
        val streaming: Boolean = false,
    ) : ChatItem

    data class Reasoning(
        override val id: String,
        val summary: List<String> = emptyList(),
        val content: List<String> = emptyList(),
        val streaming: Boolean = false,
    ) : ChatItem

    data class Plan(override val id: String, val text: String) : ChatItem

    data class CommandExecution(
        override val id: String,
        val command: String,
        val cwd: String?,
        val status: String,
        val exitCode: Int? = null,
        val output: String = "",
        val durationMs: Long? = null,
    ) : ChatItem

    data class FileChange(
        override val id: String,
        val changes: List<FileChangeEntry>,
        val status: String,
        val output: String = "",
    ) : ChatItem

    data class Unknown(override val id: String, val type: String) : ChatItem
}

data class FileChangeEntry(
    val path: String,
    val kind: String,
    val diff: String,
)

data class PlanStep(
    val step: String,
    val status: String,
)

data class TurnView(
    val id: String,
    val status: String,
    val error: String? = null,
    val items: List<ChatItem> = emptyList(),
    val plan: List<PlanStep> = emptyList(),
    val warnings: List<String> = emptyList(),
    val durationMs: Long? = null,
)

data class TokenUsage(
    val inputTokens: Long,
    val outputTokens: Long,
    val totalTokens: Long,
)

data class ThreadView(
    val threadId: String,
    val turns: List<TurnView> = emptyList(),
    val activeTurnId: String? = null,
    val tokenUsage: TokenUsage? = null,
    val lastError: String? = null,
    val warnings: List<String> = emptyList(),
)
