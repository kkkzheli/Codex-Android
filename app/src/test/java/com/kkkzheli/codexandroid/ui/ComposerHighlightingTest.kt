// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ComposerHighlightingTest {
    @Test
    fun leading_slash_command_and_known_commands_are_highlighted() {
        val spans = ComposerHighlighting.spans("/kzldive 帮我打开设置")
        assertEquals(1, spans.size)
        assertEquals(ComposerHighlightKind.MCP_COMMAND, spans[0].kind)
        assertEquals("/kzldive", "/kzldive 帮我打开设置".substring(spans[0].start, spans[0].end))

        val both = ComposerHighlighting.spans("先运行 /compact 再继续")
        assertEquals(1, both.size)
        assertEquals(ComposerHighlightKind.COMMAND, both[0].kind)
        assertEquals("/compact", "先运行 /compact 再继续".substring(both[0].start, both[0].end))

        val partial = ComposerHighlighting.spans("/di")
        assertTrue(partial.any { it.kind == ComposerHighlightKind.COMMAND && it.start == 0 && it.end == 3 })
    }

    @Test
    fun unknown_paths_are_not_mistaken_for_commands() {
        val spans = ComposerHighlighting.spans("/root/workspace/file.kt")
        assertTrue(spans.none { it.kind == ComposerHighlightKind.COMMAND })
        val midPath = ComposerHighlighting.spans("查看 /sdcard/Download/a.apk")
        assertTrue(midPath.none { it.kind == ComposerHighlightKind.COMMAND })
    }

    @Test
    fun links_are_highlighted_and_trailing_punctuation_is_not() {
        val text = "请看 https://github.com/kkkzheli/Codex-Android，或 www.example.com。"
        val links = ComposerHighlighting.spans(text).filter { it.kind == ComposerHighlightKind.LINK }
        assertEquals(2, links.size)
        assertEquals("https://github.com/kkkzheli/Codex-Android", text.substring(links[0].start, links[0].end))
        assertEquals("www.example.com", text.substring(links[1].start, links[1].end))

        val paren = "见 https://example.com/a_(b)."
        val single = ComposerHighlighting.spans(paren).single { it.kind == ComposerHighlightKind.LINK }
        assertEquals("https://example.com/a_(b)", paren.substring(single.start, single.end))
    }

    @Test
    fun inline_code_and_mentions_are_highlighted_without_overlap() {
        val text = "运行 `curl https://example.com` 并上传 @uploads/a.png"
        val spans = ComposerHighlighting.spans(text)
        val code = spans.single { it.kind == ComposerHighlightKind.CODE }
        assertEquals("`curl https://example.com`", text.substring(code.start, code.end))
        assertTrue(spans.none { it.kind == ComposerHighlightKind.LINK })
        val mention = spans.single { it.kind == ComposerHighlightKind.MENTION }
        assertEquals("@uploads/a.png", text.substring(mention.start, mention.end))
    }

    @Test
    fun email_addresses_are_not_treated_as_mentions() {
        val spans = ComposerHighlighting.spans("联系 me@example.com")
        assertTrue(spans.none { it.kind == ComposerHighlightKind.MENTION })
    }

    @Test
    fun command_highlight_kind_matches_palette_color_for_regular_and_builtin_mcp_commands() {
        val plan = ComposerHighlighting.spans("/plan 先分析项目").single { it.kind == ComposerHighlightKind.COMMAND || it.kind == ComposerHighlightKind.MCP_COMMAND }
        assertEquals(ComposerHighlightKind.COMMAND, plan.kind)

        val dive = ComposerHighlighting.spans("/kzldive 打开设置").single { it.kind == ComposerHighlightKind.COMMAND || it.kind == ComposerHighlightKind.MCP_COMMAND }
        assertEquals(ComposerHighlightKind.MCP_COMMAND, dive.kind)

        val partialDive = ComposerHighlighting.spans("/kz").single()
        assertEquals(ComposerHighlightKind.MCP_COMMAND, partialDive.kind)

        val partialPlan = ComposerHighlighting.spans("/pl").single()
        assertEquals(ComposerHighlightKind.COMMAND, partialPlan.kind)

        val mixed = ComposerHighlighting.spans("先运行 /compact 再 /kzlphoneuse 打开设置")
        val compact = mixed.single { it.start == 4 }
        assertEquals(ComposerHighlightKind.COMMAND, compact.kind)
        val phone = mixed.single { it.start > compact.end }
        assertEquals(ComposerHighlightKind.MCP_COMMAND, phone.kind)
    }
}
