package com.kkkzheli.codexandroid.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.kkkzheli.codexandroid.R
import com.kkkzheli.codexandroid.app.AppUiState

@Composable
fun DiagnosticsScreen(
    state: AppUiState,
    onRetry: () -> Unit,
    onClear: () -> Unit,
    onStartEngine: () -> Unit,
    onStopEngine: () -> Unit,
    onBrowserLogin: () -> Unit,
    onDeviceCodeLogin: () -> Unit,
    onReopenUrl: () -> Unit,
    onSendTest: () -> Unit,
) {
    Surface(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column {
                    Text(
                        text = stringResource(R.string.diagnostics_title),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        text = stringResource(R.string.diagnostics_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                SectionCard(title = if (state.smokePassed) "PRoot 自检完成" else "运行环境", busy = state.busy) {
                    if (state.bootSteps.isEmpty()) {
                        Text(
                            text = "尚未开始",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    state.bootSteps.forEach { step ->
                        Text(
                            text = "• $step",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    state.bootError?.let { error ->
                        Text(
                            text = error,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }

            state.smokeOutput?.let { output ->
                item {
                    Text(
                        text = "PRoot 输出",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    SelectionContainer {
                        Text(
                            text = output,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            item {
                SectionCard(title = "Codex 引擎", busy = state.engineBusy) {
                    Text(
                        text = "状态：${state.engineState}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    state.modelsSummary?.let { summary ->
                        Text(
                            text = "模型：$summary",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onStartEngine,
                            enabled = !state.engineBusy && !state.engineReady && state.smokePassed,
                        ) {
                            Text("启动引擎")
                        }
                        OutlinedButton(
                            onClick = onStopEngine,
                            enabled = state.engineReady || state.engineBusy,
                        ) {
                            Text("停止引擎")
                        }
                    }
                    if (state.systemProxyEnabled) {
                        Text(
                            text = "系统代理：已自动检测并传给引擎",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                SectionCard(title = "OpenAI 账号", busy = state.loginPending) {
                    Text(
                        text = "账号：${state.accountLabel}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    state.loginHint?.let { hint ->
                        Text(
                            text = hint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    state.deviceCode?.let { code ->
                        SelectionContainer {
                            Column {
                                Text(
                                    text = "验证码：${code.userCode}",
                                    style = MaterialTheme.typography.titleLarge,
                                )
                                Text(
                                    text = code.verificationUrl,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    state.loginUrl?.let { url ->
                        SelectionContainer {
                            Text(
                                text = url,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = onBrowserLogin, enabled = state.engineReady) {
                            Text("浏览器登录")
                        }
                        OutlinedButton(onClick = onDeviceCodeLogin, enabled = state.engineReady) {
                            Text("设备码登录")
                        }
                    }
                    if (state.loginUrl != null || state.deviceCode != null) {
                        OutlinedButton(onClick = onReopenUrl) {
                            Text("重新打开登录页面")
                        }
                    }
                }
            }

            item {
                SectionCard(title = "最小对话测试", busy = state.turnRunning) {
                    Text(
                        text = "发送固定提示词，验证在线模型能流式返回。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = onSendTest,
                        enabled = state.engineReady && !state.turnRunning,
                    ) {
                        Text(if (state.turnRunning) "等待回复…" else "发送测试消息")
                    }
                    if (state.streamingText.isNotEmpty() || state.turnRunning) {
                        SelectionContainer {
                            Text(
                                text = state.streamingText.ifEmpty { "…" },
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                            )
                        }
                    }
                    state.turnResult?.let { result ->
                        Text(
                            text = "完成：$result",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    state.turnError?.let { error ->
                        Text(
                            text = "失败：$error",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }

            if (state.logs.isNotEmpty()) {
                item {
                    Text(
                        text = "引擎日志（最近 ${minOf(state.logs.size, 60)} 条）",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    SelectionContainer {
                        Text(
                            text = state.logs.takeLast(60).joinToString("\n"),
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onRetry, enabled = !state.busy && !state.engineBusy) {
                        Text("重新自检")
                    }
                    OutlinedButton(onClick = onClear, enabled = !state.busy && !state.engineBusy) {
                        Text("清除环境重建")
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    busy: Boolean,
    content: @Composable () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            content()
        }
    }
}
