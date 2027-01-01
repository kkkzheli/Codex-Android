// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kkkzheli.codexandroid.R
import com.kkkzheli.codexandroid.app.ComposerAttachment
import com.kkkzheli.codexandroid.app.L10n
import com.kkkzheli.codexandroid.protocol.RunMode
import com.kkkzheli.codexandroid.ui.theme.CodexColors
import com.kkkzheli.codexandroid.voice.VoiceAmplitude
import kotlin.math.PI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Desktop Codex composer: optional project bar ("此计算机 / 选择项目") on a new chat, a rounded
 * #363636 input box with the access-mode label bottom-left and model/effort/mic/send bottom-right.
 */
@Composable
fun CodexComposer(
    input: String,
    sending: Boolean,
    activeTurn: Boolean,
    enabled: Boolean,
    runMode: RunMode,
    isNewThread: Boolean,
    workBar: Boolean = false,
    placeholder: String,
    modelEffortLabel: String,
    planMode: Boolean = false,
    onPlanModeClick: (() -> Unit)? = null,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onSteer: () -> Unit,
    onAccessClick: () -> Unit,
    onModelClick: () -> Unit,
    onAttachClick: () -> Unit,
    onProjectClick: () -> Unit,
    onComputerClick: () -> Unit,
    onMicClick: () -> Unit,
    voiceRecording: Boolean = false,
    voiceTranscribing: Boolean = false,
    voiceAmplitude: () -> Float = { 0f },
    attachments: List<ComposerAttachment> = emptyList(),
    onRemoveAttachment: (String) -> Unit = {},
    cursorToEndRequest: Int = 0,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(CodexColors.Main)
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 16.dp)
            .padding(top = 4.dp, bottom = 12.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
            if (isNewThread) {
                Surface(
                    color = CodexColors.ComposerBar,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ProjectChip(
                            icon = Icons.Outlined.Computer,
                            label = stringResource(R.string.composer_this_computer),
                            tint = CodexColors.TextPrimary,
                            onClick = onComputerClick,
                        )
                        Spacer(Modifier.width(4.dp))
                        ProjectChip(
                            icon = Icons.Outlined.Folder,
                            label = stringResource(R.string.composer_choose_project),
                            tint = CodexColors.TextSecondary,
                            onClick = onProjectClick,
                        )
                    }
                }
                Spacer(Modifier.size(6.dp))
            }

            Surface(
                color = CodexColors.Composer,
                shape = RoundedCornerShape(
                    topStart = 24.dp,
                    topEnd = 24.dp,
                    bottomStart = if (workBar) 0.dp else 24.dp,
                    bottomEnd = if (workBar) 0.dp else 24.dp,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(
                            animationSpec = spring(
                                dampingRatio = 0.8f,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                            alignment = Alignment.BottomCenter,
                        )
                        .padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                ) {
                    AnimatedVisibility(
                        visible = attachments.isNotEmpty(),
                        enter = expandVertically(spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(160)),
                        exit = shrinkVertically(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)) + fadeOut(tween(120)),
                    ) {
                        Column {
                            AttachmentRow(attachments, onRemoveAttachment)
                            Spacer(Modifier.size(8.dp))
                        }
                    }
                    AnimatedVisibility(
                        visible = planMode,
                        enter = expandVertically(spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow)) +
                            fadeIn(tween(180)) +
                            scaleIn(
                                initialScale = 0.92f,
                                animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow),
                            ),
                        exit = shrinkVertically(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)) +
                            fadeOut(tween(120)) +
                            scaleOut(targetScale = 0.92f, animationSpec = tween(120)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0x262FB8A6))
                                .bouncyClickable(pressedScale = 0.96f) { onPlanModeClick?.invoke() }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lightbulb,
                                contentDescription = null,
                                tint = CodexColors.AccentSoft,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = L10n.t(
                                    "计划模式 · 点击退出",
                                    "計畫模式 · 點擊退出",
                                    "Plan mode · tap to exit",
                                ),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = CodexColors.AccentSoft,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = null,
                                tint = CodexColors.AccentSoft,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                    AnimatedContent(
                        targetState = voiceRecording,
                        transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(160)) },
                        label = "composerInput",
                    ) { recording ->
                        if (recording) {
                            RecordingWaveform(
                                amplitude = voiceAmplitude,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 8.dp)
                                    .height(32.dp),
                            )
                        } else {
                            var fieldValue by remember {
                                mutableStateOf(TextFieldValue(input, selection = TextRange(input.length)))
                            }
                            LaunchedEffect(input) {
                                if (input != fieldValue.text) {
                                    fieldValue = TextFieldValue(input, selection = TextRange(input.length))
                                }
                            }
                            LaunchedEffect(cursorToEndRequest) {
                                if (cursorToEndRequest > 0) {
                                    fieldValue = fieldValue.copy(
                                        selection = TextRange(fieldValue.text.length),
                                        composition = null,
                                    )
                                }
                            }
                            BasicTextField(
                                value = fieldValue,
                                onValueChange = { updated ->
                                    fieldValue = updated
                                    if (updated.text != input) onInputChange(updated.text)
                                },
                                enabled = enabled && !sending,
                                textStyle = TextStyle(
                                    color = CodexColors.TextPrimary,
                                    fontSize = 16.sp,
                                    lineHeight = 24.sp,
                                ),
                                visualTransformation = ComposerVisualTransformation,
                                cursorBrush = SolidColor(CodexColors.Accent),
                                maxLines = 8,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                decorationBox = { innerTextField ->
                                    Box {
                                        if (input.isEmpty()) {
                                            Text(
                                                text = placeholder,
                                                fontSize = 16.sp,
                                                lineHeight = 24.sp,
                                                color = CodexColors.Placeholder,
                                            )
                                        }
                                        innerTextField()
                                    }
                                },
                            )
                        }
                    }
                    Spacer(Modifier.size(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 36.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ComposerGlyph(
                            icon = Icons.Default.Add,
                            contentDescription = stringResource(R.string.composer_attach),
                            onClick = onAttachClick,
                        )
                        Spacer(Modifier.width(2.dp))
                        val warning = accessModeIsWarning(runMode)
                        Text(
                            text = accessModeTitle(runMode),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (warning) CodexColors.Orange else CodexColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Start,
                            modifier = Modifier
                                .weight(1.12f)
                                .clip(RoundedCornerShape(8.dp))
                                .bouncyClickable(pressedScale = 0.94f, onClick = onAccessClick)
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                        )
                        Text(
                            text = modelEffortLabel,
                            fontSize = 13.sp,
                            color = CodexColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.End,
                            modifier = Modifier
                                .weight(0.88f)
                                .clip(RoundedCornerShape(8.dp))
                                .bouncyClickable(pressedScale = 0.94f, onClick = onModelClick)
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                        )
                        Spacer(Modifier.width(2.dp))
                        val micTint by animateColorAsState(
                            targetValue = if (voiceRecording) CodexColors.Danger else Color(0xFFE0E0E0),
                            label = "micTint",
                        )
                        ComposerGlyph(
                            icon = Icons.Outlined.Mic,
                            contentDescription = if (voiceRecording) L10n.t("停止录音", "停止錄音", "Stop recording") else stringResource(R.string.composer_mic),
                            onClick = onMicClick,
                            tint = micTint,
                        )
                        AnimatedVisibility(
                            visible = !voiceRecording,
                            enter = fadeIn(tween(150)) + scaleIn(
                                initialScale = 0.82f,
                                animationSpec = spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMediumLow),
                            ),
                            exit = fadeOut(tween(110)) + scaleOut(targetScale = 0.82f, animationSpec = tween(110)),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Spacer(Modifier.width(6.dp))
                                val canSend = enabled && input.isNotBlank() && !voiceTranscribing
                                when {
                                    voiceTranscribing -> Box(
                                        modifier = Modifier
                                            .requiredSize(36.dp)
                                            .clip(CircleShape)
                                            .background(CodexColors.SendDisabled),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = CodexColors.Accent,
                                        )
                                    }

                                    sending && input.isBlank() -> Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(CodexColors.SendDisabled),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = CodexColors.SendDisabledIcon,
                                        )
                                    }

                                    activeTurn && input.isBlank() -> CircleAction(
                                        icon = Icons.Default.Stop,
                                        contentDescription = stringResource(R.string.session_stop),
                                        onClick = onStop,
                                        enabled = enabled,
                                        background = Color(0xFFECECEC),
                                        tint = Color(0xFF0D0D0D),
                                    )

                                    activeTurn -> Row(verticalAlignment = Alignment.CenterVertically) {
                                        CircleAction(
                                            icon = Icons.Default.Stop,
                                            contentDescription = stringResource(R.string.session_stop),
                                            onClick = onStop,
                                            enabled = enabled,
                                            background = CodexColors.SendDisabled,
                                            tint = CodexColors.SendDisabledIcon,
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        CircleAction(
                                            icon = Icons.Default.ArrowUpward,
                                            contentDescription = stringResource(R.string.session_steer),
                                            onClick = onSteer,
                                            enabled = canSend,
                                            background = if (canSend) CodexColors.Accent else CodexColors.SendDisabled,
                                            tint = if (canSend) Color.White else CodexColors.SendDisabledIcon,
                                        )
                                    }

                                    else -> CircleAction(
                                        icon = Icons.Default.ArrowUpward,
                                        contentDescription = stringResource(R.string.session_send),
                                        onClick = onSend,
                                        enabled = canSend,
                                        background = if (canSend) CodexColors.Accent else CodexColors.SendDisabled,
                                        tint = if (canSend) Color.White else CodexColors.SendDisabledIcon,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (workBar) {
                Surface(
                    color = CodexColors.ComposerBar,
                    shape = RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ProjectChip(
                            icon = Icons.Outlined.Folder,
                            label = stringResource(R.string.composer_choose_project),
                            tint = CodexColors.TextPrimary,
                            onClick = onProjectClick,
                        )
                        Spacer(Modifier.width(2.dp))
                        ProjectChip(
                            icon = Icons.Outlined.Description,
                            label = stringResource(R.string.work_bar_files),
                            tint = CodexColors.TextPrimary,
                            onClick = onAttachClick,
                        )
                        Spacer(Modifier.width(2.dp))
                        ProjectChip(
                            icon = Icons.Outlined.AlternateEmail,
                            label = stringResource(R.string.sidebar_nav_plugins),
                            tint = CodexColors.TextPrimary,
                            onClick = onAttachClick,
                        )
                    }
                }
                Spacer(Modifier.size(2.dp))
            }
        }
    }
}

