// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import androidx.compose.ui.graphics.Color
import com.kkkzheli.codexandroid.app.SlashCommand

enum class ComposerHighlightKind { COMMAND, MCP_COMMAND, LINK, CODE, MENTION }

/** Purple used for the two built-in MCP slash commands in menus and in the composer. */
internal val BuiltInMcpCommandColor = Color(0xFFC792EA)

data class ComposerHighlight(val start: Int, val end: Int, val kind: ComposerHighlightKind)

/** Pure span detection for the composer so commands, links, code and mentions stand out. */
object ComposerHighlighting {
    private val knownCommands: Map<String, SlashCommand> =
        SlashCommand.entries.associateBy { it.command.lowercase() }
    private val URL_REGEX = Regex("""(?i)(?:https?://|www\.)[^\s<>"'`，。；：！？、（）【】《》「」『』]+""")
    private val INLINE_CODE_REGEX = Regex("""`[^`\n]+`""")
    private val SLASH_TOKEN_REGEX = Regex("""(?<![\w/])/[A-Za-z][A-Za-z0-9-]*""")
    private val MENTION_REGEX = Regex("""(?:^|\s)(@[A-Za-z0-9_][A-Za-z0-9_./-]*)""")
    private const val TRAILING_PUNCTUATION = ".,;:!?，。；：！？、）]}"

    private fun commandKind(command: SlashCommand?): ComposerHighlightKind =
        if (command?.isBuiltInMcp == true) ComposerHighlightKind.MCP_COMMAND else ComposerHighlightKind.COMMAND

    fun spans(text: String): List<ComposerHighlight> {
        if (text.isEmpty()) return emptyList()
        val result = mutableListOf<ComposerHighlight>()

        for (match in INLINE_CODE_REGEX.findAll(text)) {
            result += ComposerHighlight(match.range.first, match.range.last + 1, ComposerHighlightKind.CODE)
        }

        fun overlaps(start: Int, end: Int): Boolean =
            result.any { start < it.end && end > it.start }

        val leading = text.indexOfFirst { !it.isWhitespace() }
        var leadingEnd = -1
        if (leading >= 0 && text[leading] == '/') {
            leadingEnd = text.indexOfAny(charArrayOf(' ', '\t', '\n', '\r', '\u3000'), leading)
                .let { if (it < 0) text.length else it }
            val token = text.substring(leading, leadingEnd).lowercase()
            val known = knownCommands[token]
            val matches = SlashCommand.matching(text)
            val isActiveQuery = matches.isNotEmpty()
            if (leadingEnd > leading + 1 && (known != null || isActiveQuery)) {
                val kind = when {
                    known != null -> commandKind(known)
                    matches.all { it.isBuiltInMcp } -> ComposerHighlightKind.MCP_COMMAND
                    else -> ComposerHighlightKind.COMMAND
                }
                result += ComposerHighlight(leading, leadingEnd, kind)
            }
        }

        for (match in SLASH_TOKEN_REGEX.findAll(text)) {
            val start = match.range.first
            val end = match.range.last + 1
            if (start == leading && end == leadingEnd) continue
            val command = knownCommands[match.value.lowercase()] ?: continue
            if (overlaps(start, end)) continue
            result += ComposerHighlight(start, end, commandKind(command))
        }

        for (match in URL_REGEX.findAll(text)) {
            var start = match.range.first
            var end = match.range.last + 1
            while (end > start && text[end - 1] in TRAILING_PUNCTUATION) end--
            while (end > start && text[end - 1] == ')' && text.substring(start, end).count { it == '(' } <
                text.substring(start, end).count { it == ')' }) end--
            if (end - start > 3 && !overlaps(start, end)) {
                result += ComposerHighlight(start, end, ComposerHighlightKind.LINK)
            }
        }

        for (match in MENTION_REGEX.findAll(text)) {
            val group = match.groups[1] ?: continue
            val start = group.range.first
            val end = group.range.last + 1
            if (end - start > 1 && !overlaps(start, end)) {
                // Mentions include "@uploads/..." paths; skip e-mail-like tokens preceded by a word char.
                if (start > 0 && text[start - 1].isLetterOrDigit()) continue
                result += ComposerHighlight(start, end, ComposerHighlightKind.MENTION)
            }
        }

        return result.sortedBy { it.start }
    }
}
