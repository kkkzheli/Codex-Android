// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kkkzheli.codexandroid.app.AppUiState
import com.kkkzheli.codexandroid.app.L10n
import com.kkkzheli.codexandroid.providers.CustomModelProvider
import com.kkkzheli.codexandroid.ui.theme.CodexColors

private data class ProviderEditorState(
    val editingId: String?,
    val name: String = "",
    val id: String = "",
    val baseUrl: String = "",
    val apiKey: String = "",
    val models: String = "",
)

@Composable
fun ProviderSettingsScreen(
    state: AppUiState,
    onBack: () -> Unit,
    onSaveProvider: (editingId: String?, name: String, id: String, baseUrl: String, apiKey: String, modelsText: String) -> String?,
    onDeleteProvider: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var editor by remember { mutableStateOf<ProviderEditorState?>(null) }
    var pendingDelete by remember { mutableStateOf<CustomModelProvider?>(null) }

    Column(modifier = modifier.fillMaxSize().navigationBarsPadding()) {
        SettingsTopBar(
            label = L10n.t("模型路由", "模型路由", "Model routing"),
            onBack = onBack,
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 28.dp)) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = L10n.t("模型路由", "模型路由", "Model routing"),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CodexColors.TextPrimary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = L10n.t(
                        "通过通用方式接入任意兼容 OpenAI Responses API 的模型厂商（DeepSeek、网关、自建服务等）。保存后自动重启引擎，在输入框的模型菜单里选择「模型来源」即可切换。",
                        "透過通用方式接入任意相容 OpenAI Responses API 的模型廠商（DeepSeek、閘道、自建服務等）。儲存後自動重啟引擎，在輸入框的模型選單裡選擇「模型來源」即可切換。",
                        "Connect any OpenAI Responses-compatible vendor (DeepSeek, gateways, self-hosted services) in one generic way. Saving restarts the engine; pick the source from the composer model menu's Model source page.",
                    ),
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = CodexColors.TextSecondary,
                )
                if (state.engineBusy) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = L10n.t("正在重启引擎以应用配置…", "正在重啟引擎以套用設定…", "Restarting engine to apply configuration…"),
                        fontSize = 12.sp,
                        color = CodexColors.AccentSoft,
                    )
                }

                Spacer(Modifier.height(20.dp))
                SettingsSectionLabel(L10n.t("内置来源", "內建來源", "Built-in source"))
                ProviderCard(
                    name = "ChatGPT / OpenAI",
                    subtitle = L10n.t("官方 ChatGPT 登录与内置模型", "官方 ChatGPT 登入與內建模型", "Official ChatGPT sign-in and built-in models"),
                    badge = L10n.t("内置", "內建", "Built-in"),
                )

                Spacer(Modifier.height(20.dp))
                SettingsSectionLabel(L10n.t("自定义厂商", "自訂廠商", "Custom providers"))
                if (state.providers.isEmpty()) {
                    Text(
                        text = L10n.t(
                            "还没有自定义厂商。点击下方按钮添加，例如 DeepSeek。",
                            "還沒有自訂廠商。點擊下方按鈕新增，例如 DeepSeek。",
                            "No custom providers yet. Tap below to add one, for example DeepSeek.",
                        ),
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = CodexColors.TextMuted,
                        modifier = Modifier.padding(vertical = 10.dp),
                    )
                }
                state.providers.forEach { provider ->
                    ProviderCard(
                        name = provider.name,
                        subtitle = provider.baseUrl + " · " + L10n.t(
                            "${provider.models.size} 个模型 · ${if (provider.apiKey.isBlank()) "未配置密钥" else "已配置密钥"}",
                            "${provider.models.size} 個模型 · ${if (provider.apiKey.isBlank()) "未設定金鑰" else "已設定金鑰"}",
                            "${provider.models.size} model(s) · ${if (provider.apiKey.isBlank()) "no API key" else "API key saved"}",
                        ),
                        badge = "id: ${provider.id}",
                        actions = {
                            TextButton(onClick = {
                                editor = ProviderEditorState(
                                    editingId = provider.id,
                                    name = provider.name,
                                    id = provider.id,
                                    baseUrl = provider.baseUrl,
                                    apiKey = provider.apiKey,
                                    models = provider.models.joinToString(", "),
                                )
                            }) {
                                Text(L10n.t("编辑", "編輯", "Edit"), color = CodexColors.AccentSoft)
                            }
                            TextButton(onClick = { pendingDelete = provider }) {
                                Text(L10n.t("删除", "刪除", "Delete"), color = CodexColors.Danger)
                            }
                        },
                    )
                }
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = { editor = ProviderEditorState(editingId = null) },
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CodexColors.TextPrimary,
                        contentColor = Color(0xFF0D0D0D),
                    ),
                ) {
                    Text(L10n.t("添加厂商", "新增廠商", "Add provider"), fontWeight = FontWeight.SemiBold)
                }

                Spacer(Modifier.height(22.dp))
                Surface(
                    color = CodexColors.Card,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, CodexColors.Divider),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = L10n.t("接入说明", "接入說明", "How it works"),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CodexColors.TextPrimary,
                        )
                        Text(
                            text = L10n.t(
                                "Codex 0.180 只支持 wire_api = \"responses\"，不再支持旧版 chat 接口；请填写厂商提供的 Responses 兼容 Base URL。\n" +
                                    "DeepSeek 官方示例：Base URL 填 https://api.deepseek.com/ ，模型填 deepseek-flash, deepseek-v4-pro（以 DeepSeek 官方文档为准）。\n" +
                                    "API Key 只保存在本机应用私有目录，启动引擎时通过环境变量传入，不写入 config.toml，也不会出现在日志里。\n" +
                                    "厂商配置会写入 /root/.codex/config.toml 的 [model_providers.<id>] 区块；删除该厂商会同步移除。",
                                "Codex 0.180 只支援 wire_api = \"responses\"，不再支援舊版 chat 介面；請填寫廠商提供的 Responses 相容 Base URL。\n" +
                                    "DeepSeek 官方範例：Base URL 填 https://api.deepseek.com/ ，模型填 deepseek-flash, deepseek-v4-pro（以 DeepSeek 官方文件為準）。\n" +
                                    "API Key 只保存在本機應用程式私有目錄，啟動引擎時透過環境變數傳入，不寫入 config.toml，也不會出現在日誌裡。\n" +
                                    "廠商設定會寫入 /root/.codex/config.toml 的 [model_providers.<id>] 區塊；刪除該廠商會同步移除。",
                                "Codex 0.180 only supports wire_api = \"responses\"; the legacy chat API is no longer accepted. Enter the vendor's Responses-compatible Base URL.\n" +
                                    "DeepSeek official example: Base URL https://api.deepseek.com/ , models deepseek-flash, deepseek-v4-pro (check DeepSeek's docs for current IDs).\n" +
                                    "The API key stays in this app's private storage and is passed to the engine through an environment variable; it is never written to config.toml or logs.\n" +
                                    "Provider tables are written to [model_providers.<id>] in /root/.codex/config.toml and removed when you delete the provider.",
                            ),
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = CodexColors.TextSecondary,
                        )
                    }
                }
            }
        }
    }

    editor?.let { initial ->
        ProviderEditorDialog(
            initial = initial,
            onDismiss = { editor = null },
            onSave = { name, id, baseUrl, apiKey, models ->
                val error = onSaveProvider(initial.editingId, name, id, baseUrl, apiKey, models)
                if (error == null) editor = null
                error
            },
        )
    }

    pendingDelete?.let { provider ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = CodexColors.Menu,
            titleContentColor = CodexColors.TextPrimary,
            textContentColor = CodexColors.TextSecondary,
            title = { Text(L10n.t("删除模型来源", "刪除模型來源", "Remove provider")) },
            text = {
                Text(
                    L10n.t(
                        "确定删除「${provider.name}」吗？已保存的 API Key 会一并清除。",
                        "確定刪除「${provider.name}」嗎？已儲存的金鑰會一併清除。",
                        "Remove \"${provider.name}\"? Its saved API key will be deleted too.",
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteProvider(provider.id)
                    pendingDelete = null
                }) {
                    Text(L10n.t("删除", "刪除", "Delete"), color = CodexColors.Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(L10n.t("取消", "取消", "Cancel"), color = CodexColors.TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun ProviderCard(
    name: String,
    subtitle: String,
    badge: String,
    actions: (@Composable () -> Unit)? = null,
) {
    Surface(
        color = CodexColors.Card,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, CodexColors.Divider),
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = name,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CodexColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.padding(horizontal = 3.dp))
                    Surface(
                        color = CodexColors.MenuSelected,
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = badge,
                            fontSize = 10.sp,
                            color = CodexColors.TextSecondary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = CodexColors.TextSecondary,
                )
            }
            if (actions != null) actions()
        }
    }
}

@Composable
private fun ProviderEditorDialog(
    initial: ProviderEditorState,
    onDismiss: () -> Unit,
    onSave: (name: String, id: String, baseUrl: String, apiKey: String, models: String) -> String?,
) {
    var name by remember { mutableStateOf(initial.name) }
    var id by remember { mutableStateOf(initial.id) }
    var baseUrl by remember { mutableStateOf(initial.baseUrl) }
    var apiKey by remember { mutableStateOf(initial.apiKey) }
    var models by remember { mutableStateOf(initial.models) }
    var showKey by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CodexColors.Menu,
        titleContentColor = CodexColors.TextPrimary,
        textContentColor = CodexColors.TextSecondary,
        title = {
            Text(
                if (initial.editingId == null) L10n.t("添加模型厂商", "新增模型廠商", "Add provider")
                else L10n.t("编辑模型厂商", "編輯模型廠商", "Edit provider"),
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (initial.editingId == null) {
                    OutlinedButton(
                        onClick = {
                            name = "DeepSeek"
                            id = "deepseek"
                            baseUrl = "https://api.deepseek.com/"
                            if (models.isBlank()) models = "deepseek-flash, deepseek-v4-pro"
                        },
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text(L10n.t("填入 DeepSeek 示例", "填入 DeepSeek 範例", "Fill DeepSeek example"))
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(L10n.t("显示名称", "顯示名稱", "Display name")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = id,
                    onValueChange = { id = it },
                    label = { Text(L10n.t("标识 ID（留空自动生成）", "識別碼 ID（留空自動產生）", "Provider ID (auto if blank)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text(L10n.t("Base URL（Responses API）", "Base URL（Responses API）", "Base URL (Responses API)")) },
                    placeholder = { Text("https://api.deepseek.com/") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text(L10n.t("API Key", "API Key", "API Key")) },
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        TextButton(onClick = { showKey = !showKey }) {
                            Text(
                                if (showKey) L10n.t("隐藏", "隱藏", "Hide") else L10n.t("显示", "顯示", "Show"),
                                fontSize = 11.sp,
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = models,
                    onValueChange = { models = it },
                    label = { Text(L10n.t("模型 ID（逗号或换行分隔）", "模型 ID（逗號或換行分隔）", "Model IDs (comma or newline separated)")) },
                    placeholder = { Text("deepseek-flash, deepseek-v4-pro") },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = L10n.t(
                        "需要 Responses API 兼容端点；保存后会自动重启引擎。",
                        "需要 Responses API 相容端點；儲存後會自動重啟引擎。",
                        "Requires a Responses-compatible endpoint; saving restarts the engine.",
                    ),
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = CodexColors.TextMuted,
                )
                error?.let { message ->
                    Text(
                        text = providerErrorText(message),
                        fontSize = 12.sp,
                        color = CodexColors.Danger,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val failure = onSave(name, id, baseUrl, apiKey, models)
                    error = failure
                },
            ) {
                Text(L10n.t("保存", "儲存", "Save"), color = CodexColors.AccentSoft)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(L10n.t("取消", "取消", "Cancel"), color = CodexColors.TextSecondary)
            }
        },
    )
}

private fun providerErrorText(code: String): String = when (code) {
    "name_empty" -> L10n.t("请填写显示名称", "請填寫顯示名稱", "Enter a display name")
    "id_invalid" -> L10n.t("标识只能包含小写字母、数字、-、_，且以字母或数字开头", "識別碼只能包含小寫字母、數字、-、_，且以字母或數字開頭", "ID may only contain lowercase letters, digits, - and _, starting with a letter or digit")
    "id_reserved" -> L10n.t("该标识是内置保留名称，请换一个", "該識別碼是內建保留名稱，請換一個", "That ID is reserved by a built-in provider; choose another")
    "id_duplicate" -> L10n.t("已存在相同标识的厂商", "已存在相同識別碼的廠商", "A provider with that ID already exists")
    "base_url_invalid" -> L10n.t("Base URL 必须以 http:// 或 https:// 开头且不含空格", "Base URL 必須以 http:// 或 https:// 開頭且不含空格", "Base URL must start with http:// or https:// and contain no spaces")
    "models_empty" -> L10n.t("至少填写一个模型 ID", "至少填寫一個模型 ID", "Enter at least one model ID")
    else -> code
}