private val ComposerVisualTransformation = VisualTransformation { text ->
    val annotated = buildAnnotatedString {
        append(text.text)
        for (span in ComposerHighlighting.spans(text.text)) {
            val style = when (span.kind) {
                ComposerHighlightKind.COMMAND -> SpanStyle(
                    color = CodexColors.AccentSoft,
                    fontWeight = FontWeight.SemiBold,
                )

                ComposerHighlightKind.MCP_COMMAND -> SpanStyle(
                    color = BuiltInMcpCommandColor,
                    fontWeight = FontWeight.SemiBold,
                )

                ComposerHighlightKind.LINK -> SpanStyle(
                    color = Color(0xFF7FC8FF),
                    textDecoration = TextDecoration.Underline,
                )

                ComposerHighlightKind.CODE -> SpanStyle(
                    color = Color(0xFFFFD28A),
                    fontFamily = FontFamily.Monospace,
                    background = Color(0x24FFFFFF),
                )

                ComposerHighlightKind.MENTION -> SpanStyle(
                    color = CodexColors.Orange,
                    fontWeight = FontWeight.Medium,
                )
            }
            addStyle(style, span.start, span.end)
        }
    }
    TransformedText(annotated, OffsetMapping.Identity)
}

@Composable
private fun ProjectChip(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .bouncyClickable(pressedScale = 0.94f, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = tint,
        )
    }
}

