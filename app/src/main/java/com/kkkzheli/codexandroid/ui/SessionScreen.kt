// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import com.kkkzheli.codexandroid.app.L10n
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.ViewSidebar
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.kkkzheli.codexandroid.R
import com.kkkzheli.codexandroid.app.AppUiState
import com.kkkzheli.codexandroid.app.ChatGptTab
import com.kkkzheli.codexandroid.app.SlashCommand
import com.kkkzheli.codexandroid.app.SlashDispatch
import com.kkkzheli.codexandroid.providers.ModelProviders
import com.kkkzheli.codexandroid.usage.TokenAccounting
import com.kkkzheli.codexandroid.usage.UsageFormat
import com.kkkzheli.codexandroid.usage.toBreakdown
import com.kkkzheli.codexandroid.protocol.ChatItem
import com.kkkzheli.codexandroid.protocol.RunMode
import com.kkkzheli.codexandroid.protocol.ThreadView
import com.kkkzheli.codexandroid.protocol.TokenUsage
import com.kkkzheli.codexandroid.ui.components.CommandCard
import com.kkkzheli.codexandroid.ui.components.ErrorBanner
import com.kkkzheli.codexandroid.ui.components.FileChangeCard
import com.kkkzheli.codexandroid.ui.components.PlanStepsCard
import com.kkkzheli.codexandroid.ui.components.PlanTextCard
import com.kkkzheli.codexandroid.ui.components.ReasoningCard
import com.kkkzheli.codexandroid.ui.components.CollabAgentCard
import com.kkkzheli.codexandroid.ui.components.ContextCompactionCard
import com.kkkzheli.codexandroid.ui.components.DynamicToolCallCard
import com.kkkzheli.codexandroid.ui.components.ImageGenerationCard
import com.kkkzheli.codexandroid.ui.components.ImageViewCard
import com.kkkzheli.codexandroid.ui.components.McpToolCallCard
import com.kkkzheli.codexandroid.ui.components.ReviewModeCard
import com.kkkzheli.codexandroid.ui.components.UnknownItem
import com.kkkzheli.codexandroid.ui.components.WebSearchCard
import com.kkkzheli.codexandroid.ui.components.UserMessageBubble
import com.kkkzheli.codexandroid.ui.components.WarningBanner
import com.kkkzheli.codexandroid.ui.theme.CodexColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.util.Locale

private enum class ComposerPopup { None, Access, Model, Add }

private enum class InfoDialog { Computer, Project, Panel }

