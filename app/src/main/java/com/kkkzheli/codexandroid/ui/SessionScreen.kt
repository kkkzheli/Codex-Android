package com.kkkzheli.codexandroid.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kkkzheli.codexandroid.R
import com.kkkzheli.codexandroid.app.AppUiState
import com.kkkzheli.codexandroid.protocol.ChatItem
import com.kkkzheli.codexandroid.protocol.PlanStep
import com.kkkzheli.codexandroid.protocol.RunMode
import com.kkkzheli.codexandroid.protocol.ThreadView
import com.kkkzheli.codexandroid.ui.components.CommandCard
import com.kkkzheli.codexandroid.ui.components.ErrorBanner
import com.kkkzheli.codexandroid.ui.components.FileChangeCard
import com.kkkzheli.codexandroid.ui.components.PlanStepsCard
import com.kkkzheli.codexandroid.ui.components.PlanTextCard
import com.kkkzheli.codexandroid.ui.components.ReasoningCard
import com.kkkzheli.codexandroid.ui.components.UnknownItem
import com.kkkzheli.codexandroid.ui.components.UserMessageBubble
import com.kkkzheli.codexandroid.ui.components.WarningBanner
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

private sealed interface ChatEntry {
    val key: String

    data class Item(
        override val key: String,
        val item: ChatItem,
    ) : ChatEntry

    data class Plan(
        override val key: String,
        val steps: List<PlanStep>,
    ) : ChatEntry

    data class Footer(
        override val key: String,
        val status: String,
        val error: String?,
        val durationMs: Long?,
    ) : ChatEntry

    data class Warning(
        override val key: String,
        val message: String,
    ) : ChatEntry

    data class Error(
        override val key: String,
        val message: String,
    ) : ChatEntry
}

