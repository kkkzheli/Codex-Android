// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kkkzheli.codexandroid.R
import com.kkkzheli.codexandroid.app.AppUiState
import com.kkkzheli.codexandroid.app.BootStage
import com.kkkzheli.codexandroid.ui.theme.CodexColors

@Composable
fun OnboardingScreen(
    state: AppUiState,
    onBrowserLogin: () -> Unit,
    onDeviceCodeLogin: () -> Unit,
    onSkipLogin: () -> Unit,
    onReopenUrl: () -> Unit,
    onRetryBoot: () -> Unit,
    onStartEngine: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize(), color = CodexColors.Main) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(72.dp))
            CodexLogoMark(size = 56.dp, tint = CodexColors.TextSecondary)
            Spacer(Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.onboarding_hero_title),
                fontSize = 28.sp,
                lineHeight = 34.sp,
                fontWeight = FontWeight.Bold,
                color = CodexColors.TextPrimary,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.onboarding_subtitle),
                fontSize = 15.sp,
                color = CodexColors.TextSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(36.dp))

            Column(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                EnvironmentSection(state = state, onRetryBoot = onRetryBoot, onStartEngine = onStartEngine)
                LoginSection(
                    state = state,
                    onBrowserLogin = onBrowserLogin,
                    onDeviceCodeLogin = onDeviceCodeLogin,
                    onSkipLogin = onSkipLogin,
                    onReopenUrl = onReopenUrl,
                )
            }

            Spacer(Modifier.height(28.dp))
            Text(
                text = stringResource(R.string.disclaimer),
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = CodexColors.TextMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 420.dp),
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun EnvironmentSection(
    state: AppUiState,
    onRetryBoot: () -> Unit,
    onStartEngine: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val failed = state.bootStage == BootStage.Failed || state.bootError != null
        if (state.busy || state.engineBusy) {
            val steps = state.bootSteps.takeLast(5)
            steps.forEach { step ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = CodexColors.TextMuted,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = step,
                        fontSize = 13.sp,
                        color = CodexColors.TextSecondary,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 1.5.dp,
                    color = CodexColors.TextSecondary,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (state.busy) stringResource(R.string.onboarding_env_preparing) else state.engineState,
                    fontSize = 13.sp,
                    color = CodexColors.TextSecondary,
                )
            }
        } else if (state.engineReady) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = CodexColors.Accent,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.onboarding_env_engine_ready),
                    fontSize = 13.sp,
                    color = CodexColors.TextSecondary,
                )
            }
        }
        state.bootError?.let { error ->
            Text(
                text = error,
                fontSize = 13.sp,
                color = CodexColors.Danger,
            )
        }
        if (failed) {
            OutlinedPillButton(
                text = stringResource(R.string.onboarding_retry),
                onClick = onRetryBoot,
                enabled = !state.busy,
            )
        } else if (state.smokePassed && !state.engineReady && !state.engineBusy && !state.busy) {
            PrimaryPillButton(
                text = stringResource(R.string.onboarding_start_engine),
                onClick = onStartEngine,
                enabled = true,
            )
        }
    }
}

@Composable
private fun LoginSection(
    state: AppUiState,
    onBrowserLogin: () -> Unit,
    onDeviceCodeLogin: () -> Unit,
    onSkipLogin: () -> Unit,
    onReopenUrl: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (state.engineReady) {
            PrimaryPillButton(
                text = stringResource(R.string.onboarding_login_browser),
                onClick = onBrowserLogin,
                enabled = !state.loginPending,
            )
            OutlinedPillButton(
                text = stringResource(R.string.onboarding_login_device),
                onClick = onDeviceCodeLogin,
                enabled = !state.loginPending,
            )
            Text(
                text = stringResource(R.string.onboarding_login_desc),
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = CodexColors.TextMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
            OutlinedPillButton(
                text = stringResource(R.string.onboarding_skip_login),
                onClick = onSkipLogin,
                enabled = !state.loginPending,
            )
            Text(
                text = stringResource(R.string.onboarding_skip_desc),
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = CodexColors.TextMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        } else if (!state.engineBusy && !state.busy && state.bootError == null) {
            Text(
                text = stringResource(R.string.onboarding_waiting_engine),
                fontSize = 13.sp,
                color = CodexColors.TextMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (state.loginPending && state.deviceCode == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    modifier = Modifier.size(15.dp),
                    strokeWidth = 1.5.dp,
                    color = CodexColors.TextSecondary,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = state.loginHint.orEmpty(),
                    fontSize = 13.sp,
                    color = CodexColors.TextSecondary,
                )
            }
        }

        state.deviceCode?.let { code ->
            Surface(
                color = CodexColors.Card,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, CodexColors.Divider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                SelectionContainer {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.onboarding_device_code_label),
                            fontSize = 12.sp,
                            color = CodexColors.TextSecondary,
                        )
                        Text(
                            text = code.userCode,
                            fontSize = 32.sp,
                            lineHeight = 38.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = CodexColors.TextPrimary,
                        )
                        Text(
                            text = code.verificationUrl,
                            fontSize = 13.sp,
                            color = CodexColors.TextSecondary,
                        )
                    }
                }
            }
        }

        if (state.loginUrl != null || state.deviceCode != null) {
            TextButton(onClick = onReopenUrl, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.onboarding_reopen_login),
                    color = CodexColors.AccentSoft,
                    fontSize = 14.sp,
                )
            }
        }

        if (state.loginHint != null && !state.loginPending) {
            Text(
                text = state.loginHint,
                fontSize = 13.sp,
                color = CodexColors.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun PrimaryPillButton(text: String, onClick: () -> Unit, enabled: Boolean) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(999.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = CodexColors.TextPrimary,
            contentColor = Color(0xFF0D0D0D),
            disabledContainerColor = Color(0xFF3A3A3A),
            disabledContentColor = CodexColors.TextSecondary,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
    ) {
        Text(text = text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun OutlinedPillButton(text: String, onClick: () -> Unit, enabled: Boolean) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, CodexColors.MenuBorder),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = CodexColors.TextPrimary,
            disabledContentColor = CodexColors.TextMuted,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
    ) {
        Text(text = text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}
