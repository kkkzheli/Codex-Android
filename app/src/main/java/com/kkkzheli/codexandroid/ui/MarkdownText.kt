package com.kkkzheli.codexandroid.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

sealed interface MdBlock {
    data class Paragraph(val text: String) : MdBlock
    data class CodeBlock(val language: String, val code: String) : MdBlock
    data class Heading(val level: Int, val text: String) : MdBlock
}

sealed interface InlinePart {
    data class Text(val text: String) : InlinePart
    data class Code(val text: String) : InlinePart
    data class Bold(val text: String) : InlinePart
}

private val HEADING_REGEX = Regex("^(#{1,6})\\s+(.*)$")

fun parseMarkdown(text: String): List<MdBlock> {
    val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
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
        val heading = HEADING_REGEX.matchEntire(line)
        if (heading != null) {
            flushParagraph()
            blocks += MdBlock.Heading(heading.groupValues[1].length, heading.groupValues[2].trim())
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

@Composable
fun MarkdownText(
    text: String,
    modifier: Modifier = Modifier,
    streaming: Boolean = false,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
) {
    val blocks = remember(text) { parseMarkdown(text) }
    val codeBackground = MaterialTheme.colorScheme.surfaceVariant
    val contentColor = MaterialTheme.colorScheme.onSurface
    val typography = MaterialTheme.typography
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (blocks.isEmpty() && streaming) {
            Text(text = "▍", style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        blocks.forEachIndexed { index, block ->
            val isLast = index == blocks.lastIndex
            when (block) {
                is MdBlock.Paragraph -> {
                    val inline = remember(block.text) { parseInline(block.text) }
                    val annotated = buildAnnotatedString {
                        inline.forEach { part ->
                            when (part) {
                                is InlinePart.Text -> append(part.text)
                                is InlinePart.Code -> withStyle(
                                    SpanStyle(fontFamily = FontFamily.Monospace, background = codeBackground, color = contentColor),
                                ) { append(part.text) }

                                is InlinePart.Bold -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                    append(part.text)
                                }
                            }
                        }
                        if (streaming && isLast) append("▍")
                    }
                    Text(text = annotated, style = style, color = contentColor)
                }

                is MdBlock.Heading -> Text(
                    text = block.text,
                    style = when (block.level) {
                        1 -> typography.titleLarge
                        2 -> typography.titleMedium
                        else -> typography.titleSmall
                    },
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor,
                )

                is MdBlock.CodeBlock -> CodeBlockView(block)
            }
        }
    }
}

@Composable
private fun CodeBlockView(block: MdBlock.CodeBlock) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (block.language.isNotBlank()) {
                Text(
                    text = block.language,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SelectionContainer {
                Text(
                    text = block.code,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                    softWrap = false,
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                )
            }
        }
    }
}
