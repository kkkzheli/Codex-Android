// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import com.kkkzheli.codexandroid.app.L10n

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kkkzheli.codexandroid.R
import com.kkkzheli.codexandroid.app.AppMode
import com.kkkzheli.codexandroid.app.AppUiState
import com.kkkzheli.codexandroid.usage.TokenAccounting
import com.kkkzheli.codexandroid.ui.theme.CodexColors
import com.kkkzheli.codexandroid.usage.QuotaWindow
import com.kkkzheli.codexandroid.usage.UsageFormat
import com.kkkzheli.codexandroid.usage.UsageSnapshot

const val CHATGPT_PRICING_URL = "https://openai.com/chatgpt/pricing/"
const val CODEX_USAGE_HELP_URL = "https://help.openai.com/en/articles/11369540-using-codex-with-your-chatgpt-plan"

fun openExternalUrl(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

fun profileDisplayName(state: AppUiState): String {
    val me = state.profile
    return me?.displayName?.takeIf { it.isNotBlank() }
        ?: me?.email?.substringBefore('@')?.takeIf { it.isNotBlank() }
        ?: state.accountLabel
}

fun profileInitials(name: String): String {
    val words = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (words.size >= 2) return (words[0].take(1) + words[1].take(1)).uppercase()
    val compact = name.trim()
    return if (compact.isEmpty()) "?" else compact.take(2).uppercase()
}

fun effectiveUsage(state: AppUiState): UsageSnapshot? =
    if (state.appMode == AppMode.CHATGPT) {
        state.chatGptUsage ?: state.codexUsage
    } else {
        state.codexUsage?.takeIf { it.windows.isNotEmpty() || it.credits != null } ?: state.chatGptUsage
    }

fun profilePlanType(state: AppUiState): String? =
    effectiveUsage(state)?.planType
        ?: state.codexUsage?.planType
        ?: state.chatGptUsage?.planType
        ?: state.profile?.planType
        ?: state.accountPlanType

fun isPaidPlan(plan: String?): Boolean = plan?.lowercase() in setOf(
    "plus", "pro", "prolite", "promax", "team", "business", "enterprise", "go", "edu",
)

@Composable
fun ProfileAvatar(state: AppUiState, size: Dp, modifier: Modifier = Modifier) {
    val bitmap = state.avatarBitmap
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(CircleShape),
        )
    } else {
        Box(modifier = modifier) {
            AccountAvatar(label = profileInitials(profileDisplayName(state)), size = size)
        }
    }
}

/** Desktop "剩余用量" block: one row per quota window plus credits and the two desktop links. */
@Composable
fun UsageSection(
    usage: UsageSnapshot?,
    loading: Boolean,
    onUpgrade: () -> Unit,
    onLearnMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (usage == null || (usage.windows.isEmpty() && usage.credits == null)) {
            Text(
                text = stringResource(if (loading) R.string.usage_loading else R.string.usage_empty),
                fontSize = 13.sp,
                color = CodexColors.TextSecondary,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            return@Column
        }
        val nowSec = System.currentTimeMillis() / 1000L
        usage.windows.forEach { window -> UsageWindowRow(window, nowSec) }
        val credits = usage.credits
        if (credits != null && (credits.hasCredits || credits.unlimited)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.usage_credits),
                    fontSize = 14.sp,
                    color = CodexColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = if (credits.unlimited) stringResource(R.string.usage_unlimited) else (credits.balance ?: "—"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CodexColors.TextPrimary,
                )
            }
        }
        val plan = usage.planType
        if (!isPaidPlan(plan)) {
            UsageLinkRow(stringResource(R.string.usage_upgrade_plus), onUpgrade)
        }
        UsageLinkRow(stringResource(R.string.usage_learn_more), onLearnMore)
    }
}

@Composable
private fun UsageWindowRow(window: QuotaWindow, nowSec: Long) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = UsageFormat.windowLabel(window.windowSeconds).ifEmpty { stringResource(R.string.usage_window_default) },
                fontSize = 14.sp,
                color = CodexColors.TextPrimary,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${window.remainingPercent}%",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = CodexColors.TextPrimary,
            )
            val reset = UsageFormat.resetLabel(window.resetsAtEpochSec, nowSec)
            if (reset.isNotEmpty()) {
                Spacer(Modifier.width(12.dp))
                Text(text = reset, fontSize = 13.sp, color = CodexColors.TextSecondary)
            }
        }
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color(0xFF3A3A3A)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(window.remainingPercent / 100f)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (window.remainingPercent <= 10) CodexColors.Orange else CodexColors.Accent),
            )
        }
        Text(
            text = stringResource(R.string.usage_used_percent, window.usedPercent),
            fontSize = 11.sp,
            color = CodexColors.TextMuted,
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}

