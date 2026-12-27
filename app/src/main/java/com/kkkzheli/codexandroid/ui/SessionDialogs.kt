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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kkkzheli.codexandroid.R
import com.kkkzheli.codexandroid.app.AppUiState
import com.kkkzheli.codexandroid.app.L10n
import com.kkkzheli.codexandroid.app.McpServerEntry
import com.kkkzheli.codexandroid.app.SlashCommand
import com.kkkzheli.codexandroid.ui.theme.CodexColors
import com.kkkzheli.codexandroid.usage.TokenAccounting
import com.kkkzheli.codexandroid.usage.TokenBreakdown
import com.kkkzheli.codexandroid.usage.UsageFormat
import kotlin.math.roundToInt

/** Raw context window configured on the active custom provider (e.g. 1,000,000 for DeepSeek). */
fun modelWindowFor(state: AppUiState): Long? =
    state.providers.firstOrNull { it.id == state.selectedProvider }?.contextWindow?.toLong()?.takeIf { it > 0L }

fun displayContextWindow(state: AppUiState, usage: com.kkkzheli.codexandroid.usage.ThreadTokenUsage): Long? =
    TokenAccounting.displayWindow(usage.contextWindow, modelWindowFor(state))

fun contextPercentUsed(state: AppUiState): Int? {
    val usage = state.threadTokenUsage ?: return null
    val window = displayContextWindow(state, usage) ?: return null
    return TokenAccounting.contextPercent(usage.contextTokens, window)
}

@Composable
fun ContextUsageBar(percentUsed: Int, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(Color(0xFF3A3A3A)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth((percentUsed / 100f).coerceIn(0f, 1f))
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(if (percentUsed >= 85) CodexColors.Orange else CodexColors.Accent),
        )
    }
}

@Composable
private fun BreakdownSection(title: String, breakdown: TokenBreakdown) {
    Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = CodexColors.TextPrimary)
    InfoRow(stringResource(R.string.usage_fresh_input), UsageFormat.tokenCount(breakdown.freshInputTokens))
    InfoRow(
        stringResource(R.string.usage_cache_read),
        UsageFormat.tokenCount(breakdown.cacheReadTokens) +
            (breakdown.cacheHitRatePercent?.let { " ($it%)" } ?: ""),
    )
    if (breakdown.cacheWriteTokens > 0L) {
        InfoRow(stringResource(R.string.usage_cache_write), UsageFormat.tokenCount(breakdown.cacheWriteTokens))
    }
    InfoRow(stringResource(R.string.usage_output_detail), UsageFormat.tokenCount(breakdown.outputTokens))
    InfoRow(stringResource(R.string.usage_reasoning), UsageFormat.tokenCount(breakdown.reasoningOutputTokens))
    InfoRow(stringResource(R.string.usage_consumed), UsageFormat.tokenCount(breakdown.billedTokens))
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, fontSize = 14.sp, color = CodexColors.TextPrimary, modifier = Modifier.weight(1f))
        Text(text = value, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = CodexColors.TextPrimary)
    }
}

