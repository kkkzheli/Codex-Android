// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import com.kkkzheli.codexandroid.app.L10n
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
                SectionCard(title = if (state.smokePassed) L10n.t("PRoot 自检完成", "PRoot 自檢完成", "PRoot self-check done") else L10n.t("运行环境", "執行環境", "Runtime"), busy = state.busy) {
                    if (state.bootSteps.isEmpty()) {
                        Text(
                            text = L10n.t("尚未开始", "尚未開始", "Not started"),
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
                        text = L10n.t("PRoot 输出", "PRoot 輸出", "PRoot output"),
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
                SectionCard(title = L10n.t("Codex 引擎", "Codex 引擎", "Codex engine"), busy = state.engineBusy) {
                    Text(
                        text = L10n.t("状态：${state.engineState}", "狀態：${state.engineState}", "Status: ${state.engineState}"),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    state.modelsSummary?.let { summary ->
                        Text(
                            text = L10n.t("模型：$summary", "模型：$summary", "Model: $summary"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onStartEngine,
                            enabled = !state.engineBusy && !state.engineReady && state.smokePassed,
                        ) {
                            Text(L10n.t("启动引擎", "啟動引擎", "Start engine"))
                        }
                        OutlinedButton(
                            onClick = onStopEngine,
                            enabled = state.engineReady || state.engineBusy,
                        ) {
                            Text(L10n.t("停止引擎", "停止引擎", "Stop engine"))
                        }
                    }
                    if (state.systemProxyEnabled) {
                        Text(
                            text = L10n.t("系统代理：已自动检测并传给引擎", "系統代理：已自動偵測並傳給引擎", "System proxy: auto-detected and passed to the engine"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                SectionCard(title = L10n.t("OpenAI 账号", "OpenAI 帳號", "OpenAI account"), busy = state.loginPending) {
                    Text(
                        text = L10n.t("账号：${state.accountLabel}", "帳號：${state.accountLabel}", "Account: ${state.accountLabel}"),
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
                                    text = L10n.t("验证码：${code.userCode}", "驗證碼：${code.userCode}", "Code: ${code.userCode}"),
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
                            Text(L10n.t("浏览器登录", "瀏覽器登入", "Browser sign-in"))
                        }
                        OutlinedButton(onClick = onDeviceCodeLogin, enabled = state.engineReady) {
                            Text(L10n.t("设备码登录", "裝置碼登入", "Device code sign-in"))
                        }
                    }
                    if (state.loginUrl != null || state.deviceCode != null) {
                        OutlinedButton(onClick = onReopenUrl) {
                            Text(L10n.t("重新打开登录页面", "重新開啟登入頁面", "Reopen sign-in page"))
                        }
                    }
                }
            }

            item {
                SectionCard(title = L10n.t("最小对话测试", "最小對話測試", "Minimal conversation test"), busy = state.turnRunning) {
                    Text(
                        text = L10n.t("发送固定提示词，验证在线模型能流式返回。", "傳送固定提示詞，驗證線上模型能串流返回。", "Send a fixed prompt to verify the online model streams a reply."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = onSendTest,
                        enabled = state.engineReady && !state.turnRunning,
                    ) {
                        Text(if (state.turnRunning) L10n.t("等待回复…", "等待回覆…", "Waiting for reply…") else L10n.t("发送测试消息", "傳送測試訊息", "Send test message"))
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
                            text = L10n.t("完成：$result", "完成：$result", "Done: $result"),
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    state.turnError?.let { error ->
                        Text(
                            text = L10n.t("失败：$error", "失敗：$error", "Failed: $error"),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }

            if (state.logs.isNotEmpty()) {
                item {
                    Text(
                        text = L10n.t("引擎日志（最近 ${minOf(state.logs.size, 60)} 条）", "引擎日誌（最近 ${minOf(state.logs.size, 60)} 條）", "Engine logs (latest ${minOf(state.logs.size, 60)})"),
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
                        Text(L10n.t("重新自检", "重新自檢", "Re-run self-check"))
                    }
                    OutlinedButton(onClick = onClear, enabled = !state.busy && !state.engineBusy) {
                        Text(L10n.t("清除环境重建", "清除環境重建", "Clear and rebuild environment"))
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
