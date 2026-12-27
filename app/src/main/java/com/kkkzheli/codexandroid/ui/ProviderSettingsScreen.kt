// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kkkzheli.codexandroid.app.AppUiState
import com.kkkzheli.codexandroid.app.L10n
import com.kkkzheli.codexandroid.providers.CustomModelProvider
import com.kkkzheli.codexandroid.providers.DEFAULT_PROVIDER_EFFORT
import com.kkkzheli.codexandroid.providers.DEFAULT_PROVIDER_EFFORTS
import com.kkkzheli.codexandroid.providers.ModelProviders
import com.kkkzheli.codexandroid.providers.ProviderDraft
import com.kkkzheli.codexandroid.providers.ProviderFormat
import com.kkkzheli.codexandroid.providers.ProviderModelFetcher
import com.kkkzheli.codexandroid.providers.ProviderTemplate
import com.kkkzheli.codexandroid.providers.ProviderTemplates
import com.kkkzheli.codexandroid.runtime.SystemProxy
import com.kkkzheli.codexandroid.ui.theme.CodexColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun providerFormatLabel(format: ProviderFormat): String = when (format) {
    ProviderFormat.RESPONSES -> L10n.t("Responses 直连", "Responses 直連", "Responses direct")
    ProviderFormat.ANTHROPIC -> L10n.t("Anthropic Messages · 本机桥接", "Anthropic Messages · 本機橋接", "Anthropic Messages · on-device bridge")
    ProviderFormat.OPENAI_CHAT -> L10n.t("OpenAI 兼容 Chat · 本机桥接", "OpenAI 相容 Chat · 本機橋接", "OpenAI-compatible Chat · on-device bridge")
}

private data class ProviderEditorState(
    val editingId: String? = null,
    val name: String = "",
    val id: String = "",
    val baseUrl: String = "",
    val apiKey: String = "",
    val models: String = "",
    val format: ProviderFormat = ProviderFormat.RESPONSES,
    val efforts: List<String> = DEFAULT_PROVIDER_EFFORTS,
    val defaultEffort: String = DEFAULT_PROVIDER_EFFORT,
    val contextWindow: Int = 0,
    val templateKey: String? = null,
)