@Composable
fun ContextDialog(state: AppUiState, onDismiss: () -> Unit, onCompact: () -> Unit) {
    val usage = state.threadTokenUsage
    val percent = contextPercentUsed(state)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CodexColors.Menu,
        titleContentColor = CodexColors.TextPrimary,
        textContentColor = CodexColors.TextSecondary,
        title = { Text(stringResource(R.string.context_dialog_title), fontWeight = FontWeight.SemiBold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                if (usage == null) {
                    Text(stringResource(R.string.context_empty), fontSize = 13.sp)
                } else {
                    val engineWindow = usage.contextWindow?.takeIf { it > 0L }
                    val window = displayContextWindow(state, usage)
                    InfoRow(
                        stringResource(R.string.context_model_window),
                        window?.let { UsageFormat.tokenCount(it) } ?: stringResource(R.string.context_window_unknown),
                    )
                    val effectivePercent = TokenAccounting.engineEffectivePercent(engineWindow, window)
                    if (engineWindow != null && window != null && engineWindow != window) {
                        InfoRow(
                            stringResource(R.string.context_engine_window),
                            UsageFormat.tokenCount(engineWindow) + (effectivePercent?.let { " ($it%)" } ?: ""),
                        )
                    }
                    InfoRow(stringResource(R.string.context_used), UsageFormat.tokenCount(usage.contextTokens))
                    if (percent != null) {
                        InfoRow(stringResource(R.string.context_percent), "$percent%")
                        Spacer(Modifier.height(4.dp))
                        ContextUsageBar(percentUsed = percent)
                    }
                    if (engineWindow != null && window != null && engineWindow != window) {
                        Spacer(Modifier.height(6.dp))
                        Text(stringResource(R.string.context_engine_window_hint), fontSize = 12.sp, color = CodexColors.TextMuted)
                    }
                    if (window == null) {
                        Spacer(Modifier.height(6.dp))
                        Text(stringResource(R.string.context_window_hint), fontSize = 12.sp, color = CodexColors.TextMuted)
                    }
                    HorizontalDivider(color = CodexColors.Divider, modifier = Modifier.padding(vertical = 8.dp))
                    BreakdownSection(
                        title = stringResource(R.string.context_breakdown_title),
                        breakdown = usage.contextBreakdown,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.context_breakdown_hint), fontSize = 12.sp, color = CodexColors.TextMuted)
                    if (usage.totalBreakdown != usage.contextBreakdown) {
                        HorizontalDivider(color = CodexColors.Divider, modifier = Modifier.padding(vertical = 8.dp))
                        BreakdownSection(
                            title = stringResource(R.string.context_conversation_title),
                            breakdown = usage.totalBreakdown,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_close), color = CodexColors.AccentSoft)
            }
        },
        dismissButton = if (usage != null) {
            {
                TextButton(
                    onClick = {
                        onCompact()
                        onDismiss()
                    },
                ) {
                    Text(stringResource(R.string.context_compact), color = CodexColors.TextSecondary)
                }
            }
        } else {
            null
        },
    )
}

@Composable
fun StatusDialog(
    state: AppUiState,
    onDismiss: () -> Unit,
    onCompact: () -> Unit,
    onUpgrade: () -> Unit,
    onLearnMore: () -> Unit,
) {
    val threadId = state.threadView?.threadId ?: (state.screen as? Screen.Session)?.threadId
    val percent = contextPercentUsed(state)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CodexColors.Menu,
        titleContentColor = CodexColors.TextPrimary,
        textContentColor = CodexColors.TextSecondary,
        title = { Text(stringResource(R.string.status_dialog_title), fontWeight = FontWeight.SemiBold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                InfoRow(stringResource(R.string.status_thread_id), threadId ?: "—")
                InfoRow(stringResource(R.string.status_model), state.selectedModel ?: "—")
                InfoRow(stringResource(R.string.status_approval), accessModeTitle(state.runMode))
                InfoRow(stringResource(R.string.context_percent), percent?.let { "$it%" } ?: "—")
                state.threadTokenUsage?.let { InfoRow(stringResource(R.string.status_thread_tokens), UsageFormat.tokenCount(it.contextTokens)) }
                HorizontalDivider(color = CodexColors.Divider, modifier = Modifier.padding(vertical = 8.dp))
                Text(stringResource(R.string.usage_dialog_title), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = CodexColors.TextPrimary)
                Spacer(Modifier.height(4.dp))
                UsageSection(
                    usage = effectiveUsage(state),
                    loading = state.usageLoading,
                    onUpgrade = { onDismiss(); onUpgrade() },
                    onLearnMore = { onDismiss(); onLearnMore() },
                )
                HorizontalDivider(color = CodexColors.Divider, modifier = Modifier.padding(vertical = 8.dp))
                Text(stringResource(R.string.usage_tokens_title), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = CodexColors.TextPrimary)
                Spacer(Modifier.height(4.dp))
                TokenStatsSection(state)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_close), color = CodexColors.AccentSoft)
            }
        },
        dismissButton = if (state.threadView != null) {
            {
                TextButton(
                    onClick = {
                        onCompact()
                        onDismiss()
                    },
                ) {
                    Text(stringResource(R.string.context_compact), color = CodexColors.TextSecondary)
                }
            }
        } else {
            null
        },
    )
}

