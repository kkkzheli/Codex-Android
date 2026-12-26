package com.kkkzheli.codexandroid.ui

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kkkzheli.codexandroid.R
import com.kkkzheli.codexandroid.app.AppUiState

@Composable
fun OnboardingScreen(
    state: AppUiState,
    onBrowserLogin: () -> Unit,
    onDeviceCodeLogin: () -> Unit,
    onReopenUrl: () -> Unit,
    onRetryBoot: () -> Unit,
    onStartEngine: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Column(modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(R.string.onboarding_subtitle),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item {
                EnvironmentCard(
                    state = state,
                    onRetryBoot = onRetryBoot,
                    onStartEngine = onStartEngine,
                    modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp),
                )
            }
            item {
                LoginCard(
                    state = state,
                    onBrowserLogin = onBrowserLogin,
                    onDeviceCodeLogin = onDeviceCodeLogin,
                    onReopenUrl = onReopenUrl,
                    modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp),
                )
            }
            item {
                Text(
                    text = stringResource(R.string.disclaimer),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 560.dp),
                )
            }
        }
    }
}

@Composable
private fun EnvironmentCard(
    state: AppUiState,
    onRetryBoot: () -> Unit,
    onStartEngine: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.busy) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    text = stringResource(
                        when {
                            state.bootError != null -> R.string.onboarding_env_failed_title
                            state.busy -> R.string.onboarding_env_preparing
                            else -> R.string.onboarding_env_title
                        },
                    ),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            if (state.bootSteps.isEmpty() && !state.busy && state.bootError == null) {
                Text(
                    text = stringResource(R.string.onboarding_env_steps_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            state.bootSteps.forEach { step ->
                Text(text = "• $step", style = MaterialTheme.typography.bodyMedium)
            }
            state.bootError?.let { error ->
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (state.engineBusy) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${stringResource(R.string.onboarding_engine_label)}：${state.engineState}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            } else if (state.engineReady) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.onboarding_env_engine_ready),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            } else if (state.smokePassed) {
                Text(
                    text = "${stringResource(R.string.onboarding_engine_label)}：${state.engineState}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (state.bootStage == com.kkkzheli.codexandroid.app.BootStage.Failed || state.bootError != null) {
                OutlinedButton(onClick = onRetryBoot, enabled = !state.busy) {
                    Text(stringResource(R.string.onboarding_retry))
                }
            } else if (state.smokePassed && !state.engineReady && !state.engineBusy && !state.busy) {
                Button(onClick = onStartEngine) {
                    Text(stringResource(R.string.onboarding_start_engine))
                }
            }
        }
    }
}

@Composable
private fun LoginCard(
    state: AppUiState,
    onBrowserLogin: () -> Unit,
    onDeviceCodeLogin: () -> Unit,
    onReopenUrl: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.onboarding_login_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.onboarding_login_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (state.engineReady) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = onBrowserLogin, enabled = !state.loginPending) {
                        Text(stringResource(R.string.onboarding_login_browser))
                    }
                    OutlinedButton(onClick = onDeviceCodeLogin, enabled = !state.loginPending) {
                        Text(stringResource(R.string.onboarding_login_device))
                    }
                }
            } else if (!state.engineBusy && !state.busy) {
                Text(
                    text = stringResource(R.string.onboarding_waiting_engine),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.loginPending && state.deviceCode == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = state.loginHint.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            state.deviceCode?.let { code ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    SelectionContainer {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.onboarding_device_code_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = code.userCode,
                                style = MaterialTheme.typography.headlineMedium,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = code.verificationUrl,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            if (state.loginUrl != null || state.deviceCode != null) {
                OutlinedButton(onClick = onReopenUrl) {
                    Text(stringResource(R.string.onboarding_reopen_login))
                }
            }
            if (state.loginHint != null && !state.loginPending) {
                Text(
                    text = state.loginHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