@Composable
fun SessionScreen(
    state: AppUiState,
    compact: Boolean,
    onOpenDrawer: () -> Unit,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onSteer: () -> Unit,
    onRetry: () -> Unit,
    onDismissError: () -> Unit,
    onRestartEngine: () -> Unit,
    onSelectModel: (String) -> Unit,
    onSelectEffort: (String) -> Unit,
    onSelectServiceTier: (String?) -> Unit = {},
    onSelectProvider: (String) -> Unit = {},
    onRefreshModels: () -> Unit = {},
    onRefreshProviderBalances: () -> Unit = {},
    onSelectRunMode: (RunMode) -> Unit,
    onRename: (String) -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    onApprove: (JsonElement, JsonObject) -> Unit,
    onReject: (JsonElement, String) -> Unit,
    workTab: Boolean = false,
    placeholderOverride: String? = null,
    onSelectTab: ((ChatGptTab) -> Unit)? = null,
    onAttachFile: ((android.net.Uri) -> Unit)? = null,
    onRemoveAttachment: (String) -> Unit = {},
    onOpenFinance: (() -> Unit)? = null,
    onWorkIncognito: (() -> Unit)? = null,
    onOpenContext: (() -> Unit)? = null,
    onSlashCommand: ((SlashCommand, String) -> Unit)? = null,
    onPlanModeClick: (() -> Unit)? = null,
    onReauthMcp: ((String) -> Unit)? = null,
    onDismissNotice: (() -> Unit)? = null,
    transcribeAudio: (suspend (ByteArray) -> String)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val marginPx = with(density) { 16.dp.roundToPx() }
    val gapPx = with(density) { 8.dp.roundToPx() }
    val headerMarginPx = with(density) { 8.dp.roundToPx() }

    var threadMenuOpen by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var showLearnMore by remember { mutableStateOf(false) }
    var infoDialog by remember { mutableStateOf<InfoDialog?>(null) }
    var composerPopup by remember { mutableStateOf(ComposerPopup.None) }
    var slashArgCommand by remember { mutableStateOf<SlashCommand?>(null) }
    var cursorToEndRequest by remember { mutableStateOf(0) }
    var scrollTick by remember { mutableStateOf(0) }
    val latestInput by rememberUpdatedState(state.input)
    val attachLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onAttachFile?.invoke(uri)
    }
    val voice = rememberVoiceInput(
        onText = { spoken ->
            val base = latestInput
            onInputChange(base + (if (base.isBlank() || base.last().isWhitespace()) "" else " ") + spoken)
        },
        transcribe = transcribeAudio,
    )
    val prefill: (String) -> Unit = { prefix ->
        val current = latestInput
        onInputChange(if (current.isBlank()) prefix else prefix + current)
    }
    val onAddMenuItem: (String) -> Unit = { label ->
        composerPopup = ComposerPopup.None
        when (label) {
            context.getString(R.string.add_files), workAddLabelFiles() -> attachLauncher.launch(arrayOf("*/*"))
            context.getString(R.string.add_goal), workAddLabelGoal() -> slashArgCommand = SlashCommand.GOAL
            context.getString(R.string.add_plan_mode), workAddLabelPlan() -> onSlashCommand?.invoke(SlashCommand.PLAN, "")
            context.getString(R.string.add_draw), workAddLabelDraw() -> prefill(L10n.t("请帮我绘制：", "請幫我繪製：", "Draw for me: "))
            workAddLabelProject() -> infoDialog = InfoDialog.Project
            "Finances" -> onOpenFinance?.invoke()
            else -> prefill(L10n.t("使用 $label 插件：", "使用 $label 外掛：", "Use the $label plugin: "))
        }
    }

    val view = state.threadView
    val sessionThreadId = (state.screen as? Screen.Session)?.threadId
    val activeThreadId = view?.threadId ?: sessionThreadId
    val hasThread = activeThreadId != null
    val summary = state.threads.firstOrNull { it.id == activeThreadId }
    val fallbackTitle = view?.turns
        ?.firstNotNullOfOrNull { turn -> turn.items.firstOrNull { it is ChatItem.UserMessage } as? ChatItem.UserMessage }
        ?.text
        ?.lineSequence()
        ?.firstOrNull { it.isNotBlank() }
        ?.trim()
        ?.let { if (it.length > 40) it.take(39) + "…" else it }
    val title = when {
        summary != null -> threadTitle(summary)
        fallbackTitle != null -> fallbackTitle
        hasThread -> stringResource(R.string.session_title)
        else -> stringResource(R.string.session_title_new)
    }
    val loadFailed = view == null && state.threadError != null && !state.threadLoading && hasThread
    val loading = view == null && !loadFailed && (state.threadLoading || hasThread)
    val isNewChat = !hasThread && view == null && !state.threadLoading && state.threadError == null
    val inputEnabled = state.engineReady && (view != null || !hasThread)
    val activeProviderKey = state.selectedProvider.takeIf { providerId ->
        providerId != ModelProviders.OPENAI && state.providers.any { it.id == providerId }
    }
    val selectedModelInfo = state.models.firstOrNull {
        it.providerId == activeProviderKey && (it.model == state.selectedModel || it.id == state.selectedModel)
    }
    val modelLabel = modelPickerLabel(selectedModelInfo, state.selectedModel)
    val effortText = state.selectedEffort?.let { effortLabel(it) }
    val speedText = state.selectedServiceTier?.let { tierId ->
        selectedModelInfo?.serviceTiers?.firstOrNull { it.id == tierId }?.name ?: tierId
    }
    val modelEffortLabel = listOfNotNull(modelLabel, effortText, speedText).joinToString(" ")
    val placeholder = when {
        workTab -> workPlaceholder()
        placeholderOverride != null -> placeholderOverride
        hasThread -> stringResource(R.string.composer_placeholder_thread)
        else -> stringResource(R.string.composer_placeholder_new)
    }
    val running = view?.activeTurnId != null
    val slashMatches = SlashCommand.matching(state.input)
    val submitComposer: ((() -> Unit) -> Unit) = { onPlain ->
        scrollTick++
        composerPopup = ComposerPopup.None
        val parsed = SlashCommand.parse(latestInput)
        if (parsed != null) {
            val (cmd, arg) = parsed
            when (cmd.dispatchFor(arg)) {
                SlashDispatch.OpenModelPicker -> {
                    onInputChange("")
                    composerPopup = ComposerPopup.Model
                    cursorToEndRequest++
                }

                SlashDispatch.RequestArgument -> {
                    onInputChange("")
                    slashArgCommand = cmd
                    cursorToEndRequest++
                }

                SlashDispatch.Execute -> {
                    onInputChange("")
                    onSlashCommand?.invoke(cmd, arg)
                }
            }
        } else {
            onPlain()
        }
    }
    val contextInfo = state.threadTokenUsage
    val contextPercent = contextPercentUsed(state)

    Box(modifier = modifier.fillMaxSize().background(CodexColors.Main)) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (workTab) {
                ChatGptTopBar(
                    compact = compact,
                    selected = ChatGptTab.WORK,
                    onSelectTab = { tab -> onSelectTab?.invoke(tab) },
                    onOpenDrawer = onOpenDrawer,
                    onInfo = { infoDialog = InfoDialog.Panel },
                    onToggleIncognito = onWorkIncognito,
                )
            } else if (hasThread) {
                SessionHeader(
                    compact = compact,
                    title = title,
                    marginPx = headerMarginPx,
                    onOpenDrawer = onOpenDrawer,
                    menuOpen = threadMenuOpen,
                    onToggleMenu = { threadMenuOpen = !threadMenuOpen },
                    onDismissMenu = { threadMenuOpen = false },
                    onRename = {
                        threadMenuOpen = false
                        showRename = true
                    },
                    onArchive = {
                        threadMenuOpen = false
                        onArchive()
                    },
                    onDelete = {
                        threadMenuOpen = false
                        showDelete = true
                    },
                )
            } else if (compact && !loading) {
                Box(modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 6.dp)) {
                    SidebarToggleButton(onOpenDrawer)
                }
            }

            EngineFailedBanner(state = state, onRestartEngine = onRestartEngine)

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxSize()) {
                    AnimatedVisibility(
                        visible = !loadFailed && state.threadError != null,
                        enter = expandVertically(spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(180)),
                        exit = shrinkVertically(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)) + fadeOut(tween(130)),
                    ) {
                        state.threadError?.let { error -> NoticeBar(message = error, onDismiss = onDismissError) }
                    }
                    AnimatedVisibility(
                        visible = state.notice != null,
                        enter = expandVertically(spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(180)),
                        exit = shrinkVertically(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)) + fadeOut(tween(130)),
                    ) {
                        state.notice?.let { message ->
                            InfoNoticeBar(message = message, onDismiss = { onDismissNotice?.invoke() })
                        }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when {
                            loading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    strokeWidth = 2.5.dp,
                                    color = CodexColors.Accent,
                                )
                            }

                            loadFailed -> LoadFailedView(message = state.threadError.orEmpty(), onRetry = onRetry)

                            view == null && isNewChat -> NewChatEmptyState(title = if (workTab) workEmptyTitle() else null, showLogo = !workTab)

                            view == null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    strokeWidth = 2.5.dp,
                                    color = CodexColors.Accent,
                                )
                            }

                            else -> SessionChatList(
                                view = view,
                                scrollTick = scrollTick,
                                onReauthMcp = onReauthMcp,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }

            Box(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (contextInfo != null && view != null && !workTab) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(end = 16.dp, bottom = 2.dp),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            ContextChip(
                                percent = contextPercent,
                                tokens = contextInfo.contextTokens,
                                windowTokens = displayContextWindow(state, contextInfo),
                                onClick = { onOpenContext?.invoke() },
                            )
                        }
                    }
                    KzlDiveActiveBar(
                        onStop = { com.kkkzheli.codexandroid.dive.KzlDiveService.stop(context) },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                    CodexComposer(
                        input = state.input,
                        sending = state.sending,
                        activeTurn = running,
                        enabled = inputEnabled,
                        runMode = state.runMode,
                        isNewThread = isNewChat && !running && !workTab,
                        workBar = workTab,
                        placeholder = placeholder,
                        modelEffortLabel = modelEffortLabel,
                        planMode = state.planMode,
                        onPlanModeClick = onPlanModeClick,
                        onInputChange = onInputChange,
                        onSend = { submitComposer(onSend) },
                    onStop = onStop,
                    onSteer = { submitComposer(onSteer) },
                    onAccessClick = {
                        composerPopup = if (composerPopup == ComposerPopup.Access) ComposerPopup.None else ComposerPopup.Access
                    },
                    onModelClick = {
                        composerPopup = if (composerPopup == ComposerPopup.Model) ComposerPopup.None else ComposerPopup.Model
                    },
                    onAttachClick = {
                        composerPopup = if (composerPopup == ComposerPopup.Add) ComposerPopup.None else ComposerPopup.Add
                    },
                    onProjectClick = { infoDialog = InfoDialog.Project },
                    onComputerClick = { infoDialog = InfoDialog.Computer },
                    onMicClick = { voice.onMicClick() },
                    voiceRecording = voice.recording,
                    voiceTranscribing = voice.transcribing,
                    voiceAmplitude = { voice.amplitude },
                    attachments = state.attachments,
                    onRemoveAttachment = onRemoveAttachment,
                    cursorToEndRequest = cursorToEndRequest,
                )
                }
                when (composerPopup) {
                    ComposerPopup.Access -> Popup(
                        popupPositionProvider = AboveAnchorPositionProvider(horizontalMarginPx = marginPx, gapPx = gapPx),
                        onDismissRequest = { composerPopup = ComposerPopup.None },
                        properties = PopupProperties(focusable = true),
                    ) {
                        AccessModePopup(
                            current = state.runMode,
                            onSelect = { mode ->
                                onSelectRunMode(mode)
                                composerPopup = ComposerPopup.None
                            },
                            onLearnMore = {
                                composerPopup = ComposerPopup.None
                                showLearnMore = true
                            },
                        )
                    }

                    ComposerPopup.Model -> Popup(
                        popupPositionProvider = AboveAnchorPositionProvider(
                            alignEnd = true,
                            horizontalMarginPx = marginPx,
                            gapPx = gapPx,
                        ),
                        onDismissRequest = { composerPopup = ComposerPopup.None },
                        properties = PopupProperties(focusable = true),
                    ) {
                        ModelEffortPopup(
                            state = state,
                            onSelectModel = onSelectModel,
                            onSelectEffort = onSelectEffort,
                            onSelectServiceTier = onSelectServiceTier,
                            onSelectProvider = onSelectProvider,
                            onRefreshModels = onRefreshModels,
                            onRefreshProviderBalances = onRefreshProviderBalances,
                        )
                    }

                    ComposerPopup.Add -> Popup(
                        popupPositionProvider = AboveAnchorPositionProvider(horizontalMarginPx = marginPx, gapPx = gapPx),
                        onDismissRequest = { composerPopup = ComposerPopup.None },
                        properties = PopupProperties(focusable = true),
                    ) {
                        val pluginItems = installedPluginItems(state.plugins)
                        if (workTab) {
                            WorkAddMenuPopup(plugins = pluginItems, onItemClick = onAddMenuItem)
                        } else {
                            AddMenuPopup(plugins = pluginItems, onItemClick = onAddMenuItem)
                        }
                    }

                    ComposerPopup.None -> Unit
                }
                if (slashMatches.isNotEmpty() && composerPopup == ComposerPopup.None) {
                    Popup(
                        popupPositionProvider = AboveAnchorPositionProvider(horizontalMarginPx = marginPx, gapPx = gapPx),
                        onDismissRequest = {},
                        properties = PopupProperties(focusable = false),
                    ) {
                        SlashCommandPopup(
                            matches = slashMatches,
                            onPick = { cmd ->
                                val arg = SlashCommand.argument(latestInput)
                                when (cmd.dispatchFor(arg)) {
                                    SlashDispatch.OpenModelPicker -> {
                                        onInputChange("")
                                        composerPopup = ComposerPopup.Model
                                        cursorToEndRequest++
                                    }

                                    SlashDispatch.RequestArgument -> {
                                        onInputChange("")
                                        slashArgCommand = cmd
                                        cursorToEndRequest++
                                    }

                                    SlashDispatch.Execute -> {
                                        onInputChange("")
                                        cursorToEndRequest++
                                        onSlashCommand?.invoke(cmd, arg)
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    state.pendingApprovals.firstOrNull()?.let { pending ->
        ApprovalSheet(
            pending = pending,
            threadView = state.threadView,
            onApprove = onApprove,
            onReject = onReject,
        )
    }

    if (showRename) {
        RenameThreadDialog(
            initial = summary?.name ?: title,
            onDismiss = { showRename = false },
            onConfirm = { name ->
                showRename = false
                onRename(name)
            },
        )
    }
    if (showDelete) {
        DeleteThreadDialog(
            onDismiss = { showDelete = false },
            onConfirm = {
                showDelete = false
                onDelete()
            },
        )
    }
    if (showLearnMore) {
        LearnMoreDialog(onDismiss = { showLearnMore = false })
    }
    slashArgCommand?.let { command ->
        SlashArgumentDialog(
            command = command,
            onDismiss = { slashArgCommand = null },
            onConfirm = { value ->
                slashArgCommand = null
                cursorToEndRequest++
                onSlashCommand?.invoke(command, value)
            },
        )
    }
    infoDialog?.let { dialog ->
        val workspace = "/root/workspace"
        val titleRes: Int
        val messageRes: Int
        when (dialog) {
            InfoDialog.Computer -> {
                titleRes = R.string.composer_computer_title
                messageRes = R.string.composer_computer_message
            }

            InfoDialog.Project -> {
                titleRes = R.string.composer_project_title
                messageRes = R.string.composer_project_message
            }

            InfoDialog.Panel -> {
                titleRes = R.string.chatgpt_panel
                messageRes = R.string.chatgpt_panel_unavailable
            }
        }
        AlertDialog(
            onDismissRequest = { infoDialog = null },
            containerColor = CodexColors.Menu,
            titleContentColor = CodexColors.TextPrimary,
            textContentColor = CodexColors.TextSecondary,
            title = { Text(stringResource(titleRes)) },
            text = { Text(stringResource(messageRes, workspace)) },
            confirmButton = {
                TextButton(onClick = { infoDialog = null }) {
                    Text(stringResource(R.string.session_confirm), color = CodexColors.AccentSoft)
                }
            },
        )
    }
}

private fun toast(context: Context, text: String) {
    Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
}

@Composable
private fun ContextChip(
    percent: Int?,
    tokens: Long,
    windowTokens: Long?,
    onClick: () -> Unit,
) {
    val label = when {
        percent != null -> stringResource(R.string.context_chip, percent)
        else -> stringResource(R.string.context_chip_tokens, UsageFormat.tokenCount(tokens))
    }
    val tint = when {
        percent != null && percent >= 85 -> CodexColors.Accent
        else -> CodexColors.TextSecondary
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0x1AFFFFFF))
            .bouncyClickable(pressedScale = 0.93f, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(tint),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            color = CodexColors.TextSecondary,
        )
    }
}

@Composable
internal fun SidebarToggleButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .bouncyClickable(pressedScale = 0.84f, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.ViewSidebar,
            contentDescription = stringResource(R.string.session_open_sidebar),
            tint = CodexColors.TextPrimary,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun SessionHeader(
    compact: Boolean,
    title: String,
    marginPx: Int,
    onOpenDrawer: () -> Unit,
    menuOpen: Boolean,
    onToggleMenu: () -> Unit,
    onDismissMenu: () -> Unit,
    onRename: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .padding(start = if (compact) 6.dp else 10.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (compact) SidebarToggleButton(onOpenDrawer)
        Box {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .bouncyClickable(pressedScale = 0.96f, onClick = onToggleMenu)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CodexColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 250.dp),
                )
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.session_thread_menu),
                    tint = CodexColors.TextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (menuOpen) {
                Popup(
                    popupPositionProvider = BelowAnchorPositionProvider(horizontalMarginPx = marginPx, gapPx = 2),
                    onDismissRequest = onDismissMenu,
                    properties = PopupProperties(focusable = true),
                ) {
                    CodexMenuCard(width = 200.dp) {
                        CodexMenuItem(
                            icon = Icons.Outlined.Edit,
                            label = stringResource(R.string.threads_rename),
                            onClick = onRename,
                        )
                        CodexMenuItem(
                            icon = Icons.Outlined.Archive,
                            label = stringResource(R.string.threads_archive),
                            onClick = onArchive,
                        )
                        CodexMenuDivider()
                        CodexMenuItem(
                            icon = Icons.Outlined.Delete,
                            label = stringResource(R.string.threads_delete),
                            tint = CodexColors.Danger,
                            iconTint = CodexColors.Danger,
                            onClick = onDelete,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .bouncyClickable(pressedScale = 0.84f, onClick = onToggleMenu),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.MoreHoriz,
                contentDescription = stringResource(R.string.session_thread_menu),
                tint = CodexColors.TextPrimary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun NewChatEmptyState(title: String? = null, showLogo: Boolean = true) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (showLogo) {
            CodexLogoMark(size = 56.dp, tint = CodexColors.TextSecondary)
            Spacer(Modifier.height(22.dp))
        }
        Text(
            text = title ?: stringResource(R.string.session_empty_question),
            fontSize = 28.sp,
            lineHeight = 34.sp,
            fontWeight = FontWeight.Bold,
            color = CodexColors.TextPrimary,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun LoadFailedView(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Default.ErrorOutline,
            contentDescription = null,
            tint = CodexColors.Danger,
            modifier = Modifier.size(30.dp),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.session_load_error_title),
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            color = CodexColors.TextPrimary,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = CodexColors.TextSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = onRetry,
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = CodexColors.TextPrimary,
                contentColor = Color(0xFF0D0D0D),
            ),
        ) {
            Text(stringResource(R.string.session_retry), fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun EngineFailedBanner(state: AppUiState, onRestartEngine: () -> Unit) {
    if (!state.engineState.startsWith(L10n.t("失败", "失敗", "Failed"))) return
    Surface(color = CodexColors.Menu, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = CodexColors.Danger,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = state.engineState,
                style = MaterialTheme.typography.bodySmall,
                color = CodexColors.Danger,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRestartEngine) {
                Text(stringResource(R.string.session_restart_engine), color = CodexColors.AccentSoft)
            }
        }
    }
}

@Composable
private fun InfoNoticeBar(message: String, onDismiss: () -> Unit) {
    Surface(color = CodexColors.Menu, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = CodexColors.Accent,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = CodexColors.TextPrimary,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.session_dismiss_error),
                    tint = CodexColors.TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun NoticeBar(message: String, onDismiss: () -> Unit) {
    Surface(color = CodexColors.Menu, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = CodexColors.Danger,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = CodexColors.Danger,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.session_dismiss_error),
                    tint = CodexColors.TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun SessionChatList(
    view: ThreadView,
    scrollTick: Int,
    onReauthMcp: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val entries = remember(view.turns, view.activeTurnId, view.warnings, view.lastError) { buildChatEntries(view) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val lastTurnId = view.turns.lastOrNull()?.id
    val hasInProgressStatus = entries.any { it is ChatEntry.TurnStatus && it.status == "inProgress" }
    val showIndicator = view.activeTurnId != null && !hasInProgressStatus
    val activeTurn = view.turns.firstOrNull { it.id == view.activeTurnId }
    val activeItems = activeTurn?.items.orEmpty()
    val placeholderStart = remember(view.activeTurnId) {
        activeTurn?.startedAtMs ?: System.currentTimeMillis()
    }
    val hidePlaceholderAfterOutput = activeItems.any {
        it !is ChatItem.UserMessage && it !is ChatItem.Reasoning && it !is ChatItem.Hidden
    }
    val showThinkingPlaceholder = view.activeTurnId != null &&
        activeItems.none { it is ChatItem.Reasoning } &&
        !hidePlaceholderAfterOutput
    val tailCount = (if (showIndicator) 1 else 0) + (if (showThinkingPlaceholder) 1 else 0)

    // Opening a thread lands on the latest message; sending starts at the bottom.
    LaunchedEffect(view.threadId, scrollTick) {
        val target = entries.size + tailCount - 1
        if (target >= 0) listState.scrollToItem(target)
    }

    // Follow streaming output only while the list is already near the bottom.
    LaunchedEffect(view) {
        val lastIndex = entries.size + tailCount - 1
        if (lastIndex < 0) return@LaunchedEffect
        val layout = listState.layoutInfo
        val lastVisible = layout.visibleItemsInfo.lastOrNull()
        if (lastVisible != null && lastVisible.index == lastIndex) {
            val overflow = lastVisible.offset + lastVisible.size - layout.viewportEndOffset
            if (overflow > 0) {
                listState.scrollBy(overflow.toFloat())
            }
        } else {
            val nearBottom = lastVisible == null || lastVisible.index >= layout.totalItemsCount - 3
            if (nearBottom) {
                listState.scrollToItem(lastIndex)
            }
        }
    }

    val atBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()
            last == null || last.index >= info.totalItemsCount - 2
        }
    }

    Box(modifier = modifier) {
        CodexScrollbarBox(
            listState = listState,
            modifier = Modifier.fillMaxSize(),
            color = Color(0x4DFFFFFF),
            thumbWidth = 7.dp,
            minThumb = 36.dp,
        ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(entries, key = { it.key }) { entry ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem(
                            fadeInSpec = tween(220),
                            placementSpec = spring(
                                dampingRatio = 0.78f,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                            fadeOutSpec = tween(130),
                        ),
                ) {
                    when (entry) {
                        is ChatEntry.Item -> ChatItemView(entry.item, onReauthMcp, entry.turnStartedAtMs)
                        is ChatEntry.Plan -> PlanStepsCard(entry.steps)
                        is ChatEntry.TurnStatus -> TurnStatusRow(
                            entry = entry,
                            fallbackUsage = if (entry.turnId == lastTurnId) view.tokenUsage else null,
                        )

                        is ChatEntry.Warning -> WarningBanner(entry.message)
                        is ChatEntry.Error -> ErrorBanner(entry.message)
                    }
                }
            }
            if (showThinkingPlaceholder) {
                item(key = "active-thinking") {
                    ReasoningCard(
                        summary = emptyList(),
                        content = emptyList(),
                        streaming = true,
                        startedAtMs = placeholderStart,
                    )
                }
            }
            if (showIndicator) {
                item(key = "active-indicator") { WorkingIndicator() }
            }
        }
        }
        AnimatedVisibility(
            visible = !atBottom && entries.isNotEmpty(),
            enter = fadeIn(tween(150)) + scaleIn(
                initialScale = 0.7f,
                animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow),
            ),
            exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.7f, animationSpec = tween(120)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Box(
                modifier = Modifier
                    .padding(bottom = 8.dp)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF2B2B2B))
                    .bouncyClickable(pressedScale = 0.84f) {
                        scope.launch { listState.animateScrollToItem(entries.size + tailCount - 1) }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.session_scroll_to_bottom),
                    tint = CodexColors.TextPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun ChatItemView(
    item: ChatItem,
    onReauthMcp: ((String) -> Unit)? = null,
    turnStartedAtMs: Long? = null,
) {
    when (item) {
        is ChatItem.UserMessage -> UserMessageBubble(item.text, timestampMs = turnStartedAtMs)
        is ChatItem.AgentMessage -> MarkdownText(
            text = item.text,
            streaming = item.streaming,
            style = MaterialTheme.typography.bodyLarge,
        )

        is ChatItem.Reasoning -> ReasoningCard(
            summary = item.summary,
            content = item.content,
            streaming = item.streaming,
            startedAtMs = item.startedAtMs,
            durationMs = item.durationMs,
        )

        is ChatItem.Plan -> PlanTextCard(item.text)
        is ChatItem.CommandExecution -> CommandCard(item)
        is ChatItem.FileChange -> FileChangeCard(item)
        is ChatItem.McpToolCall -> McpToolCallCard(item, onReauth = onReauthMcp)
        is ChatItem.DynamicToolCall -> DynamicToolCallCard(item)
        is ChatItem.WebSearch -> WebSearchCard(item)
        is ChatItem.ImageGeneration -> ImageGenerationCard(item)
        is ChatItem.ImageView -> ImageViewCard(item)
        is ChatItem.ContextCompaction -> ContextCompactionCard(item)
        is ChatItem.ReviewMode -> ReviewModeCard(item)
        is ChatItem.CollabAgentCall -> CollabAgentCard(item)
        is ChatItem.Hidden -> Unit
        is ChatItem.Unknown -> UnknownItem(item.type)
    }
}

@Composable
private fun WorkingIndicator() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(
            modifier = Modifier.size(14.dp),
            strokeWidth = 2.dp,
            color = CodexColors.TextSecondary,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.session_turn_in_progress),
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = CodexColors.TextSecondary,
        )
    }
}

@Composable
private fun TurnStatusRow(entry: ChatEntry.TurnStatus, fallbackUsage: TokenUsage?) {
    var expanded by remember(entry.turnId) { mutableStateOf(false) }
    val usage = entry.tokenUsage ?: fallbackUsage
    val liveNow by produceState(System.currentTimeMillis(), entry.turnId, entry.status, entry.startedAtMs) {
        if (entry.status == "inProgress" && entry.startedAtMs != null) {
            while (true) {
                value = System.currentTimeMillis()
                delay(250L)
            }
        }
    }
    val label = when (entry.status) {
        "completed" -> stringResource(R.string.session_turn_completed)
        "interrupted" -> stringResource(R.string.session_turn_interrupted)
        "failed" -> stringResource(R.string.session_turn_failed)
        "inProgress" -> stringResource(R.string.session_turn_in_progress)
        else -> entry.status
    }
    val color = if (entry.status == "failed") CodexColors.Danger else CodexColors.TextSecondary
    val timeLabel = entry.startedAtMs?.let { formatTurnTimestamp(it) }
    val elapsedLabel = when {
        entry.status == "inProgress" && entry.startedAtMs != null ->
            formatElapsedClock((liveNow - entry.startedAtMs).coerceAtLeast(0L))

        entry.status == "inProgress" -> null
        entry.durationMs != null -> formatCompactDuration(entry.durationMs)
        else -> null
    }
    val tokensLabel = usage?.let { u ->
        val breakdown = u.toBreakdown()
        breakdown.cacheHitRatePercent?.let { rate ->
            stringResource(R.string.session_turn_tokens_cache, UsageFormat.tokenCount(breakdown.billedTokens), rate)
        } ?: stringResource(R.string.session_turn_tokens, UsageFormat.tokenCount(breakdown.billedTokens))
    }
    val meta = listOfNotNull(timeLabel, elapsedLabel, tokensLabel).joinToString(" · ")
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMediumLow),
        label = "turnStatusArrow",
    )
    Column {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .bouncyClickable(pressedScale = 0.97f) { expanded = !expanded }
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (entry.status == "inProgress") {
                CircularProgressIndicator(
                    modifier = Modifier.size(13.dp),
                    strokeWidth = 1.5.dp,
                    color = CodexColors.TextSecondary,
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = label,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = color,
            )
            Spacer(Modifier.width(2.dp))
            Icon(
                imageVector = Icons.Default.KeyboardArrowRight,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(18.dp).rotate(arrowRotation),
            )
        }
        if (meta.isNotEmpty()) {
            Text(
                text = meta,
                fontSize = 12.sp,
                color = CodexColors.TextSecondary,
                modifier = Modifier.padding(start = 4.dp, top = 1.dp),
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(180)),
            exit = shrinkVertically(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)) + fadeOut(tween(120)),
        ) {
            Column(
                modifier = Modifier.padding(start = 4.dp, top = 2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                entry.durationMs?.let { duration ->
                    Text(
                        text = formatDuration(duration),
                        fontSize = 13.sp,
                        color = CodexColors.TextSecondary,
                    )
                }
                usage?.let { u ->
                    val b = u.toBreakdown()
                    Text(
                        text = "${stringResource(R.string.usage_fresh_input)} ${UsageFormat.tokenCount(b.freshInputTokens)} · " +
                            "${stringResource(R.string.usage_cache_read)} ${UsageFormat.tokenCount(b.cacheReadTokens)}" +
                            (b.cacheHitRatePercent?.let { " ($it%)" } ?: "") +
                            (if (b.cacheWriteTokens > 0L) " · ${stringResource(R.string.usage_cache_write)} ${UsageFormat.tokenCount(b.cacheWriteTokens)}" else ""),
                        fontSize = 13.sp,
                        color = CodexColors.TextSecondary,
                    )
                    Text(
                        text = "${stringResource(R.string.usage_output_detail)} ${UsageFormat.tokenCount(b.outputTokens)} · " +
                            "${stringResource(R.string.usage_reasoning)} ${UsageFormat.tokenCount(b.reasoningOutputTokens)} · " +
                            "${stringResource(R.string.usage_consumed)} ${UsageFormat.tokenCount(b.billedTokens)}",
                        fontSize = 13.sp,
                        color = CodexColors.TextSecondary,
                    )
                }
            }
        }
        entry.error?.let { error ->
            Spacer(Modifier.height(4.dp))
            ErrorBanner(error)
        }
    }
}

internal fun effortLabel(effort: String): String = when (effort.lowercase()) {
    "none" -> L10n.t("关闭", "關閉", "Off")
    "minimal" -> L10n.t("极低", "極低", "Minimal")
    "low" -> L10n.t("低", "低", "Low")
    "medium" -> L10n.t("中", "中", "Medium")
    "high" -> L10n.t("高", "高", "High")
    "xhigh" -> L10n.t("超高", "超高", "Extra high")
    "max" -> L10n.t("最高", "最高", "Max")
    else -> effort
}
