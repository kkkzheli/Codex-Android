package com.kkkzheli.codexandroid.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class MarkdownParserTest {

    @Test
    fun fenced_code_block_is_single_code_block() {
        val blocks = parseMarkdown(
            "Intro\n```kotlin\nfun main() {\n    println(1)\n}\n```\nOutro",
        )

        assertEquals(
            listOf(
                MdBlock.Paragraph("Intro"),
                MdBlock.CodeBlock("kotlin", "fun main() {\n    println(1)\n}"),
                MdBlock.Paragraph("Outro"),
            ),
            blocks,
        )
    }

    @Test
    fun inline_code_and_bold_are_parsed() {
        assertEquals(
            listOf(
                InlinePart.Text("Use "),
                InlinePart.Code("val x = 1"),
                InlinePart.Text(" and "),
                InlinePart.Bold("注意"),
                InlinePart.Text(" end"),
            ),
            parseInline("Use `val x = 1` and **注意** end"),
        )
    }

    @Test
    fun unclosed_inline_markers_stay_text() {
        assertEquals(listOf<InlinePart>(InlinePart.Text("a ` b ** c")), parseInline("a ` b ** c"))
        assertEquals(listOf<InlinePart>(InlinePart.Text("a ** b")), parseInline("a ** b"))
    }

    @Test
    fun plain_text_paragraph_preserved() {
        assertEquals(listOf<MdBlock>(MdBlock.Paragraph("hello world")), parseMarkdown("hello world"))
    }

    @Test
    fun paragraphs_split_on_blank_lines_and_keep_inner_newlines() {
        assertEquals(
            listOf(
                MdBlock.Paragraph("第一段第一行\n第一段第二行"),
                MdBlock.Paragraph("第二段"),
            ),
            parseMarkdown("第一段第一行\n第一段第二行\n\n第二段"),
        )
    }

    @Test
    fun headings_are_separate_blocks() {
        assertEquals(
            listOf(
                MdBlock.Heading(1, "标题"),
                MdBlock.Paragraph("正文"),
                MdBlock.Heading(3, "小节"),
            ),
            parseMarkdown("# 标题\n正文\n### 小节"),
        )
    }

    @Test
    fun unclosed_fence_treated_as_code() {
        assertEquals(
            listOf<MdBlock>(MdBlock.CodeBlock("", "abc\ndef")),
            parseMarkdown("```\nabc\ndef"),
        )
    }

    @Test
    fun empty_text_produces_no_blocks() {
        assertEquals(emptyList<MdBlock>(), parseMarkdown(""))
        assertEquals(emptyList<MdBlock>(), parseMarkdown("  \n\n "))
    }

    @Test
    fun bullet_and_ordered_list_lines_become_list_items() {
        assertEquals(
            listOf(
                MdBlock.ListItem("•", "第一项", 0),
                MdBlock.ListItem("•", "第二项", 0),
                MdBlock.ListItem("1.", "步骤一", 0),
                MdBlock.ListItem("2.", "步骤二", 0),
            ),
            parseMarkdown("- 第一项\n- 第二项\n1. 步骤一\n2. 步骤二"),
        )
    }

    @Test
    fun indented_nested_bullets_keep_indent_level() {
        assertEquals(
            listOf(
                MdBlock.ListItem("•", "外层", 0),
                MdBlock.ListItem("•", "内层", 1),
            ),
            parseMarkdown("- 外层\n  - 内层"),
        )
    }
}
