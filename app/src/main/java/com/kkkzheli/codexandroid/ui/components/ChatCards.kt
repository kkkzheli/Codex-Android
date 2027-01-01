// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui.components

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ListAlt
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.kkkzheli.codexandroid.app.L10n
import java.io.File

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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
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
import com.kkkzheli.codexandroid.runtime.RuntimePaths
import com.kkkzheli.codexandroid.ui.MarkdownText
import com.kkkzheli.codexandroid.ui.formatDuration
import com.kkkzheli.codexandroid.ui.formatTurnTimestamp
import com.kkkzheli.codexandroid.ui.theme.CodexColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

const val COLLAPSED_OUTPUT_LINES = 30
const val MAX_OUTPUT_LINES = 200

private val AddColor = CodexColors.DiffAdd
private val DeleteColor = CodexColors.DiffDelete
private val UpdateColor = CodexColors.DiffHunk
private val WarningColor = CodexColors.Warning
private val OutputSurface = Color(0xFF1E1E1E)

@Composable
fun UserMessageBubble(text: String, modifier: Modifier = Modifier, timestampMs: Long? = null) {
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (timestampMs != null) {
                    Text(
                        text = formatTurnTimestamp(timestampMs),
                        fontSize = 11.sp,
                        color = CodexColors.TextSecondary,
                        modifier = Modifier.padding(top = 2.dp, end = 2.dp),
                    )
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
}

@Composable
fun ReasoningCard(
    summary: List<String>,
    content: List<String>,
    streaming: Boolean,
    modifier: Modifier = Modifier,
    startedAtMs: Long? = null,
    durationMs: Long? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    val display = buildReasoningDisplay(summary, content)
    val pulse = rememberInfiniteTransition(label = "reasoning-glyph")
    val glyphAlpha by pulse.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "reasoning-glyph-alpha",
    )
    val liveNow by produceState(
        System.currentTimeMillis(),
        streaming,
        startedAtMs,
        durationMs,
    ) {
        if (streaming && durationMs == null && startedAtMs != null) {
            while (true) {
                value = System.currentTimeMillis()
                delay(100L)
            }
        } else {
            value = System.currentTimeMillis()
        }
    }
    val elapsedMs = thinkingElapsedMs(startedAtMs, liveNow, streaming, durationMs)
    val timingText = elapsedMs?.let { formatThinkingDuration(it) }
    val titleText = when {
        streaming && timingText != null -> L10n.t(
            "正在思考 $timingText",
            "正在思考 $timingText",
            "Thinking $timingText",
        )
        streaming -> stringResource(R.string.session_reasoning_streaming)
        timingText != null -> L10n.t(
            "已思考 $timingText",
            "已思考 $timingText",
            "Thought for $timingText",
        )
        else -> stringResource(R.string.session_reasoning_title)
    }
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
        label = "reasoning-arrow",
    )
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable { expanded = !expanded }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_thinking_glyph),
                contentDescription = null,
                modifier = Modifier
                    .size(16.dp)
                    .alpha(if (streaming) glyphAlpha else 0.85f),
                tint = if (streaming) CodexColors.TextPrimary else CodexColors.TextSecondary,
            )
            Spacer(Modifier.width(8.dp))
            if (streaming) {
                ShimmerText(
                    text = titleText,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CodexColors.TextSecondary,
                    modifier = Modifier.weight(1f),
                )
            }
            Icon(
                imageVector = Icons.Default.ExpandMore,
                contentDescription = stringResource(R.string.session_reasoning_toggle),
                tint = CodexColors.TextSecondary,
                modifier = Modifier
                    .size(18.dp)
                    .rotate(arrowRotation),
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(140)) +
                expandVertically(
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
                ) +
                scaleIn(
                    initialScale = 0.94f,
                    animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
                ),
            exit = fadeOut(tween(110)) +
                shrinkVertically(
                    animationSpec = spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow),
                ),
        ) {
            Row(
                modifier = Modifier
                    .padding(start = 7.dp, end = 4.dp, bottom = 6.dp)
                    .drawBehind {
                        drawRect(
                            color = CodexColors.Divider,
                            topLeft = Offset.Zero,
                            size = Size(2.dp.toPx(), size.height),
                        )
                    }
                    .padding(start = 13.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (display.summary.isNotEmpty() || display.content.isNotEmpty()) {
                        SelectionContainer {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                display.summary.forEach { part ->
                                    Text(
                                        text = part,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = CodexColors.TextSecondary,
                                    )
                                }
                                if (display.content.isNotEmpty()) {
                                    if (display.summary.isNotEmpty()) {
                                        HorizontalDivider(color = CodexColors.Divider)
                                        Text(
                                            text = stringResource(R.string.session_reasoning_detail),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = CodexColors.TextMuted,
                                        )
                                    }
                                    display.content.forEach { part ->
                                        Text(
                                            text = part,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = CodexColors.TextSecondary,
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = stringResource(
                                if (streaming) R.string.session_reasoning_waiting else R.string.session_reasoning_empty,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = CodexColors.TextMuted,
                        )
                    }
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

private val GENERATED_IMAGE_PATH = Regex("\"path\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")

/** Extracts the saved file name from a `kzlphoneuse.generate_image` tool result. */
internal fun generatedImageName(tool: String, resultText: String?): String? {
    if (tool != "generate_image" || resultText.isNullOrBlank()) return null
    // Older Codex app-server builds wrapped the MCP result JSON as an escaped string; unwrap a few
    // levels so both the compact and the legacy escaped result formats resolve to the same path.
    var normalized = resultText.replace("\\/", "/")
    repeat(4) { normalized = normalized.replace("\\\"", "\"").replace("\\\\", "\\") }
    val raw = GENERATED_IMAGE_PATH.find(normalized)?.groupValues?.get(1)?.replace("\\/", "/") ?: return null
    if (!raw.startsWith("/root/workspace/generated/") || raw.contains("/../") || raw.endsWith("/..")) return null
    val name = raw.substringAfterLast('/')
    return name.takeIf { it.isNotBlank() && it != "." && it != ".." && it.matches(Regex("[A-Za-z0-9._-]+")) }
}

@Composable
private fun GeneratedImagePreview(fileName: String) {
    val context = LocalContext.current
    var attempted by remember(fileName) { mutableStateOf(false) }
    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, fileName) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val file = File(RuntimePaths.from(context).rootfs, "root/workspace/generated/$fileName")
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                var sample = 1
                while (bounds.outWidth / sample > 2560 || bounds.outHeight / sample > 2560) sample *= 2
                BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
            }.getOrNull()
        }
        attempted = true
    }
    val image = bitmap
    if (image != null) {
        Image(
            bitmap = image.asImageBitmap(),
            contentDescription = L10n.t("生成的图片", "生成的圖片", "Generated image"),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 440.dp)
                .clip(RoundedCornerShape(12.dp)),
        )
    } else {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF1E1E1E)),
            contentAlignment = Alignment.Center,
        ) {
            if (attempted) {
                Icon(
                    imageVector = Icons.Outlined.Image,
                    contentDescription = null,
                    tint = CodexColors.TextSecondary,
                    modifier = Modifier.size(28.dp),
                )
            } else {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                    color = CodexColors.Accent,
                )
            }
        }
    }
}

