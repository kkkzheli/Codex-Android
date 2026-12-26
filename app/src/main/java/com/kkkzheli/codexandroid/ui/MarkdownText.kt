// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import com.kkkzheli.codexandroid.app.L10n

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kkkzheli.codexandroid.ui.theme.CodexColors
import kotlinx.coroutines.delay

sealed interface MdBlock {
    data class Paragraph(val text: String) : MdBlock
    data class CodeBlock(val language: String, val code: String) : MdBlock
    data class Heading(val level: Int, val text: String) : MdBlock
    data class ListItem(val marker: String, val text: String, val indent: Int = 0) : MdBlock

    /** Display-mode LaTeX formula rendered with KaTeX. */
    data class MathBlock(val expr: String) : MdBlock
}

sealed interface InlinePart {
    data class Text(val text: String) : InlinePart
    data class Code(val text: String) : InlinePart
    data class Bold(val text: String) : InlinePart

    /** Inline LaTeX formula rendered with KaTeX. */
    data class Math(val expr: String) : InlinePart
}

private val HEADING_REGEX = Regex("^(#{1,6})\\s+(.*)$")
private val BULLET_REGEX = Regex("^( *)[-*+]\\s+(.*)$")
private val ORDERED_REGEX = Regex("^( *)(\\d+)[.)]\\s+(.*)$")

private val ASYNC_IMAGE_TAG = Regex("""<AsyncImage\b[^>]*(?:/>|>\s*</AsyncImage>)""", RegexOption.DOT_MATCHES_ALL)
private val BOX_TAG = Regex("""</?box\b[^>]*>""")
private val DISPLAY_MATH = Regex("""\\\[(.*?)\\\]""", RegexOption.DOT_MATCHES_ALL)
private val INLINE_MATH = Regex("""\\\((.*?)\\\)""", RegexOption.DOT_MATCHES_ALL)
private val FRAC_REGEX = Regex("""\\frac\{([^{}]*)\}\{([^{}]*)\}""")
private val SQRT_REGEX = Regex("""\\sqrt\{([^{}]*)\}""")
private val SUP_REGEX = Regex("""\^\{([^{}]*)\}""")
private val SUB_REGEX = Regex("""_\{([^{}]*)\}""")

private val LATEX_SYMBOLS = listOf(
    "\\rightarrow" to "→", "\\Rightarrow" to "⇒", "\\lambda" to "λ", "\\approx" to "≈",
    "\\times" to "×", "\\cdot" to "·", "\\div" to "÷", "\\pm" to "±", "\\neq" to "≠",
    "\\theta" to "θ", "\\alpha" to "α", "\\beta" to "β", "\\gamma" to "γ", "\\Delta" to "Δ",
    "\\delta" to "δ", "\\omega" to "ω", "\\Omega" to "Ω", "\\infty" to "∞", "\\quad" to "  ",
    "\\leq" to "≤", "\\geq" to "≥", "\\sum" to "Σ", "\\int" to "∫", "\\sin" to "sin",
    "\\cos" to "cos", "\\tan" to "tan", "\\log" to "log", "\\ln" to "ln", "\\pi" to "π",
    "\\mu" to "μ", "\\le" to "≤", "\\ge" to "≥", "\\to" to "→", "\\," to " ", "\\;" to " ",
    "\\!" to "", "\\ " to " ", "\\left" to "", "\\right" to "", "\\circ" to "°",
)

/** Converts the most common LaTeX constructs into readable unicode/plain text. */
internal fun latexToPlain(expr: String): String {
    var s = expr.trim()
    while (true) {
        val next = FRAC_REGEX.replace(s) { "(${it.groupValues[1]})/(${it.groupValues[2]})" }
        if (next == s) break
        s = next
    }
    s = SQRT_REGEX.replace(s) { "√(${it.groupValues[1]})" }
    s = SUP_REGEX.replace(s) { "^(${it.groupValues[1]})" }
    s = SUB_REGEX.replace(s) { "_(${it.groupValues[1]})" }
    s = s.replace("^2", "²").replace("^3", "³")
    for ((from, to) in LATEX_SYMBOLS.sortedByDescending { it.first.length }) s = s.replace(from, to)
    s = s.replace("^°", "°")
    return s.trim()
}

