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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kkkzheli.codexandroid.BuildConfig
import com.kkkzheli.codexandroid.R
import com.kkkzheli.codexandroid.app.AppUiState
import com.kkkzheli.codexandroid.ui.theme.CodexColors

@Composable
fun SettingsScreen(
    state: AppUiState,
    onBack: () -> Unit,
    onLogout: () -> Unit,
    onRetry: () -> Unit,
    onClear: () -> Unit,
    onStartEngine: () -> Unit,
    onStopEngine: () -> Unit,
    onBrowserLogin: () -> Unit,
    onDeviceCodeLogin: () -> Unit,
    onReopenUrl: () -> Unit,
    onSendTest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showDiagnostics by rememberSaveable { mutableStateOf(false) }
    var showLogout by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize().background(CodexColors.Main)) {
        if (showDiagnostics) {
            BackHandler { showDiagnostics = false }
            Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
                SettingsTopBar(
                    label = stringResource(R.string.settings_title),
                    onBack = { showDiagnostics = false },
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
        } else {
            Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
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
                        SettingsRow(
                            title = stringResource(R.string.settings_logout),
                            titleColor = if (state.loggedIn) CodexColors.Danger else CodexColors.TextMuted,
                            onClick = if (state.loggedIn) ({ showLogout = true }) else null,
                        )

                        Spacer(Modifier.height(24.dp))
                        SettingsSectionLabel(stringResource(R.string.settings_section_app))
                        SettingsRow(
                            title = stringResource(R.string.settings_about_title),
                            description = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME) +
                                " · " + stringResource(R.string.disclaimer),
                        )
                        SettingsRow(
                            title = stringResource(R.string.settings_diagnostics_entry),
                            description = stringResource(R.string.settings_diagnostics_entry_desc),
                            showChevron = true,
                            onClick = { showDiagnostics = true },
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
private fun SettingsTopBar(label: String, onBack: () -> Unit) {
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
private fun SettingsSectionLabel(text: String) {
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
