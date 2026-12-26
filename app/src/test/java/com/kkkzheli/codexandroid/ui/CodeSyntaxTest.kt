// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import androidx.compose.ui.text.AnnotatedString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeSyntaxTest {

    private fun spans(code: String, language: String): List<Pair<String, IntRange>> {
        val out = CodeSyntax.highlight(code, language)
        return out.spanStyles.map { it.start until it.end to code.substring(it.start, it.end) }
            .map { (range, text) -> text to range }
    }

    private fun hasSpan(list: List<Pair<String, IntRange>>, text: String): Boolean = list.any { it.first == text }

    @Test
    fun kotlin_highlights_keywords_functions_strings_and_comments() {
        val code = "fun main() { val x = \"hi\" // note\n}"
        val list = spans(code, "kotlin")
        assertTrue(hasSpan(list, "fun"))
        assertTrue(hasSpan(list, "main"))
        assertTrue(hasSpan(list, "val"))
        assertTrue(hasSpan(list, "\"hi\""))
        assertTrue(hasSpan(list, "// note"))
        assertFalse(hasSpan(list, "x"))
    }

    @Test
    fun python_highlights_hashes_triple_quoted_strings_and_literals() {
        val code = "def f(x):\n    \"\"\"doc\"\"\"\n    # c\n    return x + 1\n"
        val list = spans(code, "python")
        assertTrue(hasSpan(list, "def"))
        assertTrue(hasSpan(list, "return"))
        assertTrue(hasSpan(list, "\"\"\"doc\"\"\""))
        assertTrue(hasSpan(list, "# c"))
        assertTrue(hasSpan(list, "1"))
    }

    @Test
    fun javascript_typescript_supports_backtick_templates_and_block_comments() {
        val code = "const s = `a\\nb`; /* block */\nfunction go() {}"
        val list = spans(code, "ts")
        assertTrue(hasSpan(list, "const"))
        assertTrue(hasSpan(list, "`a\\nb`"))
        assertTrue(hasSpan(list, "/* block */"))
        assertTrue(hasSpan(list, "function"))
        assertTrue(hasSpan(list, "go"))
    }

    @Test
    fun unknown_language_still_highlights_strings_numbers_and_line_comments() {
        val code = "alpha \"beta\" 42 // gamma"
        val list = spans(code, "brainfuck")
        assertTrue(hasSpan(list, "\"beta\""))
        assertTrue(hasSpan(list, "42"))
        assertTrue(hasSpan(list, "// gamma"))
    }

    @Test
    fun diff_colors_added_removed_and_hunk_lines() {
        val code = "@@ -1 +1 @@\n-old\n+new\n same"
        val out = CodeSyntax.highlight(code, "diff")
        val styled = out.spanStyles.associate { it.start to it.end }
        assertEquals(3, styled.size)
        val plain = AnnotatedString(code)
        assertTrue(out.text == plain.text)
    }

    @Test
    fun html_highlights_comments_tags_attributes_and_strings() {
        val code = "<!-- c --><div class=\"x\">text</div>"
        val list = spans(code, "html")
        assertTrue(hasSpan(list, "<!-- c -->"))
        assertTrue(hasSpan(list, "div"))
        assertTrue(hasSpan(list, "class"))
        assertTrue(hasSpan(list, "\"x\""))
    }

    @Test
    fun sql_is_case_insensitive() {
        val list = spans("SELECT * FROM users WHERE id = 1", "sql")
        assertTrue(hasSpan(list, "SELECT"))
        assertTrue(hasSpan(list, "FROM"))
        assertTrue(hasSpan(list, "WHERE"))
    }

    @Test
    fun shell_highlights_variables() {
        val list = spans("echo \$HOME \${PATH} # done", "bash")
        assertTrue(hasSpan(list, "\$HOME"))
        assertTrue(hasSpan(list, "\${PATH}"))
        assertTrue(hasSpan(list, "echo"))
        assertTrue(hasSpan(list, "# done"))
    }
}