@Composable
fun McpToolCallCard(
    item: ChatItem.McpToolCall,
    onReauth: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var expanded by remember(item.id) { mutableStateOf(item.status == "failed") }
    var showArgs by remember(item.id) { mutableStateOf(false) }
    var showResult by remember(item.id) { mutableStateOf(false) }
    val title = item.appName?.takeIf { it.isNotBlank() } ?: item.server.ifBlank { L10n.t("工具调用", "工具呼叫", "Tool call") }
    val toolLabel = item.actionName?.takeIf { it.isNotBlank() }?.let { "${item.tool} · ${it}" } ?: item.tool.replace('.', ' ').replace('_', ' ')
    val failed = item.status == "failed" || !item.error.isNullOrBlank()
    val inProgress = item.status == "inProgress"
    val generatedImage = remember(item.resultText) { generatedImageName(item.tool, item.resultText) }
    val error = item.error?.takeIf { it.isNotBlank() }
    val reauthNeedle = error.orEmpty() + "\n" + item.resultText.orEmpty()
    val needsReauth = item.reauthUrl != null ||
        reauthNeedle.contains("reauth", ignoreCase = true) ||
        reauthNeedle.contains("unauthorized", ignoreCase = true) ||
        reauthNeedle.contains("UNAUTHORIZED") ||
        reauthNeedle.contains("重新认证") ||
        reauthNeedle.contains("OAuth", ignoreCase = true)
    Surface(
        color = CodexColors.CodeBlock,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth().animateContentSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { expanded = !expanded }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF343434)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SmartToy,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp),
                        tint = CodexColors.TextSecondary,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        color = CodexColors.TextPrimary,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (toolLabel.isNotBlank()) {
                        Text(
                            text = toolLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = CodexColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                when {
                    inProgress -> CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = CodexColors.TextSecondary,
                    )

                    failed -> Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = CodexColors.Danger,
                    )

                    item.status == "completed" -> Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = CodexColors.Accent,
                    )
                }
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = L10n.t(if (expanded) "收起详情" else "展开详情", if (expanded) "收起詳情" else "展開詳情", if (expanded) "Hide details" else "Show details"),
                    modifier = Modifier.size(18.dp),
                    tint = CodexColors.TextMuted,
                )
            }
            if (generatedImage != null && !inProgress) {
                GeneratedImagePreview(fileName = generatedImage)
            }
            if (inProgress) {
                val progressLine = item.progress.lastOrNull()
                if (progressLine != null) {
                    Text(
                        text = progressLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = CodexColors.TextSecondary,
                    )
                } else {
                    ShimmerText(
                        text = L10n.t("正在执行…", "正在執行…", "Running…"),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            if (error != null) {
                ErrorBanner(message = error)
            }
            if (needsReauth && (item.reauthUrl != null || item.server.isNotBlank()) && onReauth != null) {
                Text(
                    text = if (item.reauthUrl != null) {
                        L10n.t(
                            "该应用需要在 ChatGPT 中重新连接，点此打开连接页面。",
                            "該應用需要在 ChatGPT 中重新連線，點此開啟連線頁面。",
                            "This app needs to be reconnected on ChatGPT. Tap to open its connection page.",
                        )
                    } else {
                        L10n.t(
                            "该连接需要重新授权，点此在浏览器中重新登录。",
                            "該連線需要重新授權，點此在瀏覽器中重新登入。",
                            "This connection needs reauthorization. Tap to sign in again in the browser.",
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = CodexColors.TextSecondary,
                )
                TextButton(onClick = { onReauth.invoke(item.reauthUrl ?: item.server) }, contentPadding = PaddingValues(0.dp)) {
                    Text(
                        text = if (item.reauthUrl != null) {
                            L10n.t("重新连接应用", "重新連線應用", "Reconnect app")
                        } else {
                            L10n.t("重新认证", "重新認證", "Reauthorize")
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = CodexColors.AccentSoft,
                    )
                }
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val meta = buildList {
                        if (item.server.isNotBlank()) add(L10n.t("服务：${item.server}", "服務：${item.server}", "Server: ${item.server}"))
                        if (item.status.isNotBlank()) add(L10n.t("状态：${item.status}", "狀態：${item.status}", "Status: ${item.status}"))
                    }.joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelSmall,
                            color = CodexColors.TextMuted,
                        )
                    }
                    if (item.arguments.isNotBlank()) {
                        TextButton(
                            onClick = { showArgs = !showArgs },
                            contentPadding = PaddingValues(0.dp),
                        ) {
                            Text(
                                text = L10n.t(if (showArgs) "收起参数" else "查看参数", if (showArgs) "收起參數" else "檢視參數", if (showArgs) "Hide arguments" else "Show arguments"),
                                style = MaterialTheme.typography.labelMedium,
                                color = CodexColors.AccentSoft,
                            )
                        }
                        if (showArgs) {
                            OutputBlock(text = item.arguments)
                        } else {
                            Text(
                                text = item.arguments.lineSequence().take(2).joinToString(" ").take(160),
                                style = MaterialTheme.typography.bodySmall,
                                color = CodexColors.TextMuted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (item.progress.size > 1) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            item.progress.dropLast(1).forEach { line ->
                                Text(
                                    text = "· $line",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CodexColors.TextMuted,
                                )
                            }
                        }
                    }
                    val result = item.resultText?.takeIf { it.isNotBlank() }
                    if (result != null) {
                        val lines = result.lines()
                        val truncated = lines.size > COLLAPSED_OUTPUT_LINES
                        val visible = when {
                            showResult || !truncated -> result
                            else -> lines.take(COLLAPSED_OUTPUT_LINES).joinToString("\n")
                        }
                        OutputBlock(text = visible)
                        if (truncated) {
                            TextButton(onClick = { showResult = !showResult }, contentPadding = PaddingValues(0.dp)) {
                                Text(
                                    text = if (showResult) {
                                        L10n.t("收起", "收起", "Collapse")
                                    } else {
                                        L10n.t("展开全部（共 ${lines.size} 行）", "展開全部（共 ${lines.size} 行）", "Show all (${lines.size} lines)")
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CodexColors.AccentSoft,
                                )
                            }
                        }
                    }
                    val duration = item.durationMs
                    if (duration != null && duration > 0 && !inProgress) {
                        Text(
                            text = formatDuration(duration),
                            style = MaterialTheme.typography.labelSmall,
                            color = CodexColors.TextMuted,
                        )
                    }
                }
            }
            if (!expanded) {
                item.resultText?.takeIf { it.isNotBlank() }?.let { result ->
                    val preview = result.lineSequence().take(2).joinToString(" ").take(160)
                    Surface(
                        color = OutputSurface,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = preview,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = CodexColors.TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OutputBlock(text: String) {
    Surface(
        color = OutputSurface,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        SelectionContainer {
            Text(
                text = text,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = CodexColors.TextPrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .horizontalScroll(rememberScrollState())
                    .padding(10.dp),
            )
        }
    }
}

@Composable
fun DynamicToolCallCard(item: ChatItem.DynamicToolCall, modifier: Modifier = Modifier) {
    val inProgress = item.status == "inProgress"
    SectionCard(
        title = L10n.t("工具调用", "工具呼叫", "Tool call"),
        icon = {
            Icon(
                imageVector = Icons.Outlined.ListAlt,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = CodexColors.TextSecondary,
            )
        },
        trailing = {
            when {
                inProgress -> CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = CodexColors.TextSecondary)
                item.success == false || item.status == "failed" -> Icon(Icons.Default.ErrorOutline, null, Modifier.size(16.dp), tint = CodexColors.Danger)
                else -> Icon(Icons.Default.CheckCircle, null, Modifier.size(16.dp), tint = CodexColors.Accent)
            }
        },
        modifier = modifier,
    ) {
        Text(
            text = item.tool.replace('_', ' '),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = CodexColors.TextPrimary,
        )
        item.output?.takeIf { it.isNotBlank() }?.let { OutputBlock(it) }
    }
}

@Composable
fun WebSearchCard(item: ChatItem.WebSearch, modifier: Modifier = Modifier) {
    SectionCard(
        title = L10n.t("网络搜索", "網路搜尋", "Web search"),
        icon = {
            Icon(
                imageVector = Icons.Outlined.Public,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = CodexColors.TextSecondary,
            )
        },
        modifier = modifier,
    ) {
        if (item.query.isNotBlank()) {
            Text(
                text = item.query,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = CodexColors.TextPrimary,
            )
        }
        item.url?.takeIf { it.isNotBlank() }?.let { url ->
            Text(
                text = url,
                style = MaterialTheme.typography.bodySmall,
                color = CodexColors.AccentSoft,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (item.results.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item.results.forEach { entry ->
                    Text(
                        text = "• " + entry.replace('\n', ' '),
                        style = MaterialTheme.typography.bodySmall,
                        color = CodexColors.TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ImageGeneratingPanel(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "imagegen")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(animation = tween(durationMillis = 1400, easing = LinearEasing)),
        label = "imagegen-progress",
    )
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(190.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF1E1E1E)),
    ) {
        val w = constraints.maxWidth.toFloat()
        val center = w * (progress * 2.2f - 0.6f)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color.Transparent, Color(0x26FFFFFF), Color.Transparent),
                        start = Offset(center - w * 0.3f, 0f),
                        end = Offset(center + w * 0.3f, 0f),
                    ),
                ),
        )
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Outlined.Draw,
                contentDescription = null,
                tint = CodexColors.TextSecondary,
                modifier = Modifier.size(26.dp),
            )
            Spacer(Modifier.height(8.dp))
            ShimmerText(
                text = L10n.t("正在生成图片…", "正在生成圖片…", "Generating image…"),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
fun ImageGenerationCard(item: ChatItem.ImageGeneration, modifier: Modifier = Modifier) {
    var expanded by remember(item.id) { mutableStateOf(false) }
    val inProgress = item.status == "inProgress" || item.status == "generating"
    val rootfsDir = File(LocalContext.current.filesDir, "runtime/rootfs")
    val bitmap = remember(item.id, item.savedPath, item.inlineResult) { loadItemBitmap(item.savedPath, item.inlineResult, rootfsDir) }
    Surface(
        color = CodexColors.CodeBlock,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth().animateContentSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Image,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = CodexColors.TextSecondary,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = L10n.t("图片生成", "圖片生成", "Image generation"),
                    style = MaterialTheme.typography.labelLarge,
                    color = CodexColors.TextSecondary,
                    modifier = Modifier.weight(1f),
                )
                when {
                    inProgress -> CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = CodexColors.TextSecondary)
                    item.failure != null || item.status == "failed" -> Icon(Icons.Default.ErrorOutline, null, Modifier.size(16.dp), tint = CodexColors.Danger)
                    else -> Icon(Icons.Default.CheckCircle, null, Modifier.size(16.dp), tint = CodexColors.Accent)
                }
            }
            if (inProgress) {
                ImageGeneratingPanel()
            }
            item.failure?.let { ErrorBanner(message = it) }
            item.revisedPrompt?.takeIf { it.isNotBlank() }?.let { prompt ->
                Text(
                    text = prompt,
                    style = MaterialTheme.typography.bodySmall,
                    color = CodexColors.TextSecondary,
                    maxLines = if (expanded) Int.MAX_VALUE else 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { expanded = !expanded },
                )
            }
            if (bitmap != null) {
                val visibleState = remember(bitmap) {
                    androidx.compose.animation.core.MutableTransitionState(false).apply { targetState = true }
                }
                AnimatedVisibility(
                    visibleState = visibleState,
                    enter = fadeIn(animationSpec = tween(350)) + scaleIn(initialScale = 0.94f, animationSpec = tween(350)),
                ) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = L10n.t("生成的图片", "生成的圖片", "Generated image"),
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )
                }
            }
            (item.savedPath ?: item.inlineResult?.takeIf { it.length < 200 && it.startsWith("/") })?.let { path ->
                Text(
                    text = path,
                    style = MaterialTheme.typography.labelSmall,
                    color = CodexColors.TextMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun ImageViewCard(item: ChatItem.ImageView, modifier: Modifier = Modifier) {
    val rootfsDir = File(LocalContext.current.filesDir, "runtime/rootfs")
    val bitmap = remember(item.id, item.path) { loadItemBitmap(item.path, null, rootfsDir) }
    SectionCard(
        title = L10n.t("查看图片", "檢視圖片", "Image view"),
        icon = {
            Icon(
                imageVector = Icons.Outlined.Image,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = CodexColors.TextSecondary,
            )
        },
        modifier = modifier,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = item.path,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .clip(RoundedCornerShape(10.dp)),
            )
        }
        Text(
            text = item.path,
            style = MaterialTheme.typography.bodySmall,
            color = CodexColors.TextSecondary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun loadItemBitmap(savedPath: String?, inlineResult: String?, rootfsDir: File): ImageBitmap? =
    runCatching {
        when {
            inlineResult != null && inlineResult.startsWith("data:image") -> {
                val encoded = inlineResult.substringAfter("base64,", "")
                if (encoded.isBlank()) return@runCatching null
                val bytes = Base64.decode(encoded, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }

            savedPath != null && savedPath.startsWith("/") -> {
                val file = File(rootfsDir, savedPath.removePrefix("/"))
                if (file.isFile) BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() else null
            }

            else -> null
        }
    }.getOrNull()

@Composable
fun ContextCompactionCard(item: ChatItem.ContextCompaction, modifier: Modifier = Modifier) {
    if (item.completed) {
        Surface(
            color = Color(0xFF242424),
            shape = RoundedCornerShape(50),
            modifier = modifier.wrapContentWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (item.failed) Icons.Default.ErrorOutline else Icons.Outlined.Compress,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = if (item.failed) CodexColors.Danger else CodexColors.TextSecondary,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (item.failed) {
                        L10n.t("上下文压缩失败", "上下文壓縮失敗", "Context compaction failed")
                    } else {
                        L10n.t("上下文已压缩", "上下文已壓縮", "Context compacted")
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (item.failed) CodexColors.Danger else CodexColors.TextSecondary,
                )
            }
        }
        return
    }
    // Progress card: only shown while compaction is actually running. The engine does not report
    // granular progress, so the bar advances smoothly toward ~92% until the completion event.
    val progress = remember(item.id) { Animatable(0.05f) }
    LaunchedEffect(item.id, item.completed, item.failed) {
        progress.animateTo(
            targetValue = 0.92f,
            animationSpec = tween(durationMillis = 45_000, easing = LinearOutSlowInEasing),
        )
    }
    val percent = (progress.value * 100).toInt().coerceIn(1, 99)
    Surface(
        color = Color(0xFF242424),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.widthIn(min = 230.dp, max = 300.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Compress,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                    tint = CodexColors.Accent,
                )
                Spacer(Modifier.width(8.dp))
                ShimmerText(
                    text = L10n.t("正在压缩上下文…", "正在壓縮上下文…", "Compacting context…"),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "$percent%",
                    fontSize = 11.sp,
                    color = CodexColors.TextSecondary,
                )
            }
            LinearProgressIndicator(
                progress = { progress.value },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = CodexColors.Accent,
                trackColor = Color(0xFF3A3A3A),
            )
        }
    }
}

@Composable
fun ReviewModeCard(item: ChatItem.ReviewMode, modifier: Modifier = Modifier) {
    SectionCard(
        title = L10n.t(
            if (item.entered) "进入代码审查" else "完成代码审查",
            if (item.entered) "進入程式碼審查" else "完成程式碼審查",
            if (item.entered) "Code review started" else "Code review finished",
        ),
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
        if (item.review.isNotBlank()) {
            MarkdownText(text = item.review, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun CollabAgentCard(item: ChatItem.CollabAgentCall, modifier: Modifier = Modifier) {
    val inProgress = item.status == "inProgress"
    SectionCard(
        title = L10n.t("子代理", "子代理", "Sub-agent"),
        icon = {
            Icon(
                imageVector = Icons.Outlined.SmartToy,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = CodexColors.TextSecondary,
            )
        },
        trailing = {
            if (inProgress) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = CodexColors.TextSecondary)
            } else if (item.status == "failed" || item.status == "interrupted") {
                Icon(Icons.Default.ErrorOutline, null, Modifier.size(16.dp), tint = CodexColors.Danger)
            } else {
                Icon(Icons.Default.CheckCircle, null, Modifier.size(16.dp), tint = CodexColors.Accent)
            }
        },
        modifier = modifier,
    ) {
        Text(
            text = item.tool + (if (item.agentCount > 1) " · ${item.agentCount}" else ""),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = CodexColors.TextPrimary,
        )
        item.prompt?.takeIf { it.isNotBlank() }?.let { prompt ->
            Text(
                text = prompt,
                style = MaterialTheme.typography.bodySmall,
                color = CodexColors.TextSecondary,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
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
