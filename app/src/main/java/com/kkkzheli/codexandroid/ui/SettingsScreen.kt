// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kkkzheli.codexandroid.BuildConfig
import com.kkkzheli.codexandroid.R
import com.kkkzheli.codexandroid.app.AppUiState
import com.kkkzheli.codexandroid.app.L10n
import com.kkkzheli.codexandroid.providers.ProviderDraft
import com.kkkzheli.codexandroid.ui.theme.CodexColors

const val AUTHOR_GITHUB_URL = "https://github.com/kkkzheli"
const val REPO_GITHUB_URL = "https://github.com/kkkzheli/Codex-Android"

@Composable
fun SettingsScreen(
    state: AppUiState,
    onBack: () -> Unit,
    onLogout: () -> Unit,
    onOpenLogin: () -> Unit = {},
    onRetry: () -> Unit,
    onClear: () -> Unit,
    onStartEngine: () -> Unit,
    onStopEngine: () -> Unit,
    onBrowserLogin: () -> Unit,
    onDeviceCodeLogin: () -> Unit,
    onReopenUrl: () -> Unit,
    onSendTest: () -> Unit,
    onSaveProvider: (ProviderDraft) -> String? = { null },
    onDeleteProvider: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var page by rememberSaveable { mutableStateOf("root") }
    var showLogout by remember { mutableStateOf(false) }
    val context = LocalContext.current

    BackHandler(enabled = page != "root") { page = "root" }

    Box(modifier = modifier.fillMaxSize().background(CodexColors.Main)) {
        when (page) {
            "diagnostics" -> Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
                SettingsTopBar(
                    label = stringResource(R.string.settings_title),
                    onBack = { page = "root" },
                )
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    DiagnosticsScreen(
                        state = state,
                        onRetry = onRetry,
                        onClear = onClear,
                        onStartEngine = onStartEngine,
                        onStopEngine = onStopEngine,
                        onBrowserLogin = onBrowserLogin,
                        onDeviceCodeLogin = onDeviceCodeLogin,
                        onReopenUrl = onReopenUrl,
                        onSendTest = onSendTest,
                    )
                }
            }

            "providers" -> ProviderSettingsScreen(
                state = state,
                onBack = { page = "root" },
                onSaveProvider = onSaveProvider,
                onDeleteProvider = onDeleteProvider,
            )

            "logs" -> LogsScreen(onBack = { page = "root" })

            else -> Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
                SettingsTopBar(
                    label = stringResource(R.string.settings_back_to_app),
                    onBack = onBack,
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.settings_title),
                            fontSize = 28.sp,
                            lineHeight = 34.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CodexColors.TextPrimary,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.settings_subtitle),
                            fontSize = 15.sp,
                            color = CodexColors.TextSecondary,
                        )
                        Spacer(Modifier.height(28.dp))

                        SettingsSectionLabel(stringResource(R.string.settings_section_account))
                        SettingsRow(
                            title = stringResource(R.string.settings_account_title),
                            description = state.accountLabel,
                            value = stringResource(
                                if (state.loggedIn) R.string.settings_account_value_logged_in
                                else R.string.settings_account_value_logged_out,
                            ),
                        )
                        if (state.loggedIn) {
                            SettingsRow(
                                title = stringResource(R.string.settings_logout),
                                titleColor = CodexColors.Danger,
                                onClick = { showLogout = true },
                            )
                        } else {
                            SettingsRow(
                                title = L10n.t("登录 ChatGPT / OpenAI", "登入 ChatGPT / OpenAI", "Sign in to ChatGPT / OpenAI"),
                                description = L10n.t(
                                    "登录后可使用 OpenAI 官方模型、ChatGPT 模式、语音转写与账号用量",
                                    "登入後可使用 OpenAI 官方模型、ChatGPT 模式、語音轉寫與帳號用量",
                                    "Sign in to use official OpenAI models, ChatGPT mode, voice transcription and account usage",
                                ),
                                showChevron = true,
                                onClick = onOpenLogin,
                            )
                        }

                        Spacer(Modifier.height(24.dp))
                        SettingsSectionLabel(stringResource(R.string.settings_section_app))
                        SettingsRow(
                            title = L10n.t("模型路由", "模型路由", "Model routing"),
                            description = L10n.t(
                                "一键接入 Anthropic Claude、DeepSeek、Gemini 等主流厂商（支持 Responses、Anthropic Messages 与 OpenAI 兼容 Chat 桥接），并在输入框的模型菜单中切换来源与模型类型",
                                "一鍵接入 Anthropic Claude、DeepSeek、Gemini 等主流廠商（支援 Responses、Anthropic Messages 與 OpenAI 相容 Chat 橋接），並在輸入框的模型選單中切換來源與模型類型",
                                "Connect Anthropic Claude, DeepSeek, Gemini and other mainstream vendors (Responses, Anthropic Messages and OpenAI-compatible Chat bridging), then switch source and model type from the composer menu",
                            ),
                            value = if (state.providers.isEmpty()) null else L10n.t("${state.providers.size} 个", "${state.providers.size} 個", "${state.providers.size}"),
                            showChevron = true,
                            onClick = { page = "providers" },
                        )
                        SettingsRow(
                            title = L10n.t("运行日志", "執行日誌", "Logs"),
                            description = L10n.t(
                                "按日期查看应用与 Codex 引擎日志，警告与错误按级别着色高亮",
                                "依日期檢視應用程式與 Codex 引擎日誌，警告與錯誤依級別著色凸顯",
                                "Browse app and Codex engine logs by date, with warnings and errors highlighted by severity",
                            ),
                            showChevron = true,
                            onClick = { page = "logs" },
                        )
                        SettingsRow(
                            title = stringResource(R.string.settings_about_title),
                            description = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME) +
                                " · " + stringResource(R.string.disclaimer),
                        )
                        SettingsRow(
                            title = L10n.t("GitHub 仓库", "GitHub 儲存庫", "GitHub repository"),
                            description = REPO_GITHUB_URL,
                            showChevron = true,
                            onClick = { openExternalUrl(context, REPO_GITHUB_URL) },
                        )
                        SettingsRow(
                            title = L10n.t("个人主页", "個人主頁", "Author profile"),
                            description = AUTHOR_GITHUB_URL,
                            showChevron = true,
                            onClick = { openExternalUrl(context, AUTHOR_GITHUB_URL) },
                        )
                        SettingsRow(
                            title = stringResource(R.string.settings_diagnostics_entry),
                            description = stringResource(R.string.settings_diagnostics_entry_desc),
                            showChevron = true,
                            onClick = { page = "diagnostics" },
                        )
                        Spacer(Modifier.height(32.dp))
                    }
                }
            }
        }
    }

    if (showLogout) {
        AlertDialog(
            onDismissRequest = { showLogout = false },
            containerColor = CodexColors.Menu,
            titleContentColor = CodexColors.TextPrimary,
            textContentColor = CodexColors.TextSecondary,
            title = { Text(stringResource(R.string.settings_logout_title)) },
            text = { Text(stringResource(R.string.settings_logout_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogout = false
                        onLogout()
                    },
                ) {
                    Text(stringResource(R.string.settings_logout), color = CodexColors.Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogout = false }) {
                    Text(stringResource(R.string.threads_cancel), color = CodexColors.TextSecondary)
                }
            },
        )
    }
}

@Composable
internal fun SettingsTopBar(label: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onBack)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(28.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(R.string.settings_back),
                    tint = CodexColors.TextPrimary,
                    modifier = Modifier.size(19.dp),
                )
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = CodexColors.TextPrimary,
            )
        }
    }
}

@Composable
internal fun SettingsSectionLabel(text: String) {
    Text(
        text = text,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        color = CodexColors.TextSecondary,
        modifier = Modifier.padding(bottom = 4.dp),
    )
}

@Composable
private fun SettingsRow(
    title: String,
    description: String? = null,
    value: String? = null,
    titleColor: Color = CodexColors.TextPrimary,
    showChevron: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = titleColor,
                modifier = Modifier.weight(1f),
            )
            if (value != null) {
                Text(
                    text = value,
                    fontSize = 14.sp,
                    color = CodexColors.TextSecondary,
                )
            }
            if (showChevron) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowRight,
                    contentDescription = null,
                    tint = CodexColors.TextSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (description != null) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = description,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = CodexColors.TextSecondary,
            )
        }
        Spacer(Modifier.height(14.dp))
        HorizontalDivider(color = CodexColors.Divider)
    }
}