/**
 * Strips ChatGPT web rich-text widget tags (AsyncImage, box) and rewrites `\[ ... \]` display
 * math into `$$` blocks so the parser turns them into KaTeX formulas.
 */
internal fun sanitizeAssistantRichText(text: String): String {
    var s = ASYNC_IMAGE_TAG.replace(text, "")
    s = BOX_TAG.replace(s, "")
    s = DISPLAY_MATH.replace(s) { "\n\n$$\n" + it.groupValues[1].trim() + "\n$$\n\n" }
    return s
}

/** Applies [sanitizeAssistantRichText] only outside fenced code blocks. */
internal fun sanitizeOutsideCode(text: String): String {
    val lines = text.replace("\r\n", "\n").replace('\r', '\n').split("\n")
    val out = StringBuilder()
    val plain = StringBuilder()
    fun flushPlain() {
        if (plain.isNotEmpty()) {
            out.append(sanitizeAssistantRichText(plain.toString()))
            plain.clear()
        }
    }
    var inCode = false
    for (line in lines) {
        if (line.trimStart().startsWith("```")) {
            if (inCode) {
                out.append(line).append('\n')
                inCode = false
            } else {
                flushPlain()
                out.append(line).append('\n')
                inCode = true
            }
            continue
        }
        if (inCode) out.append(line).append('\n') else plain.append(line).append('\n')
    }
    flushPlain()
    return out.toString().let { if (it.endsWith("\n")) it.dropLast(1) else it }
}

fun parseMarkdown(text: String): List<MdBlock> {
    val normalized = sanitizeOutsideCode(text)
    val blocks = mutableListOf<MdBlock>()
    val paragraph = mutableListOf<String>()
    fun flushParagraph() {
        if (paragraph.isNotEmpty()) {
            blocks += MdBlock.Paragraph(paragraph.joinToString("\n"))
            paragraph.clear()
        }
    }

    val lines = normalized.split("\n")
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val trimmedStart = line.trimStart()
        if (trimmedStart.startsWith("```")) {
            flushParagraph()
            val language = trimmedStart.removePrefix("```").trim()
            val codeLines = mutableListOf<String>()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                codeLines += lines[i]
                i++
            }
            if (i < lines.size) i++
            blocks += MdBlock.CodeBlock(language, codeLines.joinToString("\n"))
            continue
        }
        if (line.isBlank()) {
            flushParagraph()
            i++
            continue
        }
        if (trimmedStart.startsWith("$$")) {
            flushParagraph()
            val after = trimmedStart.removePrefix("$$")
            val singleLineClose = after.indexOf("$$")
            if (singleLineClose >= 0) {
                val expr = after.substring(0, singleLineClose).trim()
                if (expr.isNotEmpty()) blocks += MdBlock.MathBlock(expr)
                i++
                continue
            }
            val exprLines = mutableListOf<String>()
            if (after.isNotBlank()) exprLines += after
            i++
            while (i < lines.size && !lines[i].trim().endsWith("$$")) {
                exprLines += lines[i]
                i++
            }
            if (i < lines.size) {
                val closeLine = lines[i].trim().removeSuffix("$$").trim()
                if (closeLine.isNotEmpty()) exprLines += closeLine
                i++
            }
            blocks += MdBlock.MathBlock(exprLines.joinToString("\n").trim())
            continue
        }
        val heading = HEADING_REGEX.matchEntire(line)
        if (heading != null) {
            flushParagraph()
            blocks += MdBlock.Heading(heading.groupValues[1].length, heading.groupValues[2].trim())
            i++
            continue
        }
        val bullet = BULLET_REGEX.matchEntire(line)
        if (bullet != null) {
            flushParagraph()
            blocks += MdBlock.ListItem(
                marker = "•",
                text = bullet.groupValues[2].trim(),
                indent = bullet.groupValues[1].length / 2,
            )
            i++
            continue
        }
        val ordered = ORDERED_REGEX.matchEntire(line)
        if (ordered != null) {
            flushParagraph()
            blocks += MdBlock.ListItem(
                marker = ordered.groupValues[2] + ".",
                text = ordered.groupValues[3].trim(),
                indent = ordered.groupValues[1].length / 2,
            )
            i++
            continue
        }
        paragraph += line
        i++
    }
    flushParagraph()
    return blocks
}