@Composable
private fun ComposerGlyph(icon: ImageVector, contentDescription: String, onClick: () -> Unit, tint: Color = Color(0xFFE0E0E0)) {
    Box(
        modifier = Modifier
            .requiredSize(34.dp)
            .clip(CircleShape)
            .bouncyClickable(pressedScale = 0.84f, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(21.dp),
        )
    }
}

@Composable
private fun CircleAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean,
    background: Color,
    tint: Color,
) {
    val animatedBackground by animateColorAsState(
        targetValue = background,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
        label = "circleActionBg",
    )
    val animatedTint by animateColorAsState(
        targetValue = tint,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
        label = "circleActionTint",
    )
    Box(
        modifier = Modifier
            .requiredSize(36.dp)
            .clip(CircleShape)
            .background(animatedBackground)
            .bouncyClickable(enabled = enabled, pressedScale = 0.84f, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = animatedTint,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun AttachmentRow(attachments: List<ComposerAttachment>, onRemove: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        attachments.forEach { attachment -> AttachmentCard(attachment, onRemove) }
    }
}

@Composable
private fun AttachmentCard(attachment: ComposerAttachment, onRemove: (String) -> Unit) {
    Surface(
        color = CodexColors.ComposerBar,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.widthIn(max = 230.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(4.dp),
        ) {
            if (attachment.isImage) {
                AttachmentThumbnail(attachment.localPath)
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(CodexColors.SendDisabled),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = attachment.extension,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = CodexColors.TextSecondary,
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            Text(
                text = attachment.displayName,
                fontSize = 12.sp,
                color = CodexColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 140.dp),
            )
            Spacer(Modifier.width(2.dp))
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .clickable { onRemove(attachment.id) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = L10n.t("移除附件", "移除附件", "Remove attachment"),
                    tint = CodexColors.TextSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun AttachmentThumbnail(path: String) {
    val bitmap by produceState<Bitmap?>(initialValue = null, path) {
        value = withContext(Dispatchers.IO) { decodeSampledBitmap(path, 128) }
    }
    val image = bitmap
    if (image != null) {
        Image(
            bitmap = image.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(8.dp)),
        )
    } else {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(CodexColors.SendDisabled),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Description,
                contentDescription = null,
                tint = CodexColors.TextSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

private fun decodeSampledBitmap(path: String, reqSize: Int): Bitmap? {
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        val w = bounds.outWidth
        val h = bounds.outHeight
        while (w > 0 && h > 0 && (w / sample > reqSize * 2 || h / sample > reqSize * 2)) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeFile(path, opts)
    }.getOrNull()
}

private const val WAVE_BARS = 28

@Composable
private fun RecordingWaveform(amplitude: () -> Float, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wavePhase",
    )
    val level = amplitude().coerceIn(0f, 1f)
    Canvas(modifier = modifier) {
        val barCount = WAVE_BARS
        val gap = 2.dp.toPx()
        val barWidth = 3.dp.toPx()
        val totalWidth = barCount * barWidth + (barCount - 1) * gap
        val startX = (size.width - totalWidth) / 2f
        val centerY = size.height / 2f
        val maxHalf = size.height * 0.46f
        val minHalf = 2.dp.toPx()
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
        repeat(barCount) { i ->
            val normalized = VoiceAmplitude.barLevel(i, barCount, phase, level)
            val half = minHalf + (maxHalf - minHalf) * normalized
            drawRoundRect(
                color = CodexColors.Danger,
                topLeft = Offset(startX + i * (barWidth + gap), centerY - half),
                size = Size(barWidth, half * 2f),
                cornerRadius = radius,
            )
        }
    }
}
