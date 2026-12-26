// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui.components

import com.kkkzheli.codexandroid.app.L10n

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ListAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kkkzheli.codexandroid.R
import com.kkkzheli.codexandroid.protocol.ChatItem
import com.kkkzheli.codexandroid.protocol.FileChangeEntry
import com.kkkzheli.codexandroid.protocol.PlanStep
import com.kkkzheli.codexandroid.ui.MarkdownText
import com.kkkzheli.codexandroid.ui.formatDuration
import com.kkkzheli.codexandroid.ui.theme.CodexColors

const val COLLAPSED_OUTPUT_LINES = 30
const val MAX_OUTPUT_LINES = 200

private val AddColor = CodexColors.DiffAdd
private val DeleteColor = CodexColors.DiffDelete
private val UpdateColor = CodexColors.DiffHunk
private val WarningColor = CodexColors.Warning
private val OutputSurface = Color(0xFF1E1E1E)

@Composable
fun UserMessageBubble(text: String, modifier: Modifier = Modifier) {
    val clipboard = LocalClipboardManager.current
    BoxWithConstraints(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.TopEnd) {
        val maxBubbleWidth = maxWidth * 0.86f
        Column(horizontalAlignment = Alignment.End) {
            Surface(
                color = CodexColors.UserBubble,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.widthIn(max = maxBubbleWidth),
            ) {
                SelectionContainer {
                    Text(
                        text = text,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(28.dp)
                    .clickable { clipboard.setText(AnnotatedString(text)) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = L10n.t("复制", "複製", "Copy"),
                    tint = CodexColors.TextSecondary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
fun ReasoningCard(
    summary: List<String>,
    content: List<String>,
    streaming: Boolean,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val visibleSummary = summary.filter { it.isNotBlank() }
    val visibleContent = content.filter { it.isNotBlank() }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (streaming) {
                ShimmerText(
                    text = stringResource(R.string.session_reasoning_streaming),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Lightbulb,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                    tint = CodexColors.TextSecondary,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.session_reasoning_title),
                    style = MaterialTheme.typography.bodyMedium,
                    color = CodexColors.TextSecondary,
                    modifier = Modifier.weight(1f),
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                tint = CodexColors.TextSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
        if (expanded) {
            Column(
                modifier = Modifier.padding(start = 23.dp, end = 8.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                visibleSummary.forEach { part ->
                    Text(
                        text = part,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CodexColors.TextSecondary,
                    )
                }
                if (visibleContent.isNotEmpty()) {
                    if (visibleSummary.isNotEmpty()) {
                        HorizontalDivider(color = CodexColors.Divider)
                        Text(
                            text = stringResource(R.string.session_reasoning_detail),
                            style = MaterialTheme.typography.labelSmall,
                            color = CodexColors.TextMuted,
                        )
                    }
                    visibleContent.forEach { part ->
                        Text(
                            text = part,
                            style = MaterialTheme.typography.bodyMedium,
                            color = CodexColors.TextSecondary,
                        )
                    }
                }
                if (visibleSummary.isEmpty() && visibleContent.isEmpty()) {
                    Text(
                        text = stringResource(R.string.session_reasoning_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = CodexColors.TextMuted,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    Surface(
        color = CodexColors.CodeBlock,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                icon()
                Spacer(Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = CodexColors.TextSecondary,
                    modifier = Modifier.weight(1f),
                )
                trailing()
            }
            content()
        }
    }
}

@Composable
fun PlanTextCard(text: String, modifier: Modifier = Modifier) {
    SectionCard(
        title = stringResource(R.string.session_plan_title),
        icon = {
            Icon(
                imageVector = Icons.Outlined.ListAlt,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = CodexColors.TextSecondary,
            )
        },
        modifier = modifier,
    ) {
        MarkdownText(text = text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun PlanStepsCard(steps: List<PlanStep>, modifier: Modifier = Modifier) {
    SectionCard(
        title = stringResource(R.string.session_plan_title),
        icon = {
            Icon(
                imageVector = Icons.Outlined.ListAlt,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = CodexColors.TextSecondary,
            )
        },
        modifier = modifier,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            steps.forEach { step ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    when (step.status) {
                        "completed" -> Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = CodexColors.Accent,
                        )

                        "inProgress" -> Icon(
                            imageVector = Icons.Default.Autorenew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = CodexColors.Accent,
                        )

                        else -> Icon(
                            imageVector = Icons.Default.RadioButtonUnchecked,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = CodexColors.TextMuted,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = step.step,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (step.status == "completed") CodexColors.TextSecondary else CodexColors.TextPrimary,
                    )
                }
            }
        }
    }
}

@Composable
fun CommandCard(item: ChatItem.CommandExecution, modifier: Modifier = Modifier) {
    var expanded by remember(item.id) { mutableStateOf(false) }
    SectionCard(
        title = stringResource(R.string.session_command_title),
        icon = {
            Icon(
                imageVector = Icons.Default.Terminal,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
                tint = CodexColors.TextSecondary,
            )
        },
        modifier = modifier,
        trailing = { CommandStatusText(status = item.status, exitCode = item.exitCode) },
    ) {
        SelectionContainer {
            Text(
                text = item.command.ifBlank { "…" },
                fontFamily = FontFamily.Monospace,
                fontSize = 14.sp,
                lineHeight = 21.sp,
                color = CodexColors.TextPrimary,
                softWrap = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            )
        }
        item.cwd?.takeIf { it.isNotBlank() }?.let { cwd ->
            Text(
                text = cwd,
                style = MaterialTheme.typography.labelSmall,
                color = CodexColors.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (item.output.isNotEmpty()) {
            val lines = item.output.split("\n")
            val shown = if (expanded) lines.takeLast(MAX_OUTPUT_LINES) else lines.takeLast(COLLAPSED_OUTPUT_LINES)
            val truncated = expanded && lines.size > MAX_OUTPUT_LINES
            Surface(
                color = OutputSurface,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                SelectionContainer {
                    Text(
                        text = shown.joinToString("\n"),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        color = Color(0xFFD6D6D6),
                        softWrap = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(12.dp),
                    )
                }
            }
            if (truncated) {
                Text(
                    text = stringResource(R.string.session_command_truncated, MAX_OUTPUT_LINES),
                    style = MaterialTheme.typography.labelSmall,
                    color = CodexColors.TextMuted,
                )
            }
            if (lines.size > COLLAPSED_OUTPUT_LINES) {
                TextButton(
                    onClick = { expanded = !expanded },
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Text(
                        text = if (expanded) {
                            stringResource(R.string.session_command_collapse)
                        } else {
                            stringResource(R.string.session_command_expand, lines.size)
                        },
                        color = CodexColors.AccentSoft,
                    )
                }
            }
        }
        item.durationMs?.let { duration ->
            Text(
                text = formatDuration(duration),
                style = MaterialTheme.typography.labelSmall,
                color = CodexColors.TextMuted,
            )
        }
    }
}

@Composable
private fun CommandStatusText(status: String, exitCode: Int?) {
    val exitSuffix = exitCode?.let { " · " + stringResource(R.string.session_command_exit_code, it) }.orEmpty()
    val (label, color) = when (status) {
        "inProgress" -> stringResource(R.string.session_command_status_in_progress) to CodexColors.AccentSoft
        "completed" -> (stringResource(R.string.session_command_status_completed) + exitSuffix) to CodexColors.DiffAdd
        "failed" -> (stringResource(R.string.session_command_status_failed) + exitSuffix) to CodexColors.Danger
        "declined" -> stringResource(R.string.session_command_status_declined) to CodexColors.Danger
        else -> status to CodexColors.TextSecondary
    }
    Text(text = label, style = MaterialTheme.typography.labelSmall, color = color)
}

@Composable
fun FileChangeCard(item: ChatItem.FileChange, modifier: Modifier = Modifier) {
    SectionCard(
        title = stringResource(R.string.session_file_title),
        icon = {
            Icon(
                imageVector = Icons.Default.Description,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
                tint = CodexColors.TextSecondary,
            )
        },
        modifier = modifier,
        trailing = {
            Text(
                text = patchStatusLabel(item.status),
                style = MaterialTheme.typography.labelSmall,
                color = when (item.status) {
                    "failed", "declined" -> CodexColors.Danger
                    "completed" -> CodexColors.DiffAdd
                    else -> CodexColors.TextSecondary
                },
            )
        },
    ) {
        item.changes.forEach { change -> FileChangeRow(change) }
        if (item.output.isNotBlank()) {
            Text(
                text = item.output.trim().lines().takeLast(5).joinToString("\n"),
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                color = CodexColors.TextSecondary,
            )
        }
    }
}

@Composable
private fun patchStatusLabel(status: String): String = when (status) {
    "inProgress" -> stringResource(R.string.session_command_status_in_progress)
    "completed" -> stringResource(R.string.session_command_status_completed)
    "failed" -> stringResource(R.string.session_command_status_failed)
    "declined" -> stringResource(R.string.session_command_status_declined)
    else -> status
}

@Composable
private fun FileChangeRow(change: FileChangeEntry) {
    var expanded by remember(change.path) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FileKindChip(change.kind)
            Spacer(Modifier.width(8.dp))
            Text(
                text = change.path,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                color = CodexColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        if (change.diff.isNotBlank()) {
            TextButton(
                onClick = { expanded = !expanded },
                contentPadding = PaddingValues(0.dp),
            ) {
                Text(
                    text = stringResource(
                        if (expanded) R.string.session_file_hide_diff else R.string.session_file_show_diff,
                    ),
                    color = CodexColors.AccentSoft,
                )
            }
            if (expanded) {
                DiffSurface(change.diff)
            }
        }
    }
}

@Composable
private fun DiffSurface(diff: String) {
    val lines = diff.split("\n")
    val shown = lines.takeLast(MAX_OUTPUT_LINES)
    val truncated = lines.size > MAX_OUTPUT_LINES
    val neutral = CodexColors.TextSecondary
    val annotated = buildAnnotatedString {
        shown.forEachIndexed { index, line ->
            if (index > 0) append("\n")
            val color = when {
                line.startsWith("+++") || line.startsWith("---") -> neutral
                line.startsWith("+") -> AddColor
                line.startsWith("-") -> DeleteColor
                line.startsWith("@@") -> UpdateColor
                else -> neutral
            }
            withStyle(SpanStyle(color = color)) { append(line) }
        }
    }
    Surface(
        color = OutputSurface,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        SelectionContainer {
            Text(
                text = annotated,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                lineHeight = 20.sp,
                softWrap = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp),
            )
        }
    }
    if (truncated) {
        Text(
            text = stringResource(R.string.session_command_truncated, MAX_OUTPUT_LINES),
            style = MaterialTheme.typography.labelSmall,
            color = neutral,
        )
    }
}

@Composable
private fun FileKindChip(kind: String) {
    val (label, color) = when (kind) {
        "add" -> stringResource(R.string.session_file_kind_add) to AddColor
        "delete" -> stringResource(R.string.session_file_kind_delete) to DeleteColor
        "update" -> stringResource(R.string.session_file_kind_update) to UpdateColor
        else -> kind to CodexColors.TextSecondary
    }
    Surface(
        color = Color(0xFF3A3A3A),
        shape = RoundedCornerShape(6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
fun UnknownItem(type: String, modifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.session_unknown_item, type),
        style = MaterialTheme.typography.bodySmall,
        color = CodexColors.TextMuted,
        modifier = modifier,
    )
}

@Composable
fun WarningBanner(message: String, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Icon(
            imageVector = Icons.Default.WarningAmber,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = WarningColor,
        )
        Spacer(Modifier.width(6.dp))
        Text(text = message, style = MaterialTheme.typography.bodySmall, color = WarningColor)
    }
}

@Composable
fun ErrorBanner(message: String, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Icon(
            imageVector = Icons.Default.ErrorOutline,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = CodexColors.Danger,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = CodexColors.Danger,
        )
    }
}
