// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kkkzheli.codexandroid.app.AppUiState
import com.kkkzheli.codexandroid.app.L10n
import com.kkkzheli.codexandroid.providers.ProviderBalance
import com.kkkzheli.codexandroid.providers.ProviderBalanceFormat
import com.kkkzheli.codexandroid.providers.ProviderBalanceKind
import com.kkkzheli.codexandroid.providers.ProviderQuotaWindow
import com.kkkzheli.codexandroid.providers.QuotaWindowType
import com.kkkzheli.codexandroid.ui.theme.CodexColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun quotaWindowLabel(window: ProviderQuotaWindow): String = when (window.type) {
    QuotaWindowType.FIVE_HOURS -> L10n.t("5 小时", "5 小時", "5-hour")
    QuotaWindowType.WEEKLY -> L10n.t("每周", "每週", "Weekly")
    QuotaWindowType.MONTHLY -> L10n.t("每月", "每月", "Monthly")
    QuotaWindowType.DAILY -> L10n.t("每天", "每天", "Daily")
    QuotaWindowType.TOOLS -> L10n.t("工具额度", "工具額度", "Tools")
    QuotaWindowType.OTHER -> window.label ?: L10n.t("额度", "額度", "Quota")
}

fun formatBalanceDate(epochMs: Long): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(epochMs))

fun formatBalanceDateTime(epochMs: Long): String {
    val now = System.currentTimeMillis()
    val pattern = if (epochMs - now in 0..(24L * 3600 * 1000)) "HH:mm" else "MM-dd HH:mm"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(epochMs))
}

/** One-line summary for compact places (model picker, provider rows). */
fun providerBalanceHeadline(balance: ProviderBalance): String {
    if (!balance.error.isNullOrBlank()) {
        return L10n.t("余额查询失败：${balance.error}", "餘額查詢失敗：${balance.error}", "Balance query failed: ${balance.error}")
    }
    return when (balance.kind) {
        ProviderBalanceKind.PREPAID -> {
            val parts = mutableListOf<String>()
            balance.balance?.let {
                val money = ProviderBalanceFormat.money(balance.currency, it)
                parts += L10n.t("余额 $money", "餘額 $money", "Balance $money")
            }
            balance.used?.let {
                val money = ProviderBalanceFormat.money(balance.currency, it)
                parts += L10n.t("已消耗 $money", "已消耗 $money", "Used $money")
            }
            if (parts.isEmpty()) {
                balance.total?.let {
                    val money = ProviderBalanceFormat.money(balance.currency, it)
                    parts += L10n.t("总额 $money", "總額 $money", "Total $money")
                }
            }
            parts.joinToString(" · ").ifEmpty { balance.note ?: L10n.t("暂无余额数据", "暫無餘額資料", "No balance data") }
        }

        ProviderBalanceKind.SUBSCRIPTION -> {
            val parts = mutableListOf<String>()
            balance.planName?.takeIf { it.isNotBlank() }?.let { parts += it }
            balance.windows.forEach { window ->
                window.remainingPercent?.let {
                    parts += "${quotaWindowLabel(window)} ${L10n.t("剩余", "剩餘", "left")} ${ProviderBalanceFormat.percent(it)}"
                }
            }
            balance.expiresAt?.let {
                parts += L10n.t("到期 ${formatBalanceDate(it)}", "到期 ${formatBalanceDate(it)}", "expires ${formatBalanceDate(it)}")
            }
            parts.joinToString(" · ").ifEmpty { balance.note ?: L10n.t("套餐额度暂不可用", "方案額度暫不可用", "Plan quota unavailable") }
        }

        ProviderBalanceKind.UNSUPPORTED -> balance.note ?: balance.error ?: ""
    }
}

@Composable
fun ProviderBalanceCompact(
    balance: ProviderBalance?,
    loading: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = L10n.t("供应商余额", "供應商餘額", "Provider balance"),
                fontSize = 10.sp,
                color = CodexColors.TextMuted,
            )
            val failed = balance != null && !balance.error.isNullOrBlank()
            Text(
                text = when {
                    balance != null -> providerBalanceHeadline(balance)
                    loading -> L10n.t("正在查询余额…", "正在查詢餘額…", "Checking balance…")
                    else -> L10n.t("点 ⟳ 查询余额", "點 ⟳ 查詢餘額", "Tap ⟳ to check balance")
                },
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = if (failed) CodexColors.Orange else CodexColors.TextSecondary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(6.dp))
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(13.dp),
                strokeWidth = 2.dp,
                color = CodexColors.AccentSoft,
            )
        } else {
            Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = L10n.t("刷新余额", "重新整理餘額", "Refresh balance"),
                tint = CodexColors.AccentSoft,
                modifier = Modifier
                    .size(15.dp)
                    .clickable(onClick = onRefresh)
                    .padding(1.dp),
            )
        }
    }
}