private fun buildChatEntries(view: ThreadView): List<ChatEntry> {
    val entries = mutableListOf<ChatEntry>()
    view.turns.forEach { turn ->
        turn.items.forEach { item ->
            entries += ChatEntry.Item(key = "i:${turn.id}:${item.id}", item = item)
        }
        if (turn.plan.isNotEmpty()) {
            entries += ChatEntry.Plan(key = "p:${turn.id}", steps = turn.plan)
        }
        if (turn.status != "inProgress") {
            entries += ChatEntry.Footer(
                key = "f:${turn.id}",
                status = turn.status,
                error = turn.error,
                durationMs = turn.durationMs,
            )
        }
    }
    view.warnings.forEachIndexed { index, message ->
        entries += ChatEntry.Warning(key = "w:$index:$message", message = message)
    }
    view.lastError?.let { message ->
        entries += ChatEntry.Error(key = "e:$message", message = message)
    }
    return entries
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionScreen(
    state: AppUiState,
    onBack: () -> Unit,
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
    onApprove: (JsonElement, JsonObject) -> Unit,
    onReject: (JsonElement, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showModelPicker by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var scrollTick by remember { mutableStateOf(0) }

    val view = state.threadView
    val sessionThreadId = (state.screen as? Screen.Session)?.threadId
    val activeThreadId = view?.threadId ?: sessionThreadId
    val summary = state.threads.firstOrNull { it.id == activeThreadId }
    val title = when {
        summary != null -> threadTitle(summary)
        activeThreadId == null -> stringResource(R.string.session_title_new)
        else -> stringResource(R.string.session_title)
    }
    val loadFailed = view == null && state.threadError != null && !state.threadLoading
    val loading = view == null && !loadFailed && (state.threadLoading || activeThreadId != null)
    val inputEnabled = state.engineReady && when {
        view != null -> true
        activeThreadId == null -> true
        else -> false
    }
    val selectedModelLabel = state.models
        .firstOrNull { it.model == state.selectedModel || it.id == state.selectedModel }
        ?.displayName ?: state.selectedModel ?: stringResource(R.string.session_model_default)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.session_back),
                        )
                    }
                },
                actions = {
                    TextButton(onClick = { showModelPicker = true }) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = selectedModelLabel,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            state.selectedEffort?.let { effort ->
                                Text(
                                    text = effortLabel(effort),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = stringResource(R.string.threads_more_actions),
                            )
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.threads_rename)) },
                                enabled = activeThreadId != null,
                                onClick = {
                                    menuOpen = false
                                    showRename = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.threads_archive)) },
                                enabled = activeThreadId != null,
                                onClick = {
                                    menuOpen = false
                                    onArchive()
                                },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            ChatInputBar(
                input = state.input,
                sending = state.sending,
                activeTurn = view?.activeTurnId != null,
                enabled = inputEnabled,
                runMode = state.runMode,
                onInputChange = onInputChange,
                onSend = {
                    scrollTick++
                    onSend()
                },
                onStop = onStop,
                onSteer = {
                    scrollTick++
                    onSteer()
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            EngineFailedBanner(state = state, onRestartEngine = onRestartEngine)
            when {
                loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                loadFailed -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.session_load_error_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = state.threadError.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = onRetry) {
                            Text(stringResource(R.string.session_retry))
                        }
                    }
                }

                view == null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.session_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.session_empty_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                else -> {
                    state.threadError?.let { error ->
                        NoticeBar(message = error, onDismiss = onDismissError)
                    }
                    SessionChatList(view = view, scrollTick = scrollTick, modifier = Modifier.fillMaxSize())
                }
            }
        }
    }

    state.pendingApprovals.firstOrNull()?.let { pending ->
        ApprovalSheet(pending = pending, threadView = state.threadView, onApprove = onApprove, onReject = onReject)
    }

    if (showModelPicker) {
        ModelPickerSheet(
            state = state,
            onDismiss = { showModelPicker = false },
            onSelectModel = onSelectModel,
            onSelectEffort = onSelectEffort,
            onSelectRunMode = onSelectRunMode,
        )
    }

    if (showRename) {
        var name by remember { mutableStateOf(summary?.name ?: "") }
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text(stringResource(R.string.session_rename_title)) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.session_rename_label)) },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = name.trim()
                        if (trimmed.isNotEmpty()) {
                            showRename = false
                            onRename(trimmed)
                        }
                    },
                ) {
                    Text(stringResource(R.string.session_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRename = false }) {
                    Text(stringResource(R.string.session_cancel))
                }
            },
        )
    }
}

@Composable
private fun EngineFailedBanner(state: AppUiState, onRestartEngine: () -> Unit) {
    if (!state.engineState.startsWith("失败")) return
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = state.engineState,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRestartEngine) {
                Text(stringResource(R.string.session_restart_engine))
            }
        }
    }
}

