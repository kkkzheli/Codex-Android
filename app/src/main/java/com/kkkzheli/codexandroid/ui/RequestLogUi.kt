// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kkkzheli.codexandroid.app.AppUiState
import com.kkkzheli.codexandroid.app.L10n
import com.kkkzheli.codexandroid.ui.theme.CodexColors
import com.kkkzheli.codexandroid.usage.PeakTier
import com.kkkzheli.codexandroid.usage.RequestLogEntry
import com.kkkzheli.codexandroid.usage.RequestLogStats
import com.kkkzheli.codexandroid.usage.RequestLogStatsCalculator
import com.kkkzheli.codexandroid.usage.UsageCostFormat
import com.kkkzheli.codexandroid.usage.UsageFormat
import com.kkkzheli.codexandroid.usage.percentText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class RequestLogTab { REQUESTS, MODELS, PROVIDERS }

fun formatRequestLogTime(ms: Long, nowMs: Long = System.currentTimeMillis()): String {
    val sameDay = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(ms)) ==
        SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(nowMs))
    val pattern = if (sameDay) "HH:mm:ss" else "MM-dd HH:mm:ss"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(ms))
}

fun formatRequestLogFullTime(ms: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(ms))

fun requestTierLabel(tier: PeakTier?): String = when (tier) {
    PeakTier.PEAK -> L10n.t("高峰", "高峰", "Peak")
    PeakTier.OFF_PEAK -> L10n.t("空闲", "空閒", "Off-peak")
    null -> ""
}

fun requestCostLabel(entry: RequestLogEntry): String =
    if (!entry.priced) L10n.t("未定价", "未定價", "Unpriced") else UsageCostFormat.usd(entry.totalCostUsd)