fun parseInline(text: String): List<InlinePart> {
    val result = mutableListOf<InlinePart>()
    val buffer = StringBuilder()
    fun flush() {
        if (buffer.isNotEmpty()) {
            result += InlinePart.Text(buffer.toString())
            buffer.clear()
        }
    }
    var i = 0
    while (i < text.length) {
        if (text.startsWith("\\(", i)) {
            val end = text.indexOf("\\)", i + 2)
            if (end > i + 2) {
                flush()
                result += InlinePart.Math(text.substring(i + 2, end))
                i = end + 2
                continue
            }
        }
        if (text[i] == '$') {
            val end = findInlineDollarClose(text, i)
            if (end > i + 1) {
                flush()
                result += InlinePart.Math(text.substring(i + 1, end))
                i = end + 1
                continue
            }
        }
        if (text[i] == '`') {
            val end = text.indexOf('`', i + 1)
            if (end > i + 1) {
                flush()
                result += InlinePart.Code(text.substring(i + 1, end))
                i = end + 1
                continue
            }
        }
        if (text.startsWith("**", i)) {
            val end = text.indexOf("**", i + 2)
            if (end > i + 2) {
                flush()
                result += InlinePart.Bold(text.substring(i + 2, end))
                i = end + 2
                continue
            }
        }
        buffer.append(text[i])
        i++
    }
    flush()
    return result
}

/** Finds the closing `$` of an inline `$...$` formula, rejecting currency-like false positives. */
private fun findInlineDollarClose(text: String, open: Int): Int {
    if (open + 1 >= text.length) return -1
    val first = text[open + 1]
    if (first.isWhitespace() || first == '$') return -1
    var j = open + 1
    while (j < text.length) {
        val c = text[j]
        if (c == '\n') return -1
        if (c == '$' && text[j - 1] != ' ' && text[j - 1] != '\\') {
            val next = text.getOrNull(j + 1)
            if (next != null && next.isDigit()) return -1
            return j
        }
        if (c == '`' ) return -1
        j++
    }
    return -1
}

/** Serialises inline parts into the JSON segment list consumed by the KaTeX paragraph WebView. */
internal fun paragraphSegmentsJson(parts: List<InlinePart>): String {
    val array = kotlinx.serialization.json.buildJsonArray {
        parts.forEach { part ->
            add(
                kotlinx.serialization.json.buildJsonObject {
                    when (part) {
                        is InlinePart.Text -> {
                            put("t", kotlinx.serialization.json.JsonPrimitive("t"))
                            put("v", kotlinx.serialization.json.JsonPrimitive(part.text))
                        }

                        is InlinePart.Bold -> {
                            put("t", kotlinx.serialization.json.JsonPrimitive("b"))
                            put("v", kotlinx.serialization.json.JsonPrimitive(part.text))
                        }

                        is InlinePart.Code -> {
                            put("t", kotlinx.serialization.json.JsonPrimitive("c"))
                            put("v", kotlinx.serialization.json.JsonPrimitive(part.text))
                        }

                        is InlinePart.Math -> {
                            put("t", kotlinx.serialization.json.JsonPrimitive("m"))
                            put("v", kotlinx.serialization.json.JsonPrimitive(part.expr))
                        }
                    }
                },
            )
        }
    }
    return array.toString()
}

