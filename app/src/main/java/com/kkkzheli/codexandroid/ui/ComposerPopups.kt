// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.material3.CircularProgressIndicator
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
import com.kkkzheli.codexandroid.app.L10n
import com.kkkzheli.codexandroid.protocol.RunMode
import com.kkkzheli.codexandroid.providers.ModelProviders
import com.kkkzheli.codexandroid.ui.theme.CodexColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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

private enum class ModelPopupPage { Effort, Models, Providers }

@Composable
fun ModelEffortPopup(
    state: AppUiState,
    onSelectModel: (String) -> Unit,
    onSelectEffort: (String) -> Unit,
    onSelectServiceTier: (String?) -> Unit = {},
    onSelectProvider: (String) -> Unit = {},
    onRefreshModels: () -> Unit = {},
    onRefreshProviderBalances: () -> Unit = {},
) {
    var page by remember { mutableStateOf(ModelPopupPage.Effort) }
    val activeProvider = state.selectedProvider.takeIf { it == ModelProviders.OPENAI || state.providers.any { provider -> provider.id == it } }
        ?: ModelProviders.OPENAI
    val activeProviderKey = activeProvider.takeIf { it != ModelProviders.OPENAI }
    val activeProviderName = ModelProviders.providerName(state.providers, activeProvider)
    val providerModels = state.models.filter { it.providerId == activeProviderKey }
    val modelInfo = providerModels.firstOrNull { it.model == state.selectedModel || it.id == state.selectedModel }
    val efforts = effortOptions(modelInfo)
    val tiers = modelInfo?.serviceTiers.orEmpty()
    val selectedTier = state.selectedServiceTier?.takeIf { id -> tiers.any { it.id == id } }
    CodexMenuCard(width = 300.dp) {
        when (page) {
            ModelPopupPage.Effort -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { page = ModelPopupPage.Models }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = L10n.t("模型类型", "模型類型", "Model type"),
                            fontSize = 11.sp,
                            color = CodexColors.TextMuted,
                        )
                        Text(
                            text = modelPickerLabel(modelInfo, state.selectedModel),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CodexColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowRight,
                        contentDescription = null,
                        tint = CodexColors.TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { page = ModelPopupPage.Providers }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = L10n.t("模型来源", "模型來源", "Model source"),
                            fontSize = 11.sp,
                            color = CodexColors.TextMuted,
                        )
                        Text(
                            text = activeProviderName,
                            fontSize = 13.sp,
                            color = CodexColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowRight,
                        contentDescription = null,
                        tint = CodexColors.TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(CodexColors.Divider),
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = L10n.t("推理强度", "推理強度", "Reasoning effort"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = CodexColors.TextSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = state.selectedEffort?.let { effortLabel(it) }
                            ?: modelInfo?.defaultReasoningEffort?.takeIf { it.isNotBlank() }?.let { effortLabel(it) }
                            ?: stringResource(R.string.session_model_default_tag),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CodexColors.AccentSoft,
                    )
                }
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
                    if (efforts.size > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
                        ) {
                            Text(effortLabel(efforts.first()), fontSize = 10.sp, color = CodexColors.TextMuted)
                            Text(effortLabel(efforts.last()), fontSize = 10.sp, color = CodexColors.TextMuted)
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.composer_effort_unavailable),
                        fontSize = 12.sp,
                        color = CodexColors.TextMuted,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(CodexColors.Divider),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = L10n.t("速度", "速度", "Speed"),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = CodexColors.TextSecondary,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                )
                SpeedOptionRow(
                    title = L10n.t("标准", "標準", "Standard"),
                    description = L10n.t("默认生成速度", "預設生成速度", "Default generation speed"),
                    selected = selectedTier == null,
                    onClick = { onSelectServiceTier(null) },
                )
                tiers.forEach { tier ->
                    SpeedOptionRow(
                        title = tier.name.ifBlank { tier.id },
                        description = tier.description,
                        selected = selectedTier == tier.id,
                        onClick = { onSelectServiceTier(tier.id) },
                    )
                }
                if (tiers.isEmpty()) {
                    Text(
                        text = L10n.t(
                            "当前模型/账号未提供提速档位；可把推理强度调低来提速",
                            "目前模型/帳號未提供加速檔位；可把推理強度調低來加速",
                            "No speed tiers offered for this model/account; lower reasoning effort to go faster",
                        ),
                        fontSize = 11.sp,
                        color = CodexColors.TextMuted,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }
            }

            ModelPopupPage.Providers -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { page = ModelPopupPage.Effort }
                        .padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 2.dp),
                ) {
                    Text(
                        text = "‹ " + L10n.t("返回", "返回", "Back"),
                        fontSize = 12.sp,
                        color = CodexColors.AccentSoft,
                    )
                }
                Text(
                    text = L10n.t("模型来源", "模型來源", "Model source"),
                    fontSize = 13.sp,
                    color = CodexColors.TextSecondary,
                    modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 6.dp),
                )
                val sources = listOf(
                    Triple(ModelProviders.OPENAI, "ChatGPT / OpenAI", L10n.t("官方内置", "官方內建", "Official built-in")),
                ) + state.providers.map {
                    Triple(it.id, it.name, "${it.baseUrl} · ${providerFormatLabel(it.format)}")
                }
                sources.forEach { (id, name, subtitle) ->
                    val selected = id == activeProvider
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) CodexColors.MenuSelected else Color.Transparent)
                            .clickable {
                                onSelectProvider(id)
                                page = ModelPopupPage.Models
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = name,
                                fontSize = 14.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = CodexColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (subtitle.isNotBlank()) {
                                Text(
                                    text = subtitle,
                                    fontSize = 11.sp,
                                    color = CodexColors.TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            val providerBalance = state.providerBalances[id]
                            if (id != ModelProviders.OPENAI && providerBalance != null && providerBalance.error.isNullOrBlank() &&
                                providerBalance.kind != com.kkkzheli.codexandroid.providers.ProviderBalanceKind.UNSUPPORTED
                            ) {
                                Text(
                                    text = providerBalanceHeadline(providerBalance),
                                    fontSize = 10.sp,
                                    color = CodexColors.AccentSoft,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (selected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = CodexColors.AccentSoft,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
                Text(
                    text = L10n.t(
                        "可在 设置 → 模型路由 中添加 Anthropic、DeepSeek 等厂商",
                        "可在 設定 → 模型路由 中新增 Anthropic、DeepSeek 等廠商",
                        "Add Anthropic, DeepSeek and other vendors in Settings → Model routing",
                    ),
                    fontSize = 11.sp,
                    color = CodexColors.TextMuted,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            ModelPopupPage.Models -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = L10n.t("模型类型 · $activeProviderName", "模型類型 · $activeProviderName", "Model type · $activeProviderName"),
                        fontSize = 13.sp,
                        color = CodexColors.TextSecondary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = L10n.t("切换来源", "切換來源", "Change source"),
                        fontSize = 11.sp,
                        color = CodexColors.AccentSoft,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { page = ModelPopupPage.Providers }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    if (state.modelsRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(13.dp),
                            strokeWidth = 2.dp,
                            color = CodexColors.AccentSoft,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = L10n.t("同步云端模型列表", "同步雲端模型清單", "Sync cloud model list"),
                            tint = CodexColors.AccentSoft,
                            modifier = Modifier
                                .size(15.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onRefreshModels() }
                                .padding(2.dp),
                        )
                    }
                }
                Text(
                    text = modelsSyncLabel(state),
                    fontSize = 10.sp,
                    color = CodexColors.TextMuted,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (activeProviderKey != null) {
                    ProviderBalanceCompact(
                        balance = state.providerBalances[activeProvider],
                        loading = state.providerBalancesLoading,
                        onRefresh = onRefreshProviderBalances,
                        modifier = Modifier.padding(horizontal = 0.dp, vertical = 2.dp),
                    )
                }
                if (providerModels.isEmpty()) {
                    Text(
                        text = stringResource(R.string.composer_model_empty),
                        fontSize = 14.sp,
                        color = CodexColors.TextMuted,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                providerModels.forEach { model ->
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
                            text = modelPickerLabel(model, model.model),
                            fontSize = 15.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = CodexColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (selected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = CodexColors.AccentSoft,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * One-line sync status under the model list title: what the picker mirrors (the OpenAI cloud
 * catalog scoped to the signed-in plan) and when it was last refreshed.
 */
private fun modelsSyncLabel(state: AppUiState): String {
    val customProvider = state.selectedProvider.takeIf { it != ModelProviders.OPENAI && state.providers.any { p -> p.id == it } }
    if (state.modelsRefreshing) {
        return if (customProvider != null) {
            L10n.t("正在同步供应商模型列表…", "正在同步供應商模型清單…", "Syncing the provider model list…")
        } else {
            L10n.t(
                "正在从 OpenAI 云端同步模型列表…",
                "正在從 OpenAI 雲端同步模型清單…",
                "Syncing the model list from the OpenAI cloud…",
            )
        }
    }
    val parts = mutableListOf<String>()
    if (customProvider != null) {
        parts += ModelProviders.providerName(state.providers, customProvider)
    } else {
        state.accountPlanType?.trim()?.takeIf { it.isNotEmpty() }?.let { plan ->
            parts += L10n.t("套餐 $plan", "訂閱方案 $plan", "plan $plan")
        }
    }
    if (state.modelsUpdatedAt > 0L) {
        val time = runCatching {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(state.modelsUpdatedAt))
        }.getOrNull()
        parts += L10n.t("已同步云端 $time", "已同步雲端 $time", "cloud synced $time")
    } else {
        parts += L10n.t("点 ⟳ 同步云端", "點 ⟳ 同步雲端", "tap ⟳ to sync")
    }
    return parts.joinToString(" · ")
}

@Composable
private fun SpeedOptionRow(
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) CodexColors.AccentSoft else CodexColors.TextPrimary,
            )
            if (description.isNotBlank()) {
                Text(
                    text = description,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = CodexColors.TextMuted,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (selected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = CodexColors.AccentSoft,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

@Composable
fun AddMenuPopup(plugins: List<Pair<String, String>> = emptyList(), onItemClick: (String) -> Unit) {
    val files = stringResource(R.string.add_files)
    val goal = stringResource(R.string.add_goal)
    val plan = stringResource(R.string.add_plan_mode)
    val draw = stringResource(R.string.add_draw)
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
            if (plugins.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.add_plugins),
                    fontSize = 13.sp,
                    color = CodexColors.TextSecondary,
                    modifier = Modifier.padding(start = 10.dp, top = 10.dp, bottom = 4.dp),
                )
                plugins.forEach { (name, desc) ->
                    AddMenuRow(Icons.Outlined.Add, name, desc.ifBlank { null }) { onItemClick(name) }
                }
            }
        }
    }
}

/** Desktop ChatGPT "工作" tab plus menu: fixed work entries plus installed plugins loaded from the engine. */
@Composable
fun WorkAddMenuPopup(plugins: List<Pair<String, String>> = emptyList(), onItemClick: (String) -> Unit) {
    val iconFor: (String) -> ImageVector = { label ->
        when {
            label == workAddLabelFiles() -> Icons.Outlined.AttachFile
            label == workAddLabelProject() -> Icons.Outlined.Folder
            label == workAddLabelDraw() -> Icons.Outlined.Draw
            label == workAddLabelGoal() -> Icons.Outlined.TrackChanges
            label == workAddLabelPlan() -> Icons.Outlined.Lightbulb
            label.contains("Browser", ignoreCase = true) -> Icons.Outlined.Public
            label.contains("Calendar", ignoreCase = true) -> Icons.Outlined.CalendarMonth
            label.contains("Mail", ignoreCase = true) -> Icons.Outlined.Mail
            label.contains("Canva", ignoreCase = true) -> Icons.Outlined.Brush
            else -> Icons.Outlined.Add
        }
    }
    CodexMenuCard(width = 340.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 380.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 6.dp),
        ) {
            workAddMenuItems(plugins).forEach { (label, subtitle) ->
                AddMenuRow(
                    icon = iconFor(label),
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
