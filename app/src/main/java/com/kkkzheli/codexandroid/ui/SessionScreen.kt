package com.kkkzheli.codexandroid.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.kkkzheli.codexandroid.ui.components.UnknownItem
import com.kkkzheli.codexandroid.ui.components.UserMessageBubble
import com.kkkzheli.codexandroid.ui.components.WarningBanner
import com.kkkzheli.codexandroid.ui.theme.CodexColors
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

private enum class ComposerPopup { None, Access, Model, Add }

private enum class InfoDialog { Computer, Project }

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
    onSelectRunMode: (RunMode) -> Unit,
    onRename: (String) -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    onApprove: (JsonElement, JsonObject) -> Unit,
    onReject: (JsonElement, String) -> Unit,
    workTab: Boolean = false,
    placeholderOverride: String? = null,
    onSelectTab: ((ChatGptTab) -> Unit)? = null,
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
    var scrollTick by remember { mutableStateOf(0) }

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
    val selectedModelInfo = state.models.firstOrNull { it.model == state.selectedModel || it.id == state.selectedModel }
    val modelLabel = selectedModelInfo?.let { desktopModelName(it.displayName) }
        ?: stringResource(R.string.composer_model_custom)
    val effortText = state.selectedEffort?.let { effortLabel(it) }
    val modelEffortLabel = listOfNotNull(modelLabel, effortText).joinToString(" ")
    val placeholder = when {
        workTab -> workPlaceholder()
        placeholderOverride != null -> placeholderOverride
        hasThread -> stringResource(R.string.composer_placeholder_thread)
        else -> stringResource(R.string.composer_placeholder_new)
    }
    val running = view?.activeTurnId != null

    Box(modifier = modifier.fillMaxSize().background(CodexColors.Main)) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (workTab) {
                ChatGptTopBar(
                    compact = compact,
                    selected = ChatGptTab.WORK,
                    onSelectTab = { tab -> onSelectTab?.invoke(tab) },
                    onOpenDrawer = onOpenDrawer,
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

                    else -> Column(modifier = Modifier.fillMaxSize()) {
                        state.threadError?.let { error ->
                            NoticeBar(message = error, onDismiss = onDismissError)
                        }
                        SessionChatList(
                            view = view,
                            scrollTick = scrollTick,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            Box(modifier = Modifier.fillMaxWidth()) {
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
                    onInputChange = onInputChange,
                    onSend = {
                        scrollTick++
                        composerPopup = ComposerPopup.None
                        onSend()
                    },
                    onStop = onStop,
                    onSteer = {
                        scrollTick++
                        composerPopup = ComposerPopup.None
                        onSteer()
                    },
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
                    onMicClick = { toast(context, context.getString(R.string.composer_mic)) },
                )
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
                        )
                    }

                    ComposerPopup.Add -> Popup(
                        popupPositionProvider = AboveAnchorPositionProvider(horizontalMarginPx = marginPx, gapPx = gapPx),
                        onDismissRequest = { composerPopup = ComposerPopup.None },
                        properties = PopupProperties(focusable = true),
                    ) {
                        if (workTab) {
                            WorkAddMenuPopup(
                                onItemClick = { label ->
                                    composerPopup = ComposerPopup.None
                                    toast(context, context.getString(R.string.coming_soon, label))
                                },
                            )
                        } else {
                            AddMenuPopup(
                                onItemClick = { label ->
                                    composerPopup = ComposerPopup.None
                                    toast(context, context.getString(R.string.coming_soon, label))
                                },
                            )
                        }
                    }

                    ComposerPopup.None -> Unit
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
internal fun SidebarToggleButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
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
                    .clickable(onClick = onToggleMenu)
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
                .clickable(onClick = onToggleMenu),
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
    if (!state.engineState.startsWith("失败")) return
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
private fun SessionChatList(view: ThreadView, scrollTick: Int, modifier: Modifier = Modifier) {
    val entries = remember(view.turns, view.activeTurnId, view.warnings, view.lastError) { buildChatEntries(view) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val lastTurnId = view.turns.lastOrNull()?.id
    val hasInProgressStatus = entries.any { it is ChatEntry.TurnStatus && it.status == "inProgress" }
    val showIndicator = view.activeTurnId != null && !hasInProgressStatus
    val tailCount = if (showIndicator) 1 else 0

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
                when (entry) {
                    is ChatEntry.Item -> ChatItemView(entry.item)
                    is ChatEntry.Plan -> PlanStepsCard(entry.steps)
                    is ChatEntry.TurnStatus -> TurnStatusRow(
                        entry = entry,
                        usage = if (entry.turnId == lastTurnId) view.tokenUsage else null,
                    )

                    is ChatEntry.Warning -> WarningBanner(entry.message)
                    is ChatEntry.Error -> ErrorBanner(entry.message)
                }
            }
            if (showIndicator) {
                item(key = "active-indicator") { WorkingIndicator() }
            }
        }
        }
        if (!atBottom && entries.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF2B2B2B))
                    .clickable {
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
private fun ChatItemView(item: ChatItem) {
    when (item) {
        is ChatItem.UserMessage -> UserMessageBubble(item.text)
        is ChatItem.AgentMessage -> MarkdownText(
            text = item.text,
            streaming = item.streaming,
            style = MaterialTheme.typography.bodyLarge,
        )

        is ChatItem.Reasoning -> ReasoningCard(
            summary = item.summary,
            content = item.content,
            streaming = item.streaming,
        )

        is ChatItem.Plan -> PlanTextCard(item.text)
        is ChatItem.CommandExecution -> CommandCard(item)
        is ChatItem.FileChange -> FileChangeCard(item)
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
private fun TurnStatusRow(entry: ChatEntry.TurnStatus, usage: TokenUsage?) {
    var expanded by remember(entry.turnId) { mutableStateOf(false) }
    val label = when (entry.status) {
        "completed" -> stringResource(R.string.session_turn_completed)
        "interrupted" -> stringResource(R.string.session_turn_interrupted)
        "failed" -> stringResource(R.string.session_turn_failed)
        "inProgress" -> stringResource(R.string.session_turn_in_progress)
        else -> entry.status
    }
    val color = if (entry.status == "failed") CodexColors.Danger else CodexColors.TextSecondary
    Column {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { expanded = !expanded }
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (entry.status == "inProgress") {
                CircularProgressIndicator(
                    modifier = Modifier.size(13.dp),
                    strokeWidth = 1.5.dp,
                    color = CodexColors.TextSecondary,
                )
            } else {
                Text(
                    text = label,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = color,
                )
            }
            if (entry.status == "inProgress") {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = label,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = color,
                )
            }
            Spacer(Modifier.width(2.dp))
            Icon(
                imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowRight,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(18.dp),
            )
        }
        if (expanded) {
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
                    Text(
                        text = stringResource(R.string.session_usage_detail, u.inputTokens, u.outputTokens, u.totalTokens),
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
    "minimal" -> "极低"
    "low" -> "低"
    "medium" -> "中"
    "high" -> "高"
    "xhigh" -> "超高"
    "max" -> "最高"
    else -> effort
}
