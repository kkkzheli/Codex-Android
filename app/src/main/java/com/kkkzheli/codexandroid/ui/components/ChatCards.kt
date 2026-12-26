package com.kkkzheli.codexandroid.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.kkkzheli.codexandroid.R
import com.kkkzheli.codexandroid.protocol.ChatItem
import com.kkkzheli.codexandroid.protocol.FileChangeEntry
import com.kkkzheli.codexandroid.protocol.PlanStep
import com.kkkzheli.codexandroid.ui.formatDuration
import com.kkkzheli.codexandroid.ui.MarkdownText

const val COLLAPSED_OUTPUT_LINES = 30
const val MAX_OUTPUT_LINES = 200

private val AddColor = Color(0xFF7EE787)
private val DeleteColor = Color(0xFFFF7B72)
private val UpdateColor = Color(0xFF79C0FF)
private val WarningColor = Color(0xFFFFC857)

@Composable
fun UserMessageBubble(text: String, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 4.dp),
            modifier = Modifier.widthIn(max = 560.dp),
        ) {
            SelectionContainer {
                Text(
                    text = text,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.bodyLarge,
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
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (streaming) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                } else {
                    Icon(
                        imageVector = Icons.Default.Lightbulb,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(
                        if (streaming) R.string.session_reasoning_streaming else R.string.session_reasoning_title,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (expanded) {
                Column(
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    visibleSummary.forEach { part ->
                        Text(
                            text = part,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (visibleContent.isNotEmpty()) {
                        if (visibleSummary.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                            Text(
                                text = stringResource(R.string.session_reasoning_detail),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        visibleContent.forEach { part ->
                            Text(
                                text = part,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (visibleSummary.isEmpty() && visibleContent.isEmpty()) {
                        Text(
                            text = stringResource(R.string.session_reasoning_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PlanTextCard(text: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.session_plan_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            MarkdownText(text = text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun PlanStepsCard(steps: List<PlanStep>, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(R.string.session_plan_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            steps.forEach { step ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    when (step.status) {
                        "completed" -> Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )

                        "inProgress" -> Icon(
                            imageVector = Icons.Default.Autorenew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )

                        else -> Icon(
                            imageVector = Icons.Default.RadioButtonUnchecked,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = step.step,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (step.status == "completed") {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun CommandCard(item: ChatItem.CommandExecution, modifier: Modifier = Modifier) {
    var expanded by remember(item.id) { mutableStateOf(false) }
    val contentColor = MaterialTheme.colorScheme.onSurfaceVariant
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Terminal,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = contentColor,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.session_command_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = contentColor,
                    modifier = Modifier.weight(1f),
                )
                CommandStatusText(status = item.status, exitCode = item.exitCode)
            }
            SelectionContainer {
                Text(
                    text = item.command.ifBlank { "…" },
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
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
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (item.output.isNotEmpty()) {
                val lines = item.output.split("\n")
                val shown = if (expanded) lines.takeLast(MAX_OUTPUT_LINES) else lines.takeLast(COLLAPSED_OUTPUT_LINES)
                val truncated = expanded && lines.size > MAX_OUTPUT_LINES
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    SelectionContainer {
                        Text(
                            text = shown.joinToString("\n"),
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            softWrap = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(10.dp),
                        )
                    }
                }
                if (truncated) {
                    Text(
                        text = stringResource(R.string.session_command_truncated, MAX_OUTPUT_LINES),
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor,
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
                        )
                    }
                }
            }
            item.durationMs?.let { duration ->
                Text(
                    text = formatDuration(duration),
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor,
                )
            }
        }
    }
}

@Composable
private fun CommandStatusText(status: String, exitCode: Int?) {
    val exitSuffix = exitCode?.let { " · " + stringResource(R.string.session_command_exit_code, it) }.orEmpty()
    val (label, color) = when (status) {
        "inProgress" -> stringResource(R.string.session_command_status_in_progress) to MaterialTheme.colorScheme.primary
        "completed" -> (stringResource(R.string.session_command_status_completed) + exitSuffix) to MaterialTheme.colorScheme.primary
        "failed" -> (stringResource(R.string.session_command_status_failed) + exitSuffix) to MaterialTheme.colorScheme.error
        "declined" -> stringResource(R.string.session_command_status_declined) to MaterialTheme.colorScheme.error
        else -> status to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(text = label, style = MaterialTheme.typography.labelSmall, color = color)
}

@Composable
fun FileChangeCard(item: ChatItem.FileChange, modifier: Modifier = Modifier) {
    val contentColor = MaterialTheme.colorScheme.onSurfaceVariant
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Description,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = contentColor,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.session_file_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = contentColor,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = patchStatusLabel(item.status),
                    style = MaterialTheme.typography.labelSmall,
                    color = when (item.status) {
                        "failed", "declined" -> MaterialTheme.colorScheme.error
                        else -> contentColor
                    },
                )
            }
            item.changes.forEach { change -> FileChangeRow(change) }
            if (item.output.isNotBlank()) {
                Text(
                    text = item.output.trim().lines().takeLast(5).joinToString("\n"),
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor,
                )
            }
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
                style = MaterialTheme.typography.bodySmall,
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
                )
            }
            if (expanded) {
                val lines = change.diff.split("\n")
                val shown = lines.takeLast(MAX_OUTPUT_LINES)
                val truncated = lines.size > MAX_OUTPUT_LINES
                val neutral = MaterialTheme.colorScheme.onSurfaceVariant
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
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    SelectionContainer {
                        Text(
                            text = annotated,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            softWrap = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(10.dp),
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
        }
    }
}

@Composable
private fun FileKindChip(kind: String) {
    val (label, color) = when (kind) {
        "add" -> stringResource(R.string.session_file_kind_add) to AddColor
        "delete" -> stringResource(R.string.session_file_kind_delete) to DeleteColor
        "update" -> stringResource(R.string.session_file_kind_update) to UpdateColor
        else -> kind to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        color = MaterialTheme.colorScheme.surface,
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
        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
            tint = MaterialTheme.colorScheme.error,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
}