@Composable
private fun NoticeBar(message: String, onDismiss: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.session_dismiss_error),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SessionChatList(view: ThreadView, scrollTick: Int, modifier: Modifier = Modifier) {
    val entries = remember(view.turns, view.activeTurnId, view.warnings, view.lastError) { buildChatEntries(view) }
    val listState = rememberLazyListState()

    // Opening a thread lands on the latest message; sending starts at the bottom.
    LaunchedEffect(view.threadId, scrollTick) {
        val target = entries.lastIndex
        if (target >= 0) listState.scrollToItem(target)
    }

    // Follow streaming output only while the list is already near the bottom.
    LaunchedEffect(view) {
        if (entries.isEmpty()) return@LaunchedEffect
        val layout = listState.layoutInfo
        val lastVisible = layout.visibleItemsInfo.lastOrNull()
        val lastIndex = entries.lastIndex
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

    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(entries, key = { it.key }) { entry ->
            when (entry) {
                is ChatEntry.Item -> ChatItemView(entry.item)
                is ChatEntry.Plan -> PlanStepsCard(entry.steps)
                is ChatEntry.Footer -> TurnFooter(entry)
                is ChatEntry.Warning -> WarningBanner(entry.message)
                is ChatEntry.Error -> ErrorBanner(entry.message)
            }
        }
        if (view.activeTurnId != null) {
            item(key = "active-indicator") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.session_working),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        view.tokenUsage?.let { usage ->
            item(key = "usage") {
                Text(
                    text = stringResource(
                        R.string.session_usage,
                        usage.inputTokens,
                        usage.outputTokens,
                        usage.totalTokens,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ChatItemView(item: ChatItem) {
    when (item) {
        is ChatItem.UserMessage -> UserMessageBubble(item.text)
        is ChatItem.AgentMessage -> MarkdownText(text = item.text, streaming = item.streaming)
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
private fun TurnFooter(entry: ChatEntry.Footer) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HorizontalDivider(
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            Spacer(Modifier.width(8.dp))
            val label = when (entry.status) {
                "completed" -> stringResource(R.string.session_turn_completed)
                "interrupted" -> stringResource(R.string.session_turn_interrupted)
                "failed" -> stringResource(R.string.session_turn_failed)
                else -> entry.status
            }
            val parts = buildList {
                add(label)
                entry.durationMs?.let { add(formatDuration(it)) }
            }
            Text(
                text = parts.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = if (entry.status == "failed") {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
        entry.error?.let { error -> ErrorBanner(error) }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ModelPickerSheet(
    state: AppUiState,
    onDismiss: () -> Unit,
    onSelectModel: (String) -> Unit,
    onSelectEffort: (String) -> Unit,
    onSelectRunMode: (RunMode) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.session_model_title),
                style = MaterialTheme.typography.titleMedium,
            )
            if (state.models.isEmpty()) {
                Text(
                    text = stringResource(R.string.session_model_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            state.models.forEach { model ->
                val selected = model.model == state.selectedModel || model.id == state.selectedModel
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectModel(model.model) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = selected, onClick = { onSelectModel(model.model) })
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = model.displayName,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (model.isDefault) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.session_model_default_tag),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (model.model.isNotBlank()) {
                            Text(
                                text = model.model,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            val current = state.models.firstOrNull { it.model == state.selectedModel || it.id == state.selectedModel }
            val efforts = current?.supportedReasoningEfforts.orEmpty()
            if (efforts.isNotEmpty()) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 10.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                Text(
                    text = stringResource(R.string.session_effort_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    efforts.forEach { effort ->
                        FilterChip(
                            selected = effort == state.selectedEffort,
                            onClick = { onSelectEffort(effort) },
                            label = { Text(effortLabel(effort)) },
                        )
                    }
                }
            }
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 10.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            Text(
                text = stringResource(R.string.run_mode_title),
                style = MaterialTheme.typography.titleMedium,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(top = 4.dp),
            ) {
                RunMode.entries.forEach { mode ->
                    FilterChip(
                        selected = state.runMode == mode,
                        onClick = { onSelectRunMode(mode) },
                        label = { Text(runModeLabel(mode)) },
                    )
                }
            }
            Text(
                text = runModeDescription(state.runMode),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun runModeLabel(mode: RunMode): String = stringResource(
    when (mode) {
        RunMode.MANUAL -> R.string.run_mode_manual
        RunMode.AUTO -> R.string.run_mode_auto
        RunMode.FULL_ACCESS -> R.string.run_mode_full
    },
)

@Composable
private fun runModeDescription(mode: RunMode): String = stringResource(
    when (mode) {
        RunMode.MANUAL -> R.string.run_mode_manual_desc
        RunMode.AUTO -> R.string.run_mode_auto_desc
        RunMode.FULL_ACCESS -> R.string.run_mode_full_desc
    },
)

internal fun effortLabel(effort: String): String = when (effort.lowercase()) {
    "minimal" -> "极低"
    "low" -> "低"
    "medium" -> "中"
    "high" -> "高"
    "xhigh" -> "超高"
    "max" -> "最高"
    else -> effort
}
