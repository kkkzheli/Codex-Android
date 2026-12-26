// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.Paid
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kkkzheli.codexandroid.R
import com.kkkzheli.codexandroid.app.AppUiState
import com.kkkzheli.codexandroid.protocol.RunMode
import com.kkkzheli.codexandroid.ui.theme.CodexColors
import kotlin.math.roundToInt

@Composable
fun AccessModePopup(
    current: RunMode,
    onSelect: (RunMode) -> Unit,
    onLearnMore: () -> Unit,
) {
    CodexMenuCard(width = 330.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.access_menu_title),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = CodexColors.TextPrimary,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(R.string.access_menu_learn_more),
                fontSize = 13.sp,
                color = CodexColors.TextSecondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onLearnMore)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }
        RunMode.entries.forEach { mode ->
            val selected = mode == current
            val warning = accessModeIsWarning(mode)
            val titleColor = if (selected && warning) CodexColors.Orange else CodexColors.TextPrimary
            val descColor = if (selected && warning) CodexColors.Orange else CodexColors.TextSecondary
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSelect(mode) }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = accessModeTitle(mode),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = titleColor,
                    )
                    Text(
                        text = accessModeDescription(mode),
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = descColor,
                    )
                }
                if (selected) {
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = if (warning) CodexColors.Orange else CodexColors.AccentSoft,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

private enum class ModelPopupPage { Effort, Models }

@Composable
fun ModelEffortPopup(
    state: AppUiState,
    onSelectModel: (String) -> Unit,
    onSelectEffort: (String) -> Unit,
) {
    var page by remember { mutableStateOf(ModelPopupPage.Effort) }
    val modelInfo = state.models.firstOrNull { it.model == state.selectedModel || it.id == state.selectedModel }
    val efforts = effortOptions(modelInfo)
    CodexMenuCard(width = 280.dp) {
        when (page) {
            ModelPopupPage.Effort -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = state.selectedEffort?.let { effortLabel(it) } ?: stringResource(R.string.session_model_default_tag),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CodexColors.TextPrimary,
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { page = ModelPopupPage.Models }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.composer_model_custom),
                        fontSize = 13.sp,
                        color = CodexColors.TextSecondary,
                    )
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowRight,
                        contentDescription = null,
                        tint = CodexColors.TextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Spacer(Modifier.height(6.dp))
                if (efforts.isNotEmpty()) {
                    val index = effortIndex(efforts, state.selectedEffort).let { if (it < 0) 0 else it }
                    Slider(
                        value = index.toFloat(),
                        onValueChange = { value ->
                            val target = efforts[value.roundToInt().coerceIn(efforts.indices)]
                            if (target != state.selectedEffort) onSelectEffort(target)
                        },
                        valueRange = 0f..maxOf(1, efforts.lastIndex).toFloat(),
                        steps = maxOf(0, efforts.size - 2),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = CodexColors.Accent,
                            inactiveTrackColor = Color(0xFF4F4F4F),
                            activeTickColor = CodexColors.Accent,
                            inactiveTickColor = Color(0xFF8F8F8F),
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp),
                    )
                } else {
                    Text(
                        text = stringResource(R.string.composer_effort_unavailable),
                        fontSize = 12.sp,
                        color = CodexColors.TextMuted,
                    )
                }
            }

            ModelPopupPage.Models -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
            ) {
                Text(
                    text = stringResource(R.string.composer_model_list_title),
                    fontSize = 13.sp,
                    color = CodexColors.TextSecondary,
                    modifier = Modifier.padding(start = 16.dp, top = 6.dp, bottom = 6.dp),
                )
                if (state.models.isEmpty()) {
                    Text(
                        text = stringResource(R.string.composer_model_empty),
                        fontSize = 14.sp,
                        color = CodexColors.TextMuted,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                state.models.forEach { model ->
                    val selected = model.model == state.selectedModel || model.id == state.selectedModel
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) CodexColors.MenuSelected else Color.Transparent)
                            .clickable {
                                onSelectModel(model.model)
                                page = ModelPopupPage.Effort
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = desktopModelName(model.displayName),
                            fontSize = 15.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = CodexColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AddMenuPopup(onItemClick: (String) -> Unit) {
    val files = stringResource(R.string.add_files)
    val goal = stringResource(R.string.add_goal)
    val plan = stringResource(R.string.add_plan_mode)
    val draw = stringResource(R.string.add_draw)
    val plugins = listOf(
        stringResource(R.string.add_plugin_canva) to stringResource(R.string.add_plugin_canva_desc),
        stringResource(R.string.add_plugin_browser) to stringResource(R.string.add_plugin_browser_desc),
        stringResource(R.string.add_plugin_calendar) to stringResource(R.string.add_plugin_calendar_desc),
        stringResource(R.string.add_plugin_outlook) to stringResource(R.string.add_plugin_outlook_desc),
    )
    CodexMenuCard(width = 340.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 6.dp),
        ) {
            Text(
                text = stringResource(R.string.add_menu_title),
                fontSize = 13.sp,
                color = CodexColors.TextSecondary,
                modifier = Modifier.padding(start = 10.dp, top = 6.dp, bottom = 4.dp),
            )
            AddMenuRow(Icons.Outlined.AttachFile, files, null) { onItemClick(files) }
            AddMenuRow(Icons.Outlined.TrackChanges, goal, stringResource(R.string.add_goal_desc)) { onItemClick(goal) }
            AddMenuRow(Icons.Outlined.Lightbulb, plan, stringResource(R.string.add_plan_mode_desc)) { onItemClick(plan) }
            AddMenuRow(Icons.Outlined.Draw, draw, stringResource(R.string.add_draw_desc)) { onItemClick(draw) }
            Text(
                text = stringResource(R.string.add_plugins),
                fontSize = 13.sp,
                color = CodexColors.TextSecondary,
                modifier = Modifier.padding(start = 10.dp, top = 10.dp, bottom = 4.dp),
            )
            plugins.forEach { (name, desc) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onItemClick(name) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = name,
                        fontSize = 14.sp,
                        color = CodexColors.TextPrimary,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = desc,
                        fontSize = 13.sp,
                        color = CodexColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Desktop ChatGPT "工作" tab plus menu (flat list: 文件和文件夹, 在项目中工作, 绘图, plugins, 目标, 计划模式). */
@Composable
fun WorkAddMenuPopup(onItemClick: (String) -> Unit) {
    val icons = mapOf(
        workAddLabelFiles() to Icons.Outlined.AttachFile,
        workAddLabelProject() to Icons.Outlined.Folder,
        workAddLabelDraw() to Icons.Outlined.Draw,
        "Finances" to Icons.Outlined.Paid,
        "Canva" to Icons.Outlined.Brush,
        "Browser Use" to Icons.Outlined.Public,
        "Google Calendar" to Icons.Outlined.CalendarMonth,
        "Outlook Email" to Icons.Outlined.Mail,
        "Hugging Face" to Icons.Outlined.EmojiEmotions,
        workAddLabelGoal() to Icons.Outlined.TrackChanges,
        workAddLabelPlan() to Icons.Outlined.Lightbulb,
    )
    CodexMenuCard(width = 340.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 380.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 6.dp),
        ) {
            workAddMenuItems().forEach { (label, subtitle) ->
                AddMenuRow(
                    icon = icons[label] ?: Icons.Outlined.Add,
                    label = label,
                    description = subtitle.ifBlank { null },
                ) { onItemClick(label) }
            }
        }
    }
}

@Composable
private fun AddMenuRow(
    icon: ImageVector,
    label: String,
    description: String?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = CodexColors.TextPrimary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = CodexColors.TextPrimary,
            )
            if (description != null) {
                Spacer(Modifier.width(10.dp))
                Text(
                    text = description,
                    fontSize = 13.sp,
                    color = CodexColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun LearnMoreDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CodexColors.Menu,
        titleContentColor = CodexColors.TextPrimary,
        textContentColor = CodexColors.TextSecondary,
        title = { Text(stringResource(R.string.access_menu_learn_more_title)) },
        text = { Text(stringResource(R.string.access_menu_learn_more_message)) },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.session_confirm), color = CodexColors.AccentSoft)
            }
        },
    )
}