@Composable
private fun UsageLinkRow(label: String, onClick: () -> Unit) {
    Text(
        text = "$label ↗",
        fontSize = 13.sp,
        color = CodexColors.TextSecondary,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
    )
}

@Composable
fun TokenStatsSection(state: AppUiState, modifier: Modifier = Modifier) {
    val summary = state.tokenUsage
    val thread = state.threadTokenUsage
    Column(modifier = modifier.fillMaxWidth()) {
        if (summary == null && thread == null) {
            Text(
                text = stringResource(if (state.usageLoading) R.string.usage_loading else R.string.usage_tokens_empty),
                fontSize = 13.sp,
                color = CodexColors.TextSecondary,
                modifier = Modifier.padding(vertical = 6.dp),
            )
            return@Column
        }
        if (summary != null) {
            StatRow(stringResource(R.string.usage_stat_today), UsageFormat.tokenCount(summary.todayTokens))
            StatRow(stringResource(R.string.usage_stat_lifetime), UsageFormat.tokenCount(summary.lifetimeTokens))
            summary.peakDailyTokens?.let { StatRow(stringResource(R.string.usage_stat_peak_day), UsageFormat.tokenCount(it)) }
            if (summary.currentStreakDays != null || summary.longestStreakDays != null) {
                StatRow(
                    stringResource(R.string.usage_stat_streak),
                    stringResource(R.string.usage_streak_value, summary.currentStreakDays ?: 0L, summary.longestStreakDays ?: 0L),
                )
            }
            summary.longestRunningTurnSec?.let {
                StatRow(stringResource(R.string.usage_stat_longest_turn), formatTurnSeconds(it))
            }
        }
        if (thread != null) {
            if (summary != null) {
                HorizontalDivider(color = CodexColors.Divider, modifier = Modifier.padding(vertical = 8.dp))
            }
            Text(
                text = stringResource(R.string.usage_thread_section),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = CodexColors.TextSecondary,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            val total = thread.totalBreakdown
            StatRow(stringResource(R.string.usage_consumed), UsageFormat.tokenCount(total.billedTokens))
            StatRow(stringResource(R.string.usage_fresh_input), UsageFormat.tokenCount(total.freshInputTokens))
            StatRow(
                stringResource(R.string.usage_cache_read),
                UsageFormat.tokenCount(total.cacheReadTokens) +
                    (total.cacheHitRatePercent?.let { " ($it%)" } ?: ""),
            )
            if (total.cacheWriteTokens > 0L) {
                StatRow(stringResource(R.string.usage_cache_write), UsageFormat.tokenCount(total.cacheWriteTokens))
            }
            StatRow(stringResource(R.string.usage_output_detail), UsageFormat.tokenCount(total.outputTokens))
            StatRow(stringResource(R.string.usage_reasoning), UsageFormat.tokenCount(total.reasoningOutputTokens))
            val contextWindow = displayContextWindow(state, thread)
            if (contextWindow != null) {
                val percent = TokenAccounting.contextPercent(thread.contextTokens, contextWindow) ?: 0
                StatRow(
                    stringResource(R.string.usage_tokens_context),
                    "${UsageFormat.tokenCount(thread.contextTokens)} / ${UsageFormat.tokenCount(contextWindow)}" + L10n.t("（$percent%）", "（$percent%）", " ($percent%)"),
                )
            }
        }
    }
}

private fun formatTurnSeconds(seconds: Long): String {
    if (seconds < 60) return L10n.t("$seconds 秒", "$seconds 秒", "${seconds}s")
    val minutes = seconds / 60
    val rest = seconds % 60
    return if (rest == 0L) {
        L10n.t("$minutes 分", "$minutes 分", "${minutes}m")
    } else {
        L10n.t("$minutes 分 $rest 秒", "$minutes 分 $rest 秒", "${minutes}m ${rest}s")
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            color = CodexColors.TextPrimary,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = CodexColors.TextPrimary,
        )
    }
}

