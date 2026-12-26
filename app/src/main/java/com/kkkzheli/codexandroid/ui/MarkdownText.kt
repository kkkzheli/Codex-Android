package com.kkkzheli.codexandroid.ui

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
}

sealed interface InlinePart {
    data class Text(val text: String) : InlinePart
    data class Code(val text: String) : InlinePart
    data class Bold(val text: String) : InlinePart
}

private val HEADING_REGEX = Regex("^(#{1,6})\\s+(.*)$")
private val BULLET_REGEX = Regex("^( *)[-*+]\\s+(.*)$")
private val ORDERED_REGEX = Regex("^( *)(\\d+)[.)]\\s+(.*)$")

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
                    val annotated = remember(block.text, streaming, isLast, style) {
                        buildInline(block.text, style, streaming && isLast)
                    }
                    Text(text = annotated, style = style, color = color)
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
                    val annotated = remember(block.text, streaming, isLast, style) {
                        buildInline(block.text, style, streaming && isLast)
                    }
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
                        Text(text = annotated, style = style, color = color, modifier = Modifier.weight(1f))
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
                        contentDescription = "复制代码",
                        tint = CodexColors.TextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            SelectionContainer {
                Text(
                    text = block.code,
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