private fun buildInline(
    text: String,
    style: TextStyle,
    appendCursor: Boolean,
): AnnotatedString {
    val inline = parseInline(text)
    val codeSize = if (style.fontSize.value >= 16f) 14.sp else 13.sp
    return buildAnnotatedString {
        inline.forEach { part ->
            when (part) {
                is InlinePart.Text -> append(part.text)
                is InlinePart.Code -> withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = codeSize,
                        background = CodexColors.CodeBlock,
                        color = CodexColors.TextPrimary,
                    ),
                ) { append(part.text) }

                is InlinePart.Bold -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(part.text)
                }

                is InlinePart.Math -> withStyle(SpanStyle(fontFamily = FontFamily.Serif)) {
                    append(latexToPlain(part.expr))
                }
            }
        }
        if (appendCursor) append("▍")
    }
}

@Composable
fun MarkdownText(
    text: String,
    modifier: Modifier = Modifier,
    streaming: Boolean = false,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    color: androidx.compose.ui.graphics.Color = CodexColors.TextPrimary,
) {
    val blocks = remember(text) { parseMarkdown(text) }
    val typography = MaterialTheme.typography
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (blocks.isEmpty() && streaming) {
            Text(text = "▍", style = style, color = CodexColors.TextSecondary)
        }
        blocks.forEachIndexed { index, block ->
            val isLast = index == blocks.lastIndex
            when (block) {
                is MdBlock.Paragraph -> {
                    val parts = remember(block.text) { parseInline(block.text) }
                    if (!streaming && parts.any { it is InlinePart.Math }) {
                        val segments = remember(block.text, parts) { paragraphSegmentsJson(parts) }
                        KatexParagraph(segmentsJson = segments)
                    } else {
                        val annotated = remember(block.text, streaming, isLast, style) {
                            buildInline(block.text, style, streaming && isLast)
                        }
                        Text(text = annotated, style = style, color = color)
                    }
                }

                is MdBlock.MathBlock -> {
                    if (streaming) {
                        Text(text = latexToPlain(block.expr), style = style, color = color)
                    } else {
                        KatexBlock(expr = block.expr, displayMode = true)
                    }
                }

                is MdBlock.Heading -> Text(
                    text = buildInline(block.text, style, streaming && isLast),
                    style = when (block.level) {
                        1 -> typography.titleLarge
                        2 -> typography.titleMedium
                        else -> typography.titleSmall
                    },
                    fontWeight = FontWeight.SemiBold,
                    color = color,
                )

                is MdBlock.ListItem -> {
                    val parts = remember(block.text) { parseInline(block.text) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (block.indent * 18).dp),
                    ) {
                        Text(
                            text = block.marker,
                            style = style,
                            color = CodexColors.TextSecondary,
                            modifier = Modifier.widthIn(min = 22.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        if (!streaming && parts.any { it is InlinePart.Math }) {
                            val segments = remember(block.text, parts) { paragraphSegmentsJson(parts) }
                            KatexParagraph(segmentsJson = segments, modifier = Modifier.weight(1f), minHeightDp = 24)
                        } else {
                            val annotated = remember(block.text, streaming, isLast, style) {
                                buildInline(block.text, style, streaming && isLast)
                            }
                            Text(text = annotated, style = style, color = color, modifier = Modifier.weight(1f))
                        }
                    }
                }

                is MdBlock.CodeBlock -> CodeBlockView(block)
            }
        }
    }
}

@Composable
private fun CodeBlockView(block: MdBlock.CodeBlock) {
    val clipboard = LocalClipboardManager.current
    val highlighted = remember(block.code, block.language) { CodeSyntax.highlight(block.code, block.language) }
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1500)
            copied = false
        }
    }
    Surface(
        color = CodexColors.CodeBlock,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = block.language.ifBlank { "code" },
                    style = MaterialTheme.typography.labelSmall,
                    color = CodexColors.TextMuted,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clickable {
                            clipboard.setText(AnnotatedString(block.code))
                            copied = true
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Default.Check else Icons.Outlined.ContentCopy,
                        contentDescription = L10n.t("复制代码", "複製程式碼", "Copy code"),
                        tint = CodexColors.TextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            SelectionContainer {
                Text(
                    text = highlighted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp,
                    lineHeight = 22.sp,
                    color = CodexColors.TextPrimary,
                    softWrap = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                )
            }
        }
    }
}