@Composable
fun UsageAccountHeader(state: AppUiState, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        ProfileAvatar(state = state, size = 36.dp)
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = profileDisplayName(state),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = CodexColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val plan = UsageFormat.planLabel(profilePlanType(state))
            val email = state.profile?.email
            val subtitle = listOfNotNull(plan.takeIf { it.isNotEmpty() }, email).joinToString(" · ")
            if (subtitle.isNotEmpty()) {
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = CodexColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun UsageDialog(
    state: AppUiState,
    onDismiss: () -> Unit,
    onUpgrade: () -> Unit,
    onLearnMore: () -> Unit,
    onRefreshProviderBalances: () -> Unit = {},
    onOpenRequestLogs: () -> Unit = {},
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CodexColors.Menu,
        titleContentColor = CodexColors.TextPrimary,
        textContentColor = CodexColors.TextSecondary,
        title = { Text(stringResource(R.string.usage_dialog_title), fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                UsageAccountHeader(state)
                Spacer(Modifier.height(10.dp))
                UsageSection(
                    usage = effectiveUsage(state),
                    loading = state.usageLoading,
                    onUpgrade = { onDismiss(); onUpgrade() },
                    onLearnMore = { onDismiss(); onLearnMore() },
                )
                HorizontalDivider(color = CodexColors.Divider, modifier = Modifier.padding(vertical = 10.dp))
                Text(
                    text = stringResource(R.string.usage_tokens_title),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CodexColors.TextPrimary,
                )
                Spacer(Modifier.height(6.dp))
                TokenStatsSection(state)
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(CodexColors.Card)
                        .clickable { onOpenRequestLogs() }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = L10n.t("模型调用日志", "模型呼叫日誌", "Model call logs"),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = CodexColors.TextPrimary,
                        )
                        Text(
                            text = L10n.t(
                                "逐次请求的 Token、缓存、速度、峰谷计费与费用明细",
                                "逐次請求的 Token、快取、速度、峰谷計費與費用明細",
                                "Per-request tokens, cache, speed, peak/off-peak pricing and cost breakdown",
                            ),
                            fontSize = 11.sp,
                            color = CodexColors.TextMuted,
                        )
                    }
                    Text(
                        text = L10n.t("${state.requestLogs.size} 条 ›", "${state.requestLogs.size} 筆 ›", "${state.requestLogs.size} ›"),
                        fontSize = 13.sp,
                        color = CodexColors.AccentSoft,
                    )
                }
                if (state.providers.isNotEmpty()) {
                    HorizontalDivider(color = CodexColors.Divider, modifier = Modifier.padding(vertical = 10.dp))
                    ProviderBalanceSection(state = state, onRefresh = onRefreshProviderBalances)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_close), color = CodexColors.AccentSoft)
            }
        },
    )
}

@Composable
fun ProfileDialog(
    state: AppUiState,
    onDismiss: () -> Unit,
    onUpgrade: () -> Unit,
    onLearnMore: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CodexColors.Menu,
        titleContentColor = CodexColors.TextPrimary,
        textContentColor = CodexColors.TextSecondary,
        title = { Text(stringResource(R.string.profile_dialog_title), fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ProfileAvatar(state = state, size = 64.dp)
                Spacer(Modifier.height(10.dp))
                Text(
                    text = profileDisplayName(state),
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CodexColors.TextPrimary,
                )
                val plan = UsageFormat.planLabel(profilePlanType(state))
                if (plan.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.profile_plan_format, plan),
                        fontSize = 13.sp,
                        color = CodexColors.TextSecondary,
                    )
                }
                val email = state.profile?.email
                Spacer(Modifier.height(2.dp))
                Text(
                    text = email ?: stringResource(R.string.profile_no_email),
                    fontSize = 13.sp,
                    color = CodexColors.TextMuted,
                )
                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = CodexColors.Divider)
                Spacer(Modifier.height(10.dp))
                UsageSection(
                    usage = effectiveUsage(state),
                    loading = state.usageLoading,
                    onUpgrade = { onDismiss(); onUpgrade() },
                    onLearnMore = { onDismiss(); onLearnMore() },
                )
                HorizontalDivider(color = CodexColors.Divider, modifier = Modifier.padding(vertical = 10.dp))
                TokenStatsSection(state)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_close), color = CodexColors.AccentSoft)
            }
        },
    )
}