@Composable
fun ProviderBalanceSection(
    state: AppUiState,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.providers.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = L10n.t("模型供应商余额", "模型供應商餘額", "Model provider balances"),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = CodexColors.TextPrimary,
                modifier = Modifier.weight(1f),
            )
            if (state.providerBalancesLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = CodexColors.AccentSoft,
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = L10n.t("刷新余额", "重新整理餘額", "Refresh balance"),
                    tint = CodexColors.AccentSoft,
                    modifier = Modifier
                        .size(17.dp)
                        .clickable(onClick = onRefresh)
                        .padding(1.dp),
                )
            }
        }
        Spacer(Modifier.padding(top = 4.dp))
        state.providers.forEachIndexed { index, provider ->
            if (index > 0) HorizontalDivider(color = CodexColors.Divider, modifier = Modifier.padding(vertical = 6.dp))
            val balance = state.providerBalances[provider.id]
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text(
                    text = provider.name,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CodexColors.TextPrimary,
                )
                when {
                    balance == null -> {
                        Text(
                            text = if (state.providerBalancesLoading) {
                                L10n.t("正在查询余额…", "正在查詢餘額…", "Checking balance…")
                            } else {
                                L10n.t("尚未查询余额", "尚未查詢餘額", "Balance not queried yet")
                            },
                            fontSize = 12.sp,
                            color = CodexColors.TextMuted,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }

                    !balance.error.isNullOrBlank() -> {
                        Text(
                            text = L10n.t("查询失败：${balance.error}", "查詢失敗：${balance.error}", "Query failed: ${balance.error}"),
                            fontSize = 12.sp,
                            color = CodexColors.Orange,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                        balance.note?.takeIf { it.isNotBlank() }?.let {
                            Text(it, fontSize = 11.sp, color = CodexColors.TextMuted, modifier = Modifier.padding(top = 2.dp))
                        }
                    }

                    balance.kind == ProviderBalanceKind.UNSUPPORTED -> {
                        Text(
                            text = balance.note ?: L10n.t("该供应商不支持余额查询", "該供應商不支援餘額查詢", "Balance query is not supported for this provider"),
                            fontSize = 12.sp,
                            color = CodexColors.TextSecondary,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }

                    balance.kind == ProviderBalanceKind.SUBSCRIPTION -> {
                        balance.planName?.takeIf { it.isNotBlank() }?.let {
                            BalanceStatRow(L10n.t("套餐", "方案", "Plan"), it)
                        }
                        balance.windows.forEach { window ->
                            val parts = mutableListOf<String>()
                            window.remainingPercent?.let {
                                parts += L10n.t("剩余 ${ProviderBalanceFormat.percent(it)}", "剩餘 ${ProviderBalanceFormat.percent(it)}", "${ProviderBalanceFormat.percent(it)} left")
                            }
                            window.usedPercent?.let {
                                parts += L10n.t("已用 ${ProviderBalanceFormat.percent(it)}", "已用 ${ProviderBalanceFormat.percent(it)}", "${ProviderBalanceFormat.percent(it)} used")
                            }
                            if (window.remainingPercent == null && window.usedPercent == null) {
                                val remaining = window.remaining
                                val total = window.total
                                if (remaining != null && total != null) {
                                    parts += L10n.t("剩余 ${ProviderBalanceFormat.count(remaining)} / ${ProviderBalanceFormat.count(total)}", "剩餘 ${ProviderBalanceFormat.count(remaining)} / ${ProviderBalanceFormat.count(total)}", "${ProviderBalanceFormat.count(remaining)} / ${ProviderBalanceFormat.count(total)} left")
                                } else if (remaining != null) {
                                    parts += L10n.t("剩余 ${ProviderBalanceFormat.count(remaining)}", "剩餘 ${ProviderBalanceFormat.count(remaining)}", "${ProviderBalanceFormat.count(remaining)} left")
                                } else if (window.used != null) {
                                    parts += L10n.t("已用 ${ProviderBalanceFormat.count(window.used)}", "已用 ${ProviderBalanceFormat.count(window.used)}", "${ProviderBalanceFormat.count(window.used)} used")
                                }
                            }
                            window.resetAt?.let {
                                parts += L10n.t("重置于 ${formatBalanceDateTime(it)}", "重置於 ${formatBalanceDateTime(it)}", "resets ${formatBalanceDateTime(it)}")
                            }
                            BalanceStatRow(quotaWindowLabel(window), parts.joinToString(" · ").ifEmpty { "—" })
                        }
                        balance.expiresAt?.let {
                            BalanceStatRow(L10n.t("到期时间", "到期時間", "Expires"), formatBalanceDate(it))
                        }
                        balance.note?.takeIf { it.isNotBlank() }?.let {
                            Text(it, fontSize = 11.sp, color = CodexColors.TextMuted, modifier = Modifier.padding(top = 2.dp))
                        }
                    }

                    else -> {
                        val currency = balance.currency
                        balance.balance?.let {
                            BalanceStatRow(L10n.t("余额", "餘額", "Balance"), ProviderBalanceFormat.money(currency, it))
                        }
                        balance.used?.let {
                            BalanceStatRow(L10n.t("已消耗", "已消耗", "Used"), ProviderBalanceFormat.money(currency, it))
                        }
                        balance.total?.let { total ->
                            if (total != balance.balance || balance.balance == null) {
                                BalanceStatRow(L10n.t("总额", "總額", "Total"), ProviderBalanceFormat.money(currency, total))
                            }
                        }
                        balance.note?.takeIf { it.isNotBlank() }?.let {
                            Text(it, fontSize = 11.sp, color = CodexColors.TextMuted, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BalanceStatRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            color = CodexColors.TextSecondary,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = CodexColors.TextPrimary,
        )
    }
}