@Composable
fun ProviderSettingsScreen(
    state: AppUiState,
    onBack: () -> Unit,
    onSaveProvider: (ProviderDraft) -> String?,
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
                        "接入主流模型厂商（Anthropic Claude、DeepSeek、Google Gemini、Kimi、通义千问、智谱 GLM、MiniMax、xAI Grok、OpenRouter、Mistral、OpenAI API 等）或任意兼容端点。点选模板后通常只需填写 API Key 与模型名；Anthropic Messages / OpenAI 兼容 Chat 格式会经本机桥接自动转换为 Codex Responses。",
                        "接入主流模型廠商（Anthropic Claude、DeepSeek、Google Gemini、Kimi、通義千問、智譜 GLM、MiniMax、xAI Grok、OpenRouter、Mistral、OpenAI API 等）或任意相容端點。點選模板後通常只需填寫 API Key 與模型名稱；Anthropic Messages / OpenAI 相容 Chat 格式會經本機橋接自動轉換為 Codex Responses。",
                        "Connect mainstream vendors (Anthropic Claude, DeepSeek, Google Gemini, Kimi, Qwen, Zhipu GLM, MiniMax, xAI Grok, OpenRouter, Mistral, OpenAI API and more) or any compatible endpoint. After picking a template you usually only enter the API key and model IDs; Anthropic Messages and OpenAI-compatible Chat formats are translated on-device to Codex Responses.",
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
                            "还没有自定义厂商。点击下方「添加厂商」，选择主流模板即可一键填入。",
                            "還沒有自訂廠商。點擊下方「新增廠商」，選擇主流模板即可一鍵填入。",
                            "No custom providers yet. Tap Add provider below and pick a mainstream template to fill everything in one tap.",
                        ),
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = CodexColors.TextMuted,
                        modifier = Modifier.padding(vertical = 10.dp),
                    )
                }
                state.providers.forEach { provider ->
                    val effortList = provider.efforts.joinToString(" / ") { effortLabel(it) }
                    val keyState = if (provider.apiKey.isBlank()) {
                        L10n.t("未配置密钥", "未設定金鑰", "no API key")
                    } else {
                        L10n.t("已配置密钥", "已設定金鑰", "API key saved")
                    }
                    ProviderCard(
                        name = provider.name,
                        subtitle = provider.baseUrl + "\n" + L10n.t(
                            "${providerFormatLabel(provider.format)} · ${provider.models.size} 个模型 · 推理：$effortList（默认 ${effortLabel(provider.defaultEffort)}）· $keyState",
                            "${providerFormatLabel(provider.format)} · ${provider.models.size} 個模型 · 推理：$effortList（預設 ${effortLabel(provider.defaultEffort)}）· $keyState",
                            "${providerFormatLabel(provider.format)} · ${provider.models.size} model(s) · reasoning: $effortList (default ${effortLabel(provider.defaultEffort)}) · $keyState",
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
                                    format = provider.format,
                                    efforts = provider.efforts,
                                    defaultEffort = provider.defaultEffort,
                                    contextWindow = provider.contextWindow,
                                    templateKey = ProviderTemplates.all.firstOrNull {
                                        !it.isCustom && it.id == provider.id
                                    }?.key,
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
                                "• Responses 直连：适用于官方支持 OpenAI Responses API 的厂商（OpenAI API、DeepSeek、Kimi、智谱 GLM、通义千问、MiniMax 等）。\n" +
                                    "• Anthropic Messages：填写 Anthropic（或兼容 Anthropic 的）Base URL 与 API Key，本机自动把 /v1/messages 与 Codex Responses 双向转换，支持思维链、工具调用与推理强度。\n" +
                                    "• OpenAI 兼容 Chat：适用于 Gemini、xAI Grok、OpenRouter、Mistral 等只提供 Chat Completions 的厂商，本机自动双向转换。\n" +
                                    "• 模板会预填 Base URL、接口格式、模型示例与可调推理强度；你只需填写 API Key，并可修改模型名。\n" +
                                    "• 所有自定义模型会写入静态模型目录元数据，不再出现“Model metadata not found”警告；API Key 只保存在本机应用私有目录，启动引擎时通过环境变量传入，不写入 config.toml，也不会出现在日志里。",
                                "• Responses 直連：適用於官方支援 OpenAI Responses API 的廠商（OpenAI API、DeepSeek、Kimi、智譜 GLM、通義千問、MiniMax 等）。\n" +
                                    "• Anthropic Messages：填寫 Anthropic（或相容 Anthropic 的）Base URL 與 API Key，本機自動把 /v1/messages 與 Codex Responses 雙向轉換，支援思維鏈、工具呼叫與推理強度。\n" +
                                    "• OpenAI 相容 Chat：適用於 Gemini、xAI Grok、OpenRouter、Mistral 等只提供 Chat Completions 的廠商，本機自動雙向轉換。\n" +
                                    "• 模板會預填 Base URL、介面格式、模型範例與可調推理強度；你只需填寫 API Key，並可修改模型名稱。\n" +
                                    "• 所有自訂模型會寫入靜態模型目錄中繼資料，不再出現「Model metadata not found」警告；API Key 只保存在本機應用程式私有目錄，啟動引擎時透過環境變數傳入，不寫入 config.toml，也不會出現在日誌裡。",
                                "• Responses direct: for vendors with an official OpenAI Responses API (OpenAI API, DeepSeek, Kimi, Zhipu GLM, Qwen, MiniMax and more).\n" +
                                    "• Anthropic Messages: enter an Anthropic (or Anthropic-compatible) Base URL and API key; this app converts between /v1/messages and Codex Responses on-device, including thinking, tool calls and reasoning effort.\n" +
                                    "• OpenAI-compatible Chat: for vendors that only offer Chat Completions (Gemini, xAI Grok, OpenRouter, Mistral and more); converted on-device.\n" +
                                    "• Templates prefill the Base URL, wire format, example models and selectable reasoning efforts; you normally only add the API key and can edit model IDs.\n" +
                                    "• Custom models are added to a static model catalog, so the \"Model metadata not found\" warning no longer appears. API keys stay in app-private storage, are passed to the engine via environment variables, are never written to config.toml and never appear in logs.",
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
            onSave = { draft ->
                val error = onSaveProvider(draft)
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
private fun TemplateChip(
    template: ProviderTemplate,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        color = if (selected) CodexColors.MenuSelected else CodexColors.Card,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, if (selected) CodexColors.AccentSoft else CodexColors.Divider),
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
    ) {
        Text(
            text = template.title,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = CodexColors.TextPrimary,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProviderEditorDialog(
    initial: ProviderEditorState,
    onDismiss: () -> Unit,
    onSave: (ProviderDraft) -> String?,
) {
    var name by remember { mutableStateOf(initial.name) }
    var id by remember { mutableStateOf(initial.id) }
    var baseUrl by remember { mutableStateOf(initial.baseUrl) }
    var apiKey by remember { mutableStateOf(initial.apiKey) }
    var models by remember { mutableStateOf(initial.models) }
    var format by remember { mutableStateOf(initial.format) }
    var efforts by remember { mutableStateOf(initial.efforts) }
    var defaultEffort by remember { mutableStateOf(initial.defaultEffort) }
    var templateKey by remember { mutableStateOf(initial.templateKey) }
    val initialTemplateDefault = remember {
        ProviderTemplates.all.firstOrNull { it.key == initial.templateKey }?.contextWindow ?: initial.contextWindow
    }
    var support1m by remember { mutableStateOf(ProviderTemplates.supports1m(initial.contextWindow)) }
    var baseContextWindow by remember {
        mutableStateOf(if (ProviderTemplates.supports1m(initial.contextWindow)) initialTemplateDefault else initial.contextWindow)
    }
    var contextWindow by remember { mutableStateOf(initial.contextWindow) }
    var showKey by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var fetchingModels by remember { mutableStateOf(false) }
    var fetchMessage by remember { mutableStateOf<String?>(null) }
    var fetchError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val selectedTemplate = ProviderTemplates.all.firstOrNull { it.key == templateKey }

    fun applyTemplate(template: ProviderTemplate) {
        templateKey = template.key
        format = template.format
        efforts = template.efforts
        defaultEffort = template.defaultEffort
        baseContextWindow = template.contextWindow
        support1m = ProviderTemplates.supports1m(template.contextWindow)
        contextWindow = ProviderTemplates.effectiveContextWindow(baseContextWindow, support1m)
        fetchMessage = null
        fetchError = null
        if (template.isCustom) {
            name = ""
            id = ""
            baseUrl = ""
            models = ""
        } else {
            name = template.displayName
            id = template.id
            baseUrl = template.baseUrl
            models = template.modelsText()
        }
    }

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
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (initial.editingId == null) {
                    Text(
                        text = L10n.t(
                            "主流模型模板（点选一键填入，只需再填 API Key，模型名可按需修改）",
                            "主流模型模板（點選一鍵填入，只需再填 API Key，模型名稱可按需修改）",
                            "Mainstream templates (tap to fill; just add your API key and edit models if needed)",
                        ),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = CodexColors.TextPrimary,
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ProviderTemplates.all.forEach { template ->
                            TemplateChip(template, templateKey == template.key) { applyTemplate(template) }
                        }
                    }
                    if (selectedTemplate != null && selectedTemplate.note().isNotBlank()) {
                        Text(
                            text = selectedTemplate.note(),
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            color = CodexColors.TextMuted,
                        )
                    }
                }
                Surface(
                    color = CodexColors.MenuSelected,
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        text = L10n.t(
                            "接口格式：${providerFormatLabel(format)}",
                            "介面格式：${providerFormatLabel(format)}",
                            "Wire format: ${providerFormatLabel(format)}",
                        ),
                        fontSize = 11.sp,
                        color = CodexColors.TextSecondary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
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
                    label = { Text(L10n.t("Base URL", "Base URL", "Base URL")) },
                    placeholder = {
                        Text(
                            when (format) {
                                ProviderFormat.RESPONSES -> "https://api.deepseek.com"
                                ProviderFormat.ANTHROPIC -> "https://api.anthropic.com"
                                ProviderFormat.OPENAI_CHAT -> "https://api.example.com/v1"
                            },
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text(L10n.t("API Key（只保存在本机）", "API Key（只保存在本機）", "API Key (stored on-device only)")) },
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
                    placeholder = {
                        Text(
                            when (format) {
                                ProviderFormat.RESPONSES -> "deepseek-flash, deepseek-v4-pro"
                                ProviderFormat.ANTHROPIC -> "claude-opus-5-6, claude-sonnet-5-6"
                                ProviderFormat.OPENAI_CHAT -> "gemini-3.5-flash, gemini-3.1-pro-preview"
                            },
                        )
                    },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = L10n.t(
                            "联网查询厂商当前可用模型并自动填入",
                            "聯網查詢廠商目前可用模型並自動填入",
                            "Look up the vendor's current models online and fill them in",
                        ),
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = CodexColors.TextMuted,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        enabled = !fetchingModels,
                        onClick = {
                            val base = baseUrl.trim()
                            val key = apiKey.trim()
                            fetchMessage = null
                            fetchError = null
                            when {
                                base.isEmpty() -> fetchError = L10n.t("请先填写 Base URL", "請先填寫 Base URL", "Enter the Base URL first")
                                !base.startsWith("https://", ignoreCase = true) && !base.startsWith("http://", ignoreCase = true) ->
                                    fetchError = L10n.t("Base URL 必须以 http:// 或 https:// 开头", "Base URL 必須以 http:// 或 https:// 開頭", "Base URL must start with http:// or https://")
                                key.isEmpty() -> fetchError = L10n.t("请先填写 API Key 再联网查询模型", "請先填寫 API Key 再聯網查詢模型", "Enter the API key before looking up models")
                                else -> {
                                    fetchingModels = true
                                    val requestFormat = format
                                    val templateIds = selectedTemplate?.models.orEmpty()
                                    val appContext = context.applicationContext
                                    scope.launch {
                                        val outcome = withContext(Dispatchers.IO) {
                                            try {
                                                val proxy = runCatching { SystemProxy.detect(appContext) }.getOrNull()
                                                Result.success(ProviderModelFetcher.fetch(requestFormat, base, key, proxy))
                                            } catch (t: Throwable) {
                                                if (t is kotlinx.coroutines.CancellationException) throw t
                                                Result.failure(t)
                                            }
                                        }
                                        fetchingModels = false
                                        outcome.onSuccess { remote ->
                                            if (remote.isEmpty()) {
                                                fetchError = L10n.t("未查询到可用模型，请检查 API Key 与 Base URL", "未查詢到可用模型，請檢查 API Key 與 Base URL", "No models returned; check the API key and Base URL")
                                            } else {
                                                val existingIds = ModelProviders.parseModels(models)
                                                val selected = ProviderModelFetcher.selectForFill(remote, existingIds, templateIds)
                                                if (selected.isEmpty()) {
                                                    fetchError = L10n.t(
                                                        "查询到 ${remote.size} 个模型，但没有可用于对话的文本模型",
                                                        "查詢到 ${remote.size} 個模型，但沒有可用於對話的文字模型",
                                                        "Found ${remote.size} models, but none are text chat models",
                                                    )
                                                } else {
                                                    models = selected.joinToString(", ") { it.id }
                                                    fetchMessage = if (selected.size < remote.size) {
                                                        L10n.t(
                                                            "已联网查询到 ${remote.size} 个模型，已填入 ${selected.size} 个对话模型（其余非对话或超出上限的模型已省略）",
                                                            "已聯網查詢到 ${remote.size} 個模型，已填入 ${selected.size} 個對話模型（其餘非對話或超出上限的模型已省略）",
                                                            "Found ${remote.size} models online; filled ${selected.size} chat models (non-chat or over-limit entries omitted)",
                                                        )
                                                    } else {
                                                        L10n.t(
                                                            "已联网查询到 ${remote.size} 个模型，已全部填入",
                                                            "已聯網查詢到 ${remote.size} 個模型，已全部填入",
                                                            "Found ${remote.size} models online; filled all of them",
                                                        )
                                                    }
                                                }
                                            }
                                        }.onFailure { failure ->
                                            val detail = failure.message ?: failure.toString()
                                            fetchError = L10n.t("联网查询失败：$detail", "聯網查詢失敗：$detail", "Online lookup failed: $detail")
                                        }
                                    }
                                }
                            }
                        },
                    ) {
                        Text(
                            text = if (fetchingModels) L10n.t("查询中…", "查詢中…", "Looking up…")
                            else L10n.t("一键填入", "一鍵填入", "Fetch & fill"),
                            fontSize = 12.sp,
                        )
                    }
                }
                fetchMessage?.let { message ->
                    Text(
                        text = message,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = CodexColors.AccentSoft,
                    )
                }
                fetchError?.let { message ->
                    Text(
                        text = message,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = CodexColors.Danger,
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            val next = !support1m
                            support1m = next
                            contextWindow = ProviderTemplates.effectiveContextWindow(baseContextWindow, next)
                        }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = support1m,
                        onCheckedChange = { next ->
                            support1m = next
                            contextWindow = ProviderTemplates.effectiveContextWindow(baseContextWindow, next)
                        },
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = L10n.t("支持 1M 上下文", "支援 1M 上下文", "Supports 1M context"),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = CodexColors.TextPrimary,
                        )
                        Text(
                            text = L10n.t(
                                "勾选后上下文窗口设为 1M（1,000,000 Token）；不勾选使用模板默认值（${contextWindowLabel(baseContextWindow)}）。仅对支持 1M 上下文的模型生效。",
                                "勾選後上下文視窗設為 1M（1,000,000 Token）；不勾選使用範本預設值（${contextWindowLabel(baseContextWindow)}）。僅對支援 1M 上下文的模型生效。",
                                "When checked, the context window is set to 1M (1,000,000 tokens); otherwise the template default (${contextWindowLabel(baseContextWindow)}) is used. Only enable for models that support a 1M context.",
                            ),
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            color = CodexColors.TextMuted,
                        )
                    }
                }
                Text(
                    text = L10n.t(
                        "推理强度档位：${efforts.joinToString(" / ") { effortLabel(it) }} · 默认：${effortLabel(defaultEffort)}" +
                            if (contextWindow > 0) " · 上下文：${contextWindowLabel(contextWindow)}" else "",
                        "推理強度檔位：${efforts.joinToString(" / ") { effortLabel(it) }} · 預設：${effortLabel(defaultEffort)}" +
                            if (contextWindow > 0) " · 上下文：${contextWindowLabel(contextWindow)}" else "",
                        "Reasoning efforts: ${efforts.joinToString(" / ") { effortLabel(it) }} · default: ${effortLabel(defaultEffort)}" +
                            if (contextWindow > 0) " · context: ${contextWindowLabel(contextWindow)}" else "",
                    ),
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = CodexColors.TextSecondary,
                )
                Text(
                    text = when (format) {
                        ProviderFormat.RESPONSES -> L10n.t(
                            "直接连接厂商 Responses API；API Key 仅存本机私有目录并通过环境变量传入引擎。保存后会自动重启引擎。",
                            "直接連線廠商 Responses API；API Key 僅存本機私有目錄並透過環境變數傳入引擎。儲存後會自動重啟引擎。",
                            "Connects directly to the vendor's Responses API. The API key stays in app-private storage and is passed to the engine via env; saving restarts the engine.",
                        )
                        ProviderFormat.ANTHROPIC -> L10n.t(
                            "Anthropic Messages 请求由本机 127.0.0.1 桥接转换为 Codex Responses（支持思维链签名回传与工具调用）；API Key 不会离开本机。保存后会自动重启引擎。",
                            "Anthropic Messages 請求由本機 127.0.0.1 橋接轉換為 Codex Responses（支援思維鏈簽章回傳與工具呼叫）；API Key 不會離開本機。儲存後會自動重啟引擎。",
                            "Anthropic Messages requests are translated to Codex Responses by an on-device 127.0.0.1 bridge (thinking signatures and tool calls supported); the API key never leaves the device. Saving restarts the engine.",
                        )
                        ProviderFormat.OPENAI_CHAT -> L10n.t(
                            "OpenAI 兼容 Chat Completions 请求由本机 127.0.0.1 桥接转换为 Codex Responses（支持流式文本、思维链与工具调用）；API Key 不会离开本机。保存后会自动重启引擎。",
                            "OpenAI 相容 Chat Completions 請求由本機 127.0.0.1 橋接轉換為 Codex Responses（支援串流文字、思維鏈與工具呼叫）；API Key 不會離開本機。儲存後會自動重啟引擎。",
                            "OpenAI-compatible Chat Completions requests are translated to Codex Responses by an on-device 127.0.0.1 bridge (streaming text, reasoning and tool calls supported); the API key never leaves the device. Saving restarts the engine.",
                        )
                    },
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
                    val failure = onSave(
                        ProviderDraft(
                            editingId = initial.editingId,
                            name = name,
                            id = id,
                            baseUrl = baseUrl,
                            apiKey = apiKey,
                            modelsText = models,
                            format = format,
                            efforts = efforts,
                            defaultEffort = defaultEffort,
                            contextWindow = contextWindow,
                        ),
                    )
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

internal fun contextWindowLabel(value: Int): String = when {
    value <= 0 -> "—"
    value >= 1_000_000 -> "${value / 1_000_000}M"
    else -> "${value / 1000}K"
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