@Composable
fun RequestLogDialog(
    state: AppUiState,
    onDismiss: () -> Unit,
    onClear: () -> Unit,
) {
    var tab by remember { mutableStateOf(RequestLogTab.REQUESTS) }
    var selected by remember { mutableStateOf<RequestLogEntry?>(null) }
    var filterModel by remember { mutableStateOf<String?>(null) }
    var filterProvider by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    val entries = state.requestLogs
    val filtered = entries.filter {
        (filterModel == null || it.displayModel == filterModel) &&
            (filterProvider == null || it.displayProvider == filterProvider)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CodexColors.Menu,
        titleContentColor = CodexColors.TextPrimary,
        textContentColor = CodexColors.TextSecondary,
        title = {
            val current = selected
            if (current != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = L10n.t("‹ 返回日志", "‹ 返回日誌", "‹ Back to logs"),
                        fontSize = 14.sp,
                        color = CodexColors.AccentSoft,
                        modifier = Modifier.clickable { selected = null },
                    )
                }
            } else {
                Text(
                    text = L10n.t("模型调用日志", "模型呼叫日誌", "Model call logs"),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        text = {
            val current = selected
            if (current != null) {
                RequestLogDetail(entry = current)
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 520.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (confirmClear) {
                        ClearLogsConfirm(
                            count = entries.size,
                            onCancel = { confirmClear = false },
                            onConfirm = {
                                confirmClear = false
                                onClear()
                                filterModel = null
                                filterProvider = null
                            },
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    if (entries.isEmpty()) {
                        Text(
                            text = L10n.t(
                                "还没有调用记录。发送一条消息后，每次模型请求都会记录模型、Token、缓存、速度、峰谷时段与估算费用。",
                                "還沒有呼叫記錄。傳送一則訊息後，每次模型請求都會記錄模型、Token、快取、速度、峰谷時段與估算費用。",
                                "No calls recorded yet. Send a message and each model request will log its model, tokens, cache, speed, peak/off-peak tier and estimated cost.",
                            ),
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = CodexColors.TextSecondary,
                        )
                        return@Column
                    }
                    val stats = RequestLogStatsCalculator.summarize(filtered)
                    RequestLogSummary(stats)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = L10n.t(
                            "费用为按内置价格表估算，并非供应商实际账单；速度按请求间隔估算。",
                            "費用以內建價格表估算，並非供應商實際帳單；速度按請求間隔估算。",
                            "Costs are estimates from the bundled price table, not provider invoices; speed is estimated from request interval.",
                        ),
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        color = CodexColors.TextMuted,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RequestLogTab.entries.forEach { item ->
                            val active = tab == item
                            Text(
                                text = when (item) {
                                    RequestLogTab.REQUESTS -> L10n.t("请求日志", "請求日誌", "Requests")
                                    RequestLogTab.MODELS -> L10n.t("模型", "模型", "Models")
                                    RequestLogTab.PROVIDERS -> L10n.t("供应商", "供應商", "Providers")
                                },
                                fontSize = 13.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (active) CodexColors.AccentSoft else CodexColors.TextSecondary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { tab = item }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                    if (filterModel != null || filterProvider != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val label = listOfNotNull(filterModel, filterProvider).joinToString(" · ")
                            Text(
                                text = L10n.t("筛选：$label", "篩選：$label", "Filter: $label"),
                                fontSize = 11.sp,
                                color = CodexColors.TextSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = L10n.t("清除", "清除", "Clear"),
                                fontSize = 11.sp,
                                color = CodexColors.AccentSoft,
                                modifier = Modifier
                                    .clickable { filterModel = null; filterProvider = null }
                                    .padding(4.dp),
                            )
                        }
                    }
                    HorizontalDivider(color = CodexColors.Divider, modifier = Modifier.padding(vertical = 4.dp))
                    when (tab) {
                        RequestLogTab.REQUESTS -> {
                            if (filtered.isEmpty()) {
                                Text(L10n.t("没有符合条件的记录", "沒有符合條件的記錄", "No matching requests"), fontSize = 13.sp)
                            } else {
                                filtered.take(200).forEachIndexed { index, entry ->
                                    if (index > 0) HorizontalDivider(color = CodexColors.Divider)
                                    RequestLogRow(entry = entry, onClick = { selected = entry })
                                }
                            }
                        }

                        RequestLogTab.MODELS -> {
                            val grouped = filtered.groupBy { it.displayModel }.toList().sortedByDescending { it.second.size }
                            if (grouped.isEmpty()) {
                                Text(L10n.t("暂无数据", "暫無資料", "No data"), fontSize = 13.sp)
                            } else {
                                grouped.forEachIndexed { index, (label, list) ->
                                    if (index > 0) HorizontalDivider(color = CodexColors.Divider)
                                    AggregateRow(
                                        label = label,
                                        stats = RequestLogStatsCalculator.summarize(list),
                                        onClick = {
                                            filterProvider = null
                                            filterModel = label
                                            tab = RequestLogTab.REQUESTS
                                        },
                                    )
                                }
                            }
                        }

                        RequestLogTab.PROVIDERS -> {
                            val grouped = filtered.groupBy { it.displayProvider }.toList().sortedByDescending { it.second.size }
                            if (grouped.isEmpty()) {
                                Text(L10n.t("暂无数据", "暫無資料", "No data"), fontSize = 13.sp)
                            } else {
                                grouped.forEachIndexed { index, (label, list) ->
                                    if (index > 0) HorizontalDivider(color = CodexColors.Divider)
                                    AggregateRow(
                                        label = label,
                                        stats = RequestLogStatsCalculator.summarize(list),
                                        onClick = {
                                            filterModel = null
                                            filterProvider = label
                                            tab = RequestLogTab.REQUESTS
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (selected == null) {
                TextButton(onClick = onDismiss) {
                    Text(L10n.t("关闭", "關閉", "Close"), color = CodexColors.AccentSoft)
                }
            }
        },
        dismissButton = {
            if (selected == null && entries.isNotEmpty()) {
                TextButton(onClick = { confirmClear = true }) {
                    Text(L10n.t("清空", "清空", "Clear"), color = CodexColors.TextSecondary)
                }
            }
        },
    )
}

@Composable
private fun ClearLogsConfirm(count: Int, onCancel: () -> Unit, onConfirm: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(CodexColors.Card)
            .padding(10.dp),
    ) {
        Text(
            text = L10n.t("清空全部 $count 条调用日志？", "清空全部 $count 筆呼叫日誌？", "Clear all $count call logs?"),
            fontSize = 13.sp,
            color = CodexColors.TextPrimary,
        )
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = onCancel) {
                Text(L10n.t("取消", "取消", "Cancel"), color = CodexColors.TextSecondary)
            }
            TextButton(onClick = onConfirm) {
                Text(L10n.t("确认清空", "確認清空", "Clear"), color = CodexColors.Danger)
            }
        }
    }
}

@Composable
private fun RequestLogSummary(stats: RequestLogStats) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(CodexColors.Card)
            .padding(10.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SummaryMetric(
                label = L10n.t("请求数", "請求數", "Requests"),
                value = stats.requests.toString(),
                modifier = Modifier.weight(1f),
            )
            SummaryMetric(
                label = L10n.t("估算费用", "估算費用", "Est. cost"),
                value = UsageCostFormat.usd(stats.totalCostUsd),
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(5.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SummaryMetric(
                label = L10n.t("缓存命中率", "快取命中率", "Cache hit"),
                value = stats.cacheHitRate.percentText(),
                modifier = Modifier.weight(1f),
            )
            SummaryMetric(
                label = L10n.t("真实消耗 Tokens", "真實消耗 Tokens", "Real tokens"),
                value = UsageFormat.tokenCount(stats.realTokens),
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(5.dp))
        SummaryMetric(
            label = L10n.t("平均速度（按请求间隔估算）", "平均速度（按請求間隔估算）", "Avg speed (estimated)"),
            value = UsageCostFormat.tps(stats.avgTps),
        )
    }
}

@Composable
private fun SummaryMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(text = label, fontSize = 10.sp, color = CodexColors.TextMuted)
        Text(text = value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = CodexColors.TextPrimary)
    }
}

@Composable
private fun RequestLogRow(entry: RequestLogEntry, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = entry.displayModel,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = CodexColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            entry.tier?.let { tier ->
                Spacer(Modifier.width(6.dp))
                TierBadge(tier)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = requestCostLabel(entry),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = if (entry.priced) CodexColors.TextPrimary else CodexColors.TextMuted,
            )
        }
        Text(
            text = listOfNotNull(
                formatRequestLogTime(entry.createdAtMs),
                entry.displayProvider,
                entry.reasoningEffort?.takeIf { it.isNotBlank() }?.let { "effort:$it" },
            ).joinToString(" · "),
            fontSize = 10.sp,
            color = CodexColors.TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val b = entry.breakdown
        Text(
            text = L10n.t(
                "新增 ${UsageFormat.tokenCount(b.freshInputTokens)} · 缓存读 ${UsageFormat.tokenCount(b.cacheReadTokens)} (${b.cacheHitRatePercent?.let { "$it%" } ?: "—"}) · 缓存写 ${UsageFormat.tokenCount(b.cacheWriteTokens)} · 输出 ${UsageFormat.tokenCount(b.outputTokens)}",
                "新增 ${UsageFormat.tokenCount(b.freshInputTokens)} · 快取讀 ${UsageFormat.tokenCount(b.cacheReadTokens)} (${b.cacheHitRatePercent?.let { "$it%" } ?: "—"}) · 快取寫 ${UsageFormat.tokenCount(b.cacheWriteTokens)} · 輸出 ${UsageFormat.tokenCount(b.outputTokens)}",
                "Fresh ${UsageFormat.tokenCount(b.freshInputTokens)} · cache read ${UsageFormat.tokenCount(b.cacheReadTokens)} (${b.cacheHitRatePercent?.let { "$it%" } ?: "—"}) · cache write ${UsageFormat.tokenCount(b.cacheWriteTokens)} · output ${UsageFormat.tokenCount(b.outputTokens)}",
            ),
            fontSize = 11.sp,
            lineHeight = 15.sp,
            color = CodexColors.TextSecondary,
        )
        Text(
            text = listOfNotNull(
                UsageCostFormat.tps(entry.outputTps).let { tps ->
                    if (entry.outputTps != null) tps else L10n.t("速度 —", "速度 —", "Speed —")
                },
                entry.durationMs?.let { ms ->
                    L10n.t("耗时 ${formatDuration(ms)}", "耗時 ${formatDuration(ms)}", "took ${formatDuration(ms)}")
                },
            ).joinToString(" · "),
            fontSize = 10.sp,
            color = CodexColors.TextMuted,
        )
    }
}

@Composable
private fun TierBadge(tier: PeakTier) {
    val color = if (tier == PeakTier.PEAK) CodexColors.Orange else CodexColors.AccentSoft
    Text(
        text = requestTierLabel(tier),
        fontSize = 9.sp,
        fontWeight = FontWeight.Medium,
        color = color,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(color.copy(alpha = 0.16f))
            .padding(horizontal = 4.dp, vertical = 1.dp),
    )
}

@Composable
private fun AggregateRow(label: String, stats: RequestLogStats, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = CodexColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(text = UsageCostFormat.usd(stats.totalCostUsd), fontSize = 13.sp, color = CodexColors.TextPrimary)
        }
        Text(
            text = L10n.t(
                "${stats.requests} 次 · 真实消耗 ${UsageFormat.tokenCount(stats.realTokens)} · 缓存命中 ${stats.cacheHitRate.percentText()} · ${UsageCostFormat.tps(stats.avgTps)}",
                "${stats.requests} 次 · 真實消耗 ${UsageFormat.tokenCount(stats.realTokens)} · 快取命中 ${stats.cacheHitRate.percentText()} · ${UsageCostFormat.tps(stats.avgTps)}",
                "${stats.requests} req · ${UsageFormat.tokenCount(stats.realTokens)} tokens · cache ${stats.cacheHitRate.percentText()} · ${UsageCostFormat.tps(stats.avgTps)}",
            ),
            fontSize = 11.sp,
            color = CodexColors.TextSecondary,
        )
    }
}

@Composable
private fun RequestLogDetail(entry: RequestLogEntry) {
    val b = entry.breakdown
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 520.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        Text(
            text = entry.displayModel,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = CodexColors.TextPrimary,
        )
        Spacer(Modifier.height(2.dp))
        val subtitle = listOfNotNull(
            entry.displayProvider,
            entry.reasoningEffort?.takeIf { it.isNotBlank() }?.let { "effort: $it" },
            formatRequestLogFullTime(entry.createdAtMs),
        ).joinToString(" · ")
        Text(text = subtitle, fontSize = 11.sp, color = CodexColors.TextMuted)

        entry.tier?.let { tier ->
            Spacer(Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (tier == PeakTier.PEAK) CodexColors.Orange.copy(alpha = 0.12f) else CodexColors.AccentSoft.copy(alpha = 0.12f))
                    .padding(8.dp),
            ) {
                Text(
                    text = if (tier == PeakTier.PEAK) {
                        L10n.t("DeepSeek 高峰时段计价（空闲价的 2 倍）", "DeepSeek 高峰時段計價（空閒價的 2 倍）", "DeepSeek peak-hour pricing (2× off-peak)")
                    } else {
                        L10n.t("DeepSeek 空闲时段计价（高峰价的 5 折）", "DeepSeek 空閒時段計價（高峰價的 5 折）", "DeepSeek off-peak pricing (50% of peak)")
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (tier == PeakTier.PEAK) CodexColors.Orange else CodexColors.AccentSoft,
                )
                Text(
                    text = L10n.t(
                        "高峰时段：北京时间周一至周五 09:00–12:00、14:00–18:00，法定节假日除外。",
                        "高峰時段：北京時間週一至週五 09:00–12:00、14:00–18:00，法定節假日除外。",
                        "Peak hours: Mon–Fri 09:00–12:00 and 14:00–18:00 Beijing time, excluding statutory holidays.",
                    ),
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    color = CodexColors.TextSecondary,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        DetailSectionTitle(L10n.t("Token 用量", "Token 用量", "Tokens"))
        DetailRow(L10n.t("新增输入", "新增輸入", "Fresh input"), UsageFormat.tokenCount(b.freshInputTokens))
        DetailRow(
            L10n.t("缓存读（输入 ${b.cacheHitRatePercent ?: 0}%）", "快取讀（輸入 ${b.cacheHitRatePercent ?: 0}%）", "Cache read (${b.cacheHitRatePercent ?: 0}% of input)"),
            UsageFormat.tokenCount(b.cacheReadTokens),
        )
        val cacheWritePct = if (b.promptTokens > 0) ((b.cacheWriteTokens * 100.0) / b.promptTokens).toInt() else 0
        DetailRow(
            L10n.t("缓存写（输入 $cacheWritePct%）", "快取寫（輸入 $cacheWritePct%）", "Cache write ($cacheWritePct% of input)"),
            UsageFormat.tokenCount(b.cacheWriteTokens),
        )
        DetailRow(
            L10n.t("输出（推理 ${b.reasoningSharePercent ?: 0}%）", "輸出（推理 ${b.reasoningSharePercent ?: 0}%）", "Output (${b.reasoningSharePercent ?: 0}% reasoning)"),
            UsageFormat.tokenCount(b.outputTokens),
        )
        DetailRow(L10n.t("其中推理", "其中推理", "of which reasoning"), UsageFormat.tokenCount(b.reasoningOutputTokens))
        DetailRow(L10n.t("原始输入（含缓存）", "原始輸入（含快取）", "Raw input (incl. cache)"), UsageFormat.tokenCount(b.inputTokens))
        DetailRow(L10n.t("真实消耗合计", "真實消耗合計", "Real total"), UsageFormat.tokenCount(b.consumedTokens))

        Spacer(Modifier.height(10.dp))
        DetailSectionTitle(L10n.t("费用明细（估算 USD）", "費用明細（估算 USD）", "Cost breakdown (est. USD)"))
        if (!entry.priced) {
            Text(
                text = L10n.t(
                    "该模型不在内置价格表中，无法估算费用。",
                    "該模型不在內建價格表中，無法估算費用。",
                    "This model is not in the bundled price table, so cost cannot be estimated.",
                ),
                fontSize = 12.sp,
                color = CodexColors.TextMuted,
            )
        } else {
            DetailRow(L10n.t("输入费用", "輸入費用", "Input"), UsageCostFormat.usd(entry.inputCostUsd))
            DetailRow(L10n.t("输出费用", "輸出費用", "Output"), UsageCostFormat.usd(entry.outputCostUsd))
            DetailRow(L10n.t("缓存读费用", "快取讀費用", "Cache read"), UsageCostFormat.usd(entry.cacheReadCostUsd))
            DetailRow(L10n.t("缓存写费用", "快取寫費用", "Cache write"), UsageCostFormat.usd(entry.cacheWriteCostUsd))
            DetailRow(
                L10n.t("合计", "合計", "Total"),
                UsageCostFormat.usd(entry.totalCostUsd),
                bold = true,
            )
            Spacer(Modifier.height(6.dp))
            val rateLine = listOfNotNull(
                entry.inputPerMillion?.let { L10n.t("输入 ${UsageCostFormat.ratePerMillion(it)}/1M", "輸入 ${UsageCostFormat.ratePerMillion(it)}/1M", "in ${UsageCostFormat.ratePerMillion(it)}/1M") },
                entry.outputPerMillion?.let { L10n.t("输出 ${UsageCostFormat.ratePerMillion(it)}/1M", "輸出 ${UsageCostFormat.ratePerMillion(it)}/1M", "out ${UsageCostFormat.ratePerMillion(it)}/1M") },
                entry.cacheReadPerMillion?.let { L10n.t("缓存读 ${UsageCostFormat.ratePerMillion(it)}/1M", "快取讀 ${UsageCostFormat.ratePerMillion(it)}/1M", "cache read ${UsageCostFormat.ratePerMillion(it)}/1M") },
                entry.cacheCreationPerMillion?.let { L10n.t("缓存写 ${UsageCostFormat.ratePerMillion(it)}/1M", "快取寫 ${UsageCostFormat.ratePerMillion(it)}/1M", "cache write ${UsageCostFormat.ratePerMillion(it)}/1M") },
            ).joinToString(" · ")
            if (rateLine.isNotEmpty()) {
                Text(text = rateLine, fontSize = 10.sp, lineHeight = 14.sp, color = CodexColors.TextMuted)
            }
            entry.pricingModel?.let { pricingModel ->
                Text(
                    text = L10n.t("匹配价格表：$pricingModel", "匹配價格表：$pricingModel", "Matched price row: $pricingModel"),
                    fontSize = 10.sp,
                    color = CodexColors.TextMuted,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        DetailSectionTitle(L10n.t("性能", "效能", "Performance"))
        DetailRow(
            L10n.t("耗时", "耗時", "Duration"),
            entry.durationMs?.let { formatDuration(it) } ?: "—",
        )
        DetailRow(
            L10n.t("输出速度（估算）", "輸出速度（估算）", "Output speed (est.)"),
            UsageCostFormat.tps(entry.outputTps),
        )
        entry.threadId?.let { id ->
            DetailRow(L10n.t("线程", "執行緒", "Thread"), id.take(13) + "…")
        }
    }
}

@Composable
private fun DetailSectionTitle(title: String) {
    Text(
        text = title,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = CodexColors.TextSecondary,
        modifier = Modifier.padding(bottom = 4.dp),
    )
}

@Composable
private fun DetailRow(label: String, value: String, bold: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = CodexColors.TextSecondary,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            fontSize = 12.sp,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Medium,
            color = CodexColors.TextPrimary,
        )
    }
}

fun formatDuration(ms: Long): String = when {
    ms < 1000L -> "${ms} ms"
    ms < 60_000L -> String.format(Locale.US, "%.1f s", ms / 1000.0)
    else -> {
        val totalSec = ms / 1000L
        "${totalSec / 60}m ${totalSec % 60}s"
    }
}
