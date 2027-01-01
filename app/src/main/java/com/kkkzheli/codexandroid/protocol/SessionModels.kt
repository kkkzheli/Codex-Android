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
        val startedAtMs: Long? = null,
        val durationMs: Long? = null,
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

    data class McpToolCall(
        override val id: String,
        val server: String,
        val tool: String,
        val status: String,
        val arguments: String = "",
        val resultText: String? = null,
        val error: String? = null,
        val durationMs: Long? = null,
        val appName: String? = null,
        val actionName: String? = null,
        val progress: List<String> = emptyList(),
        val reauthUrl: String? = null,
    ) : ChatItem

    data class DynamicToolCall(
        override val id: String,
        val tool: String,
        val namespace: String?,
        val status: String,
        val success: Boolean? = null,
        val output: String? = null,
        val durationMs: Long? = null,
    ) : ChatItem

    data class WebSearch(
        override val id: String,
        val query: String,
        val actionType: String = "search",
        val url: String? = null,
        val results: List<String> = emptyList(),
    ) : ChatItem

    data class ImageView(override val id: String, val path: String) : ChatItem

    data class ImageGeneration(
        override val id: String,
        val status: String,
        val revisedPrompt: String? = null,
        val savedPath: String? = null,
        val failure: String? = null,
        val inlineResult: String? = null,
    ) : ChatItem

    data class ContextCompaction(
        override val id: String,
        val completed: Boolean = false,
        val failed: Boolean = false,
    ) : ChatItem

    data class ReviewMode(
        override val id: String,
        val entered: Boolean,
        val review: String,
    ) : ChatItem

    data class CollabAgentCall(
        override val id: String,
        val tool: String,
        val status: String,
        val prompt: String? = null,
        val agentCount: Int = 0,
        val model: String? = null,
    ) : ChatItem

    /** Protocol items that carry no user-facing content (raw tool plumbing, sleep timers, hooks). */
    data class Hidden(override val id: String, val type: String) : ChatItem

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
    /** Wall-clock epoch millis when this turn started, used for the per-message time label. */
    val startedAtMs: Long? = null,
    /** Tokens consumed by this turn (delta of the thread cumulative usage across its requests). */
    val tokenUsage: TokenUsage? = null,
)

data class TokenUsage(
    /** Input tokens; includes cached input (cache read) and cache-write tokens. */
    val inputTokens: Long,
    /** Output tokens; includes reasoning tokens. */
    val outputTokens: Long,
    val totalTokens: Long,
    val cachedInputTokens: Long = 0,
    val cacheWriteInputTokens: Long = 0,
    val reasoningOutputTokens: Long = 0,
)

data class ThreadView(
    val threadId: String,
    val turns: List<TurnView> = emptyList(),
    val activeTurnId: String? = null,
    val tokenUsage: TokenUsage? = null,
    val lastError: String? = null,
    val warnings: List<String> = emptyList(),
    /** Latest cumulative thread usage observed; the baseline for per-turn token deltas. */
    val cumulativeTokens: TokenUsage? = null,
    /** Cumulative usage right before each turn's first request, keyed by turn id. */
    val turnTokenBaselines: Map<String, TokenUsage> = emptyMap(),
)