@Composable
fun McpDialog(
    state: AppUiState,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onReauth: (String) -> Unit = {},
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CodexColors.Menu,
        titleContentColor = CodexColors.TextPrimary,
        textContentColor = CodexColors.TextSecondary,
        title = { Text(stringResource(R.string.slash_mcp_title), fontWeight = FontWeight.SemiBold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                state.mcpMessage?.let { message ->
                    Text(
                        text = message,
                        fontSize = 13.sp,
                        color = CodexColors.Accent,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                if (state.mcpError != null) {
                    Text(
                        text = state.mcpError,
                        fontSize = 13.sp,
                        color = CodexColors.Danger,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                when {
                    state.mcpLoading && state.mcpServers.isEmpty() -> Text(stringResource(R.string.library_loading), fontSize = 13.sp)
                    state.mcpServers.isEmpty() && state.mcpError == null -> Text(stringResource(R.string.slash_mcp_empty), fontSize = 13.sp)
                    else -> state.mcpServers.forEach { server ->
                        McpServerRow(
                            server = server,
                            pending = state.mcpAuthPending == server.name,
                            onReauth = { onReauth(server.name) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_close), color = CodexColors.AccentSoft)
            }
        },
        dismissButton = {
            TextButton(onClick = onRefresh) {
                Text(stringResource(R.string.common_refresh), color = CodexColors.TextSecondary)
            }
        },
    )
}

@Composable
private fun McpServerRow(server: McpServerEntry, pending: Boolean, onReauth: () -> Unit) {
    val auth = when (server.authStatus) {
        "bearerToken" -> "Bearer Token"
        "oAuth" -> "OAuth"
        "notLoggedIn" -> L10n.t("未登录", "未登入", "Not signed in")
        "unsupported" -> L10n.t("本地工具", "本機工具", "Local tools")
        "unknown" -> ""
        else -> server.authStatus
    }
    val runtime = when (server.runtimeStatus) {
        "connected" -> L10n.t("已连接", "已連線", "Connected")
        "starting" -> L10n.t("连接中…", "連線中…", "Connecting…")
        "authenticationRequired" -> L10n.t("需要重新认证", "需要重新認證", "Needs reauthorization")
        "failed" -> L10n.t("连接失败", "連線失敗", "Connection failed")
        "disabled" -> L10n.t("已禁用", "已停用", "Disabled")
        "notStarted", "" -> ""
        else -> server.runtimeStatus
    }
    val detail = buildList {
        add(stringResource(R.string.slash_mcp_tools, server.tools))
        if (auth.isNotBlank()) add(auth)
        if (runtime.isNotBlank()) add(runtime)
    }.joinToString(" · ")
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = server.name, fontSize = 14.sp, color = CodexColors.TextPrimary)
            Text(text = detail, fontSize = 12.sp, color = CodexColors.TextSecondary)
        }
        val canAuth = server.name == "codex_apps" ||
            server.authStatus == "oAuth" ||
            server.authStatus == "notLoggedIn" ||
            server.runtimeStatus == "authenticationRequired"
        if (pending) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = CodexColors.Accent)
        } else if (canAuth) {
            val needsReauth = server.runtimeStatus == "authenticationRequired" ||
                server.authStatus == "notLoggedIn" ||
                (server.name == "codex_apps")
            TextButton(onClick = onReauth) {
                Text(
                    text = if (needsReauth) {
                        L10n.t("授权 / 重新认证", "授權 / 重新認證", "Authorize / Reauthorize")
                    } else {
                        L10n.t("登录", "登入", "Sign in")
                    },
                    fontSize = 13.sp,
                    color = CodexColors.AccentSoft,
                )
            }
        }
    }
}

@Composable
fun SlashCommandPopup(matches: List<SlashCommand>, onPick: (SlashCommand) -> Unit) {
    CodexMenuCard(width = 340.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 4.dp),
        ) {
            matches.forEach { cmd ->
                val special = cmd.isBuiltInMcp
                val commandColor = if (special) BuiltInMcpHighlight else CodexColors.AccentSoft
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onPick(cmd) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = cmd.command,
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = if (special) FontWeight.SemiBold else FontWeight.Normal,
                            color = commandColor,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = cmd.title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (special) BuiltInMcpHighlight else CodexColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = cmd.description,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = CodexColors.TextMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
        }
    }
}

/** Distinct highlight color for the two original built-in MCP slash commands. */
private val BuiltInMcpHighlight = Color(0xFFC792EA)

@Composable
fun SlashHelpDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CodexColors.Menu,
        titleContentColor = CodexColors.TextPrimary,
        textContentColor = CodexColors.TextSecondary,
        title = { Text(stringResource(R.string.slash_help_title), fontWeight = FontWeight.SemiBold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                SlashCommand.entries.forEach { command ->
                    val special = command.isBuiltInMcp
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                        Text(
                            text = command.command,
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            color = if (special) BuiltInMcpHighlight else CodexColors.AccentSoft,
                            modifier = Modifier.padding(end = 10.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = command.title,
                                fontSize = 14.sp,
                                color = if (special) BuiltInMcpHighlight else CodexColors.TextPrimary,
                            )
                            Text(command.description, fontSize = 12.sp, color = CodexColors.TextSecondary)
                        }
                    }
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
