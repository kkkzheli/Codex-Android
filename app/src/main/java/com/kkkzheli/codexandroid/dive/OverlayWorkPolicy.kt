// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.dive

enum class OverlayTaskStage {
    STARTING,
    LISTENING,
    READING_SCREEN,
    OPERATING_PHONE,
    TYPING,
    OPENING_APP,
    CHECKING_ACCESSIBILITY,
    GENERATING_IMAGE,
    RUNNING_TOOL,
    THINKING,
    EDITING_FILES,
    RUNNING_COMMAND,
    WORKING,
}

/**
 * Pure rules for the floating work bubble: only structural protocol events may change the
 * headline, the kzldive listener poll loop never overwrites an active goal, and tool calls map
 * to a small set of coarse task stages.
 */
object OverlayWorkPolicy {
    const val MAX_GOAL_LENGTH = 36

    private val STRUCTURAL_EVENTS = setOf(
        "turn/started",
        "turn/completed",
        "item/started",
        "item/completed",
        "turn/plan/updated",
    )

    private val KZLDIVE_BOILERPLATE_MARKERS = listOf(
        "请使用 kzldive MCP",
        "請使用 kzldive MCP",
        "Use the kzldive MCP",
    )


    fun isOverlayEvent(method: String?): Boolean = method in STRUCTURAL_EVENTS

    fun isListenerTool(server: String, tool: String): Boolean =
        server == "kzldive" && (tool == "next_event" || tool == "stop_session")

    fun stageForMcp(server: String, tool: String): OverlayTaskStage = when {
        server == "kzldive" && tool == "start_session" -> OverlayTaskStage.STARTING
        server == "kzldive" && tool == "next_event" -> OverlayTaskStage.LISTENING
        server == "kzlphoneuse" -> when (tool) {
            "accessibility_status", "open_accessibility_settings" -> OverlayTaskStage.CHECKING_ACCESSIBILITY
            "read_screen" -> OverlayTaskStage.READING_SCREEN
            "tap", "long_press", "swipe", "back", "recents" -> OverlayTaskStage.OPERATING_PHONE
            "type_text" -> OverlayTaskStage.TYPING
            "open_app", "open_url" -> OverlayTaskStage.OPENING_APP
            "generate_image" -> OverlayTaskStage.GENERATING_IMAGE
            else -> OverlayTaskStage.RUNNING_TOOL
        }
        else -> OverlayTaskStage.RUNNING_TOOL
    }

    /**
     * Extracts a compact goal sentence from the user's message. Programmatic kzlphoneuse/kzldive
     * prompts are unwrapped; kzldive's listener boilerplate has no user goal and returns null.
     */
    fun extractGoal(userText: String?): String? {
        val text = userText?.trim().orEmpty()
        if (text.isEmpty()) return null
        if (KZLDIVE_BOILERPLATE_MARKERS.any { text.startsWith(it, ignoreCase = false) }) return null
        val firstLine = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: return null
        val normalized = firstLine.replace(Regex("\\s+"), " ").trim()
        val unwrapped = when {
            normalized.contains("kzlphoneuse") && normalized.contains("完成：") ->
                normalized.substringAfter("完成：").substringBefore("（").substringBefore("(")

            normalized.contains("kzlphoneuse") && normalized.indexOf("MCP to:", ignoreCase = true) >= 0 ->
                normalized.substring(normalized.indexOf("MCP to:", ignoreCase = true) + "MCP to:".length)
                    .substringBefore(" (")


            else -> normalized
        }
        val clean = unwrapped.trim().trimEnd('。', '.', ';', '；').trim()
        if (clean.isEmpty()) return null
        return if (clean.length > MAX_GOAL_LENGTH) clean.take(MAX_GOAL_LENGTH - 1) + "…" else clean
    }
}
