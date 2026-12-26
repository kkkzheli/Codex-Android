// © 2026 kkkzheli — Codex for Android (kkkzheli)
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

    @Test
    fun chatgpt_async_image_widget_is_removed() {
        assertEquals(
            listOf(MdBlock.Paragraph("前"), MdBlock.Paragraph("后")),
            parseMarkdown("前\n<AsyncImage query=\"physics\" aspectRatio=\"16:9\" width=\"100%\" />\n后"),
        )
    }

    @Test
    fun chatgpt_box_tags_are_stripped_but_content_is_kept() {
        assertEquals(
            listOf(
                MdBlock.Paragraph("前面"),
                MdBlock.Paragraph("**重点**\n内容"),
                MdBlock.Paragraph("后面"),
            ),
            parseMarkdown("前面\n<box border radius=\"lg\" padding={3} gap={2}>\n**重点**\n内容\n</box>\n后面"),
        )
    }

    @Test
    fun code_blocks_keep_widget_like_tags_verbatim() {
        val code = "<AsyncImage query=\"x\" />\n<box>y</box>"
        assertEquals(
            listOf(MdBlock.CodeBlock("xml", code)),
            parseMarkdown("```xml\n$code\n```"),
        )
    }

    @Test
    fun display_and_inline_latex_parse_into_math_nodes() {
        val blocks = parseMarkdown("所以：\n\\[\na_n=\\frac{v^2}{L}=0 \\times \\pi\n\\]\n其中 \\(x^2 \\leq 1\\) \\(37^\\circ\\)")
        assertEquals(
            listOf(
                MdBlock.Paragraph("所以："),
                MdBlock.MathBlock("a_n=\\frac{v^2}{L}=0 \\times \\pi"),
                MdBlock.Paragraph("其中 \\(x^2 \\leq 1\\) \\(37^\\circ\\)"),
            ),
            blocks,
        )
        assertEquals(
            listOf(
                InlinePart.Text("其中 "),
                InlinePart.Math("x^2 \\leq 1"),
                InlinePart.Text(" "),
                InlinePart.Math("37^\\circ"),
            ),
            parseInline("其中 \\(x^2 \\leq 1\\) \\(37^\\circ\\)"),
        )
    }

    @Test
    fun dollar_math_supports_display_blocks_and_inline_formulas() {
        assertEquals(
            listOf(MdBlock.MathBlock("E = mc^2")),
            parseMarkdown("$$\nE = mc^2\n$$"),
        )
        assertEquals(
            listOf(MdBlock.Paragraph("面积是 "), MdBlock.MathBlock("S=\\pi r^2"), MdBlock.Paragraph(" 完结")),
            parseMarkdown("面积是 \n\$\$S=\\pi r^2\$\$\n 完结"),
        )
        assertEquals(
            listOf(InlinePart.Text("设 "), InlinePart.Math("a+b"), InlinePart.Text(" 为和")),
            parseInline("设 \$a+b\$ 为和"),
        )
        // Currency amounts are not formulas.
        assertEquals(listOf(InlinePart.Text("价格是 \$5 和 \$10")), parseInline("价格是 \$5 和 \$10"))
    }

    @Test
    fun latex_to_plain_remains_available_for_streaming_fallback() {
        assertEquals("a_n=(v²)/(L)=0 × π", latexToPlain("a_n=\\frac{v^2}{L}=0 \\times \\pi"))
        assertEquals("x² ≤ 1 37°", latexToPlain("x^2 \\leq 1 37^\\circ"))
    }

    @Test
    fun paragraph_segments_json_marks_math_bold_and_code() {
        val json = paragraphSegmentsJson(parseInline("A \\(x_1\\) **B** `c`"))
        assertEquals(
            """[{"t":"t","v":"A "},{"t":"m","v":"x_1"},{"t":"t","v":" "},{"t":"b","v":"B"},{"t":"t","v":" "},{"t":"c","v":"c"}]""",
            json,
        )
    }
}
