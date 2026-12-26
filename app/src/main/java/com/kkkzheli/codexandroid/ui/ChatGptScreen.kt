// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import com.kkkzheli.codexandroid.app.L10n
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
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
import com.kkkzheli.codexandroid.chatgpt.ChatGptMessage
import com.kkkzheli.codexandroid.chatgpt.ChatGptModelOption
import com.kkkzheli.codexandroid.ui.components.ErrorBanner
import com.kkkzheli.codexandroid.ui.components.ShimmerText
import com.kkkzheli.codexandroid.ui.components.UserMessageBubble
import com.kkkzheli.codexandroid.ui.theme.CodexColors
import java.util.Locale

private val SegmentedTrack = Color(0xFF272727)
private val SegmentedSelected = Color(0xFF2D2D2D)
private val VoiceBlue = Color(0xFF2C67C5)
private val ModelLabelColor = Color(0xFFE3E3E3)

/** Desktop ChatGPT-mode segmented control: 聊天 | 工作. */
@Composable
fun ChatGptTabs(
    selected: ChatGptTab,
    onSelect: (ChatGptTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = SegmentedTrack,
        shape = RoundedCornerShape(percent = 50),
        modifier = modifier,
    ) {
        Row(modifier = Modifier.padding(2.dp)) {
            ChatGptTabItem(stringResource(R.string.chatgpt_tab_chat), selected == ChatGptTab.CHAT, Modifier.width(96.dp)) {
                onSelect(ChatGptTab.CHAT)
            }
            ChatGptTabItem(stringResource(R.string.chatgpt_tab_work), selected == ChatGptTab.WORK, Modifier.width(96.dp)) {
                onSelect(ChatGptTab.WORK)
            }
        }
    }
}

@Composable
private fun ChatGptTabItem(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(if (selected) SegmentedSelected else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) CodexColors.TextPrimary else Color(0xFFCFCFCF),
        )
    }
}

/**
 * Top bar of the ChatGPT mode: drawer toggle (compact) + centered 聊天|工作 tabs (or the
 * conversation title + chevron once a chat is open, as on desktop) + desktop icons.
 */
@Composable
fun ChatGptTopBar(
    compact: Boolean,
    selected: ChatGptTab,
    onSelectTab: (ChatGptTab) -> Unit,
    onOpenDrawer: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    incognito: Boolean = false,
    onTitleMenu: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    onInfo: (() -> Unit)? = null,
    onToggleIncognito: (() -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .padding(horizontal = 8.dp),
    ) {
        if (compact) {
            Box(modifier = Modifier.align(Alignment.CenterStart)) {
                SidebarToggleButton(onOpenDrawer)
            }
        }
        if (title != null) {
            Row(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 56.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .then(
                        if (onTitleMenu != null) Modifier.clickable(onClick = onTitleMenu) else Modifier,
                    )
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (incognito) title else chatGptConversationTitle(title),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CodexColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (onTitleMenu != null) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = CodexColors.TextPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!incognito && onShare != null) {
                    TopBarIcon(Icons.Outlined.Share, stringResource(R.string.chatgpt_menu_share), onShare)
                }
                if (onInfo != null) {
                    TopBarIcon(Icons.Outlined.PictureInPictureAlt, stringResource(R.string.chatgpt_panel), onInfo)
                }
                if (onToggleIncognito != null) {
                    TopBarIcon(
                        Icons.Outlined.VisibilityOff,
                        stringResource(R.string.chatgpt_temp_chat),
                        onToggleIncognito,
                        tint = if (incognito) VoiceBlue else CodexColors.TextPrimary,
                    )
                }
            }
        } else {
            ChatGptTabs(
                selected = selected,
                onSelect = onSelectTab,
                modifier = Modifier.align(Alignment.Center),
            )
            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onInfo != null) {
                    TopBarIcon(Icons.Outlined.PictureInPictureAlt, stringResource(R.string.chatgpt_panel), onInfo)
                }
                if (onToggleIncognito != null) {
                    TopBarIcon(
                        Icons.Outlined.VisibilityOff,
                        stringResource(R.string.chatgpt_temp_chat),
                        onToggleIncognito,
                        tint = if (incognito) VoiceBlue else CodexColors.TextPrimary,
                    )
                }
            }
        }
    }
}

@Composable
private fun TopBarIcon(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tint: Color = CodexColors.TextPrimary,
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(19.dp),
        )
    }
}

/**
 * ChatGPT mode · 聊天 tab: desktop "随时可以开始。" empty state, conversation bubbles and the
 * pill composer with +, 询问 ChatGPT, model picker, mic and the blue voice/send button.
 */
@Composable
fun ChatGptScreen(
    state: AppUiState,
    compact: Boolean,
    onOpenDrawer: () -> Unit,
    onSelectTab: (ChatGptTab) -> Unit,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onSelectModel: (String) -> Unit,
    onNewChat: () -> Unit = {},
    onRename: (String) -> Unit = {},
    onDelete: () -> Unit = {},
    onToggleIncognito: () -> Unit = {},
    onConfirmIncognito: () -> Unit = {},
    onDismissIncognitoIntro: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val incognito = state.chatGptIncognito
    val hasConversation = state.chatGptSelectedId != null
    val empty = !incognito && !hasConversation && state.chatGptMessages.isEmpty() && !state.chatGptSending
    val listTitle = state.chatGptTitle
        ?: state.chatGptConversations.firstOrNull { it.id == state.chatGptSelectedId }?.title
    val topTitle: String? = when {
        incognito -> stringResource(R.string.chatgpt_temp_chat)
        hasConversation -> listTitle ?: ""
        else -> null
    }
    var titleMenuOpen by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    var showWorkPanelInfo by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<Int?>(null) }

    val shareConversation = {
        val title = listTitle?.takeIf { it.isNotBlank() } ?: chatGptConversationTitle(listTitle.orEmpty())
        val answer = state.chatGptMessages.lastOrNull { it.role == "assistant" }?.text.orEmpty()
        val body = listOf(title, answer).filter { it.isNotBlank() }.joinToString("\n\n")
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, body.ifBlank { title })
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, context.getString(R.string.chatgpt_share_title)))
        }
        Unit
    }

    val latestInput by rememberUpdatedState(state.chatGptInput)
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val result = runCatching {
                val name = displayNameOf(context, uri) ?: "file"
                val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                    val buffer = ByteArray(256 * 1024)
                    var total = 0
                    while (total < buffer.size) {
                        val read = stream.read(buffer, total, buffer.size - total)
                        if (read <= 0) break
                        total += read
                    }
                    buffer.copyOf(total)
                } ?: ByteArray(0)
                if (bytes.any { it == 0.toByte() }) throw IllegalStateException("binary")
                name to bytes.toString(Charsets.UTF_8)
            }
            result
                .onSuccess { (name, text) ->
                    val base = latestInput
                    onInputChange(base + (if (base.isBlank()) "" else "\n\n") + "[" + L10n.t("文件", "檔案", "File") + ": $name]\n```\n$text\n```\n")
                    Toast.makeText(context, context.getString(R.string.attach_added, name), Toast.LENGTH_SHORT).show()
                }
                .onFailure {
                    Toast.makeText(context, context.getString(R.string.attach_failed, it.message ?: L10n.t("无法读取文件", "無法讀取檔案", "Could not read file")), Toast.LENGTH_SHORT).show()
                }
        }
    }

    var pendingSpeechBase by remember { mutableStateOf("") }
    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) onInputChange(pendingSpeechBase + spoken)
        }
    }
    val startSpeech = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
        }
        pendingSpeechBase = latestInput.takeIf { it.isNotBlank() }?.let { "$it " } ?: ""
        runCatching { speechLauncher.launch(intent) }.onFailure {
            Toast.makeText(context, context.getString(R.string.speech_unavailable), Toast.LENGTH_SHORT).show()
        }
        Unit
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(CodexColors.Main),
    ) {
        ChatGptTopBar(
            compact = compact,
            selected = state.chatGptTab,
            onSelectTab = onSelectTab,
            onOpenDrawer = onOpenDrawer,
            title = topTitle,
            incognito = incognito,
            onTitleMenu = if (hasConversation && !incognito) ({ titleMenuOpen = true }) else null,
            onShare = if (hasConversation && !incognito) ({ shareConversation() }) else null,
            onInfo = {
                if (hasConversation && !incognito) showInfo = true else showWorkPanelInfo = true
            },
            onToggleIncognito = onToggleIncognito,
        )
        if (hasConversation && !incognito) {
            Box(modifier = Modifier.align(Alignment.CenterHorizontally)) {
                // Menu anchored just below the top-bar title chevron.
                DropdownMenu(
                    expanded = titleMenuOpen,
                    onDismissRequest = { titleMenuOpen = false },
                    containerColor = CodexColors.Menu,
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.chatgpt_menu_rename), color = CodexColors.TextPrimary) },
                        leadingIcon = { Icon(Icons.Outlined.Edit, null, tint = CodexColors.TextPrimary) },
                        onClick = {
                            titleMenuOpen = false
                            showRename = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.chatgpt_menu_share), color = CodexColors.TextPrimary) },
                        leadingIcon = { Icon(Icons.Outlined.Share, null, tint = CodexColors.TextPrimary) },
                        onClick = {
                            titleMenuOpen = false
                            shareConversation()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.chatgpt_menu_delete), color = CodexColors.Danger) },
                        leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = CodexColors.Danger) },
                        onClick = {
                            titleMenuOpen = false
                            showDelete = true
                        },
                    )
                }
            }
        }
        if (empty) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = chatGptEmptyTitle(),
                    fontSize = 28.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CodexColors.TextPrimary,
                )
                Spacer(Modifier.height(26.dp))
                ChatGptComposer(
                    state = state,
                    onInputChange = onInputChange,
                    onSend = onSend,
                    onStop = onStop,
                    onSelectModel = onSelectModel,
                    onAddFiles = { filePicker.launch(arrayOf("*/*")) },
                    onStartSpeech = startSpeech,
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                )
                if (incognito) ChatGptTempFootnote(modifier = Modifier.padding(top = 10.dp, start = 24.dp, end = 24.dp))
                Spacer(Modifier.height(8.dp))
            }
        } else {
            if (incognito && state.chatGptMessages.isEmpty() && !state.chatGptSending) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(R.string.chatgpt_temp_chat),
                        fontSize = 26.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CodexColors.TextPrimary,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.chatgpt_temp_subtitle),
                        fontSize = 13.sp,
                        color = CodexColors.TextSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    state.chatGptLoading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 2.5.dp,
                            color = CodexColors.Accent,
                        )
                    }

                    else -> ChatGptChatList(
                        state = state,
                        onShare = shareConversation,
                        onFeedback = { feedback = it },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            state.chatGptError?.let { error ->
                ErrorBanner(
                    message = error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            ChatGptComposer(
                state = state,
                onInputChange = onInputChange,
                onSend = onSend,
                onStop = onStop,
                onSelectModel = onSelectModel,
                onAddFiles = { filePicker.launch(arrayOf("*/*")) },
                onStartSpeech = startSpeech,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp)
                    .padding(top = 6.dp, bottom = if (incognito) 4.dp else 10.dp),
            )
            if (incognito) {
                ChatGptTempFootnote(modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp))
            }
        }
    }

    if (state.chatGptShowIncognitoIntro) {
        ChatGptIncognitoIntroDialog(onContinue = onConfirmIncognito, onDismiss = onDismissIncognitoIntro)
    }
    if (showRename && hasConversation) {
        RenameThreadDialog(
            initial = listTitle ?: "",
            onDismiss = { showRename = false },
            onConfirm = { name ->
                showRename = false
                onRename(name)
            },
        )
    }
    if (showDelete && hasConversation) {
        DeleteThreadDialog(
            onDismiss = { showDelete = false },
            onConfirm = {
                showDelete = false
                onDelete()
            },
            title = stringResource(R.string.chatgpt_delete_title),
            message = stringResource(R.string.chatgpt_delete_message),
        )
    }
    if (showInfo && hasConversation) {
        val modelLabel = state.chatGptModels.firstOrNull { it.slug == state.chatGptModel }?.label
            ?: chatGptModelLabel(state.chatGptModel)
        AlertDialog(
            onDismissRequest = { showInfo = false },
            containerColor = CodexColors.Menu,
            titleContentColor = CodexColors.TextPrimary,
            textContentColor = CodexColors.TextSecondary,
            title = { Text(stringResource(R.string.chatgpt_info_title), fontWeight = FontWeight.SemiBold) },
            text = {
                Column {
                    Text(
                        text = chatGptConversationTitle(listTitle.orEmpty()),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = CodexColors.TextPrimary,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.chatgpt_info_messages, state.chatGptMessages.size), fontSize = 14.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.chatgpt_info_model, modelLabel), fontSize = 14.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { showInfo = false }) {
                    Text(stringResource(R.string.common_close), color = CodexColors.AccentSoft)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showInfo = false
                        showRename = true
                    },
                ) {
                    Text(stringResource(R.string.chatgpt_menu_rename), color = CodexColors.TextSecondary)
                }
            },
        )
    }
    if (showWorkPanelInfo) {
        AlertDialog(
            onDismissRequest = { showWorkPanelInfo = false },
            containerColor = CodexColors.Menu,
            titleContentColor = CodexColors.TextPrimary,
            textContentColor = CodexColors.TextSecondary,
            title = { Text(stringResource(R.string.chatgpt_panel), fontWeight = FontWeight.SemiBold) },
            text = { Text(stringResource(R.string.chatgpt_panel_unavailable)) },
            confirmButton = {
                TextButton(onClick = { showWorkPanelInfo = false }) {
                    Text(stringResource(R.string.common_close), color = CodexColors.AccentSoft)
                }
            },
        )
    }
    feedback?.let { res ->
        LaunchedEffect(res) {
            Toast.makeText(context, context.getString(res), Toast.LENGTH_SHORT).show()
            feedback = null
        }
    }
}

private fun displayNameOf(context: Context, uri: Uri): String? {
    var name: String? = null
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) name = cursor.getString(index)
            }
        }
    }
    return name ?: uri.lastPathSegment?.substringAfterLast('/')
}

@Composable
private fun ChatGptTempFootnote(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.chatgpt_temp_footnote),
        fontSize = 11.sp,
        color = CodexColors.TextMuted,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun ChatGptIncognitoIntroDialog(onContinue: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CodexColors.Menu,
        titleContentColor = CodexColors.TextPrimary,
        textContentColor = CodexColors.TextSecondary,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(CodexColors.Accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.VisibilityOff,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.chatgpt_temp_chat), fontWeight = FontWeight.SemiBold)
            }
        },
        text = {
            Column {
                Text(stringResource(R.string.chatgpt_temp_intro_body), fontSize = 14.sp, lineHeight = 20.sp)
                Spacer(Modifier.height(14.dp))
                Surface(
                    color = Color(0xFFECECEC),
                    shape = RoundedCornerShape(percent = 50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(percent = 50))
                        .clickable(onClick = onContinue),
                ) {
                    Box(modifier = Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = stringResource(R.string.chatgpt_temp_continue),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF0D0D0D),
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.chatgpt_temp_footnote),
                    fontSize = 11.sp,
                    color = CodexColors.TextMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {},
    )
}

private val IMAGE_REQUEST_REGEX = Regex(
    "(创建|生成|画一|绘制|画个|画张|create|generate|draw|design|make).{0,24}" +
        "(图片|图像|照片|插画|海报|标志|头像|image|picture|photo|illustration|poster|logo)",
    RegexOption.IGNORE_CASE,
)

internal fun looksLikeImageRequest(text: String): Boolean {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return false
    if (trimmed.contains("创建一张图片") || trimmed.contains("创建图片") || trimmed.contains("生成图片")) return true
    return IMAGE_REQUEST_REGEX.containsMatchIn(trimmed)
}

@Composable
private fun ImageGeneratingPlaceholder(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "imagegen")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(animation = tween(durationMillis = 1400, easing = LinearEasing)),
        label = "imagegen-progress",
    )
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(190.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF1E1E1E)),
    ) {
        val w = constraints.maxWidth.toFloat()
        val center = w * (progress * 2.2f - 0.6f)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color.Transparent, Color(0x26FFFFFF), Color.Transparent),
                        start = Offset(center - w * 0.3f, 0f),
                        end = Offset(center + w * 0.3f, 0f),
                    ),
                ),
        )
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Outlined.Draw,
                contentDescription = null,
                tint = CodexColors.TextSecondary,
                modifier = Modifier.size(26.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.chatgpt_generating_image),
                fontSize = 14.sp,
                color = CodexColors.TextSecondary,
            )
        }
    }
}

@Composable
private fun PulsingBlueDot(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "dot")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(animation = tween(durationMillis = 700), repeatMode = RepeatMode.Reverse),
        label = "dot-alpha",
    )
    Box(
        modifier = modifier
            .size(11.dp)
            .clip(CircleShape)
            .background(VoiceBlue.copy(alpha = alpha)),
    )
}

/** Collapsible desktop-style thinking row ("思考了 7s" / thought summary); shimmers while streaming. */
@Composable
fun ChatGptThinkingRow(
    summary: String?,
    content: String?,
    streaming: Boolean,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val label = summary?.takeIf { it.isNotBlank() }
        ?: stringResource(if (streaming) R.string.chatgpt_thinking_streaming else R.string.chatgpt_thinking_toggle)
    val hasDetail = !content.isNullOrBlank() || streaming
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = hasDetail) { expanded = !expanded }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (streaming) {
                ShimmerText(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CodexColors.TextSecondary,
                    modifier = Modifier.weight(1f),
                )
            }
            if (hasDetail) {
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = stringResource(R.string.chatgpt_thinking_toggle),
                    tint = CodexColors.TextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        if (expanded) {
            Text(
                text = content?.takeIf { it.isNotBlank() } ?: stringResource(R.string.chatgpt_thinking_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = CodexColors.TextSecondary,
                modifier = Modifier.padding(start = 2.dp, end = 8.dp, bottom = 6.dp),
            )
        }
    }
}

@Composable
private fun ChatGptChatList(
    state: AppUiState,
    onShare: () -> Unit,
    onFeedback: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val streaming = state.chatGptStreamingText
    val sending = state.chatGptSending
    val thinkingSummary = state.chatGptStreamingRecap ?: state.chatGptStreamingThinkingSummary
    val thinkingText = state.chatGptStreamingThinkingText
    val tailCount = if (sending) 1 else 0
    val lastAssistantIndex = state.chatGptMessages.indexOfLast { it.role == "assistant" }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val engine = TextToSpeech(context) { status -> ttsReady = status == TextToSpeech.SUCCESS }
        tts = engine
        onDispose {
            runCatching { engine.stop() }
            runCatching { engine.shutdown() }
            tts = null
        }
    }

    LaunchedEffect(state.chatGptSelectedId, state.chatGptMessages.size) {
        val target = state.chatGptMessages.size + tailCount - 1
        if (target >= 0) runCatching { listState.scrollToItem(target) }
    }
    LaunchedEffect(streaming.length) {
        if (streaming.isNotEmpty()) {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()
            val total = listState.layoutInfo.totalItemsCount
            if (last != null && last.index >= total - 3) {
                runCatching { listState.scrollToItem((total - 1).coerceAtLeast(0)) }
            }
        }
    }

    CodexScrollbarBox(
        listState = listState,
        modifier = modifier,
        color = Color(0x4DFFFFFF),
        thumbWidth = 7.dp,
        minThumb = 36.dp,
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            itemsIndexed(state.chatGptMessages) { index, message ->
                if (message.role == "user") {
                    UserMessageBubble(text = message.text, modifier = Modifier.animateItem())
                } else {
                    Column(modifier = Modifier.fillMaxWidth().animateItem()) {
                        message.thinkingSummary?.let { summary ->
                            ChatGptThinkingRow(
                                summary = summary,
                                content = message.thinkingContent,
                                streaming = false,
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                        MarkdownText(
                            text = message.text,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (index == lastAssistantIndex && !sending) {
                            ChatGptAnswerActions(
                                text = message.text,
                                onCopy = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                    clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("ChatGPT", message.text))
                                    Toast.makeText(context, context.getString(R.string.chatgpt_copied), Toast.LENGTH_SHORT).show()
                                },
                                onSpeak = {
                                    val engine = tts
                                    if (engine != null && ttsReady) {
                                        engine.setLanguage(Locale.getDefault())
                                        engine.speak(message.text, TextToSpeech.QUEUE_FLUSH, null, "chatgpt-answer")
                                    } else {
                                        Toast.makeText(context, context.getString(R.string.speech_unavailable), Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onGood = { onFeedback(R.string.chatgpt_feedback_thanks) },
                                onBad = { onFeedback(R.string.chatgpt_feedback_thanks) },
                                onMore = onShare,
                            )
                        }
                    }
                }
            }
            if (sending) {
                item(key = "streaming") {
                    val hasThinking = thinkingSummary != null || thinkingText.isNotBlank()
                    val lastUserText = state.chatGptMessages.lastOrNull { it.role == "user" }?.text.orEmpty()
                    val imageRequest = looksLikeImageRequest(lastUserText)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (hasThinking) {
                            ChatGptThinkingRow(
                                summary = thinkingSummary,
                                content = thinkingText.ifBlank { null },
                                streaming = true,
                            )
                            if (streaming.isNotBlank()) Spacer(Modifier.height(6.dp))
                        }
                        if (streaming.isNotBlank()) {
                            MarkdownText(
                                text = streaming,
                                streaming = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else if (!hasThinking) {
                            if (imageRequest) {
                                ImageGeneratingPlaceholder()
                            } else {
                                Box(modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 6.dp)) {
                                    PulsingBlueDot()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatGptAnswerActions(
    text: String,
    onCopy: () -> Unit,
    onSpeak: () -> Unit,
    onGood: () -> Unit,
    onBad: () -> Unit,
    onMore: () -> Unit,
) {
    var rated by remember { mutableStateOf(0) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnswerAction(Icons.Outlined.ContentCopy, stringResource(R.string.chatgpt_action_copy), onCopy)
        AnswerAction(Icons.Outlined.VolumeUp, stringResource(R.string.chatgpt_action_read_aloud), onSpeak)
        AnswerAction(
            Icons.Outlined.ThumbUp,
            stringResource(R.string.chatgpt_action_good),
            { rated = if (rated == 1) 0 else 1; onGood() },
            tint = if (rated == 1) CodexColors.AccentSoft else CodexColors.TextSecondary,
        )
        AnswerAction(
            Icons.Outlined.ThumbDown,
            stringResource(R.string.chatgpt_action_bad),
            { rated = if (rated == -1) 0 else -1; onBad() },
            tint = if (rated == -1) CodexColors.Orange else CodexColors.TextSecondary,
        )
        AnswerAction(Icons.Outlined.MoreHoriz, stringResource(R.string.chatgpt_add_more), onMore)
    }
}

@Composable
private fun AnswerAction(icon: ImageVector, contentDescription: String, onClick: () -> Unit, tint: Color = CodexColors.TextSecondary) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(17.dp),
        )
    }
}

@Composable
private fun ChatGptComposer(
    state: AppUiState,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onSelectModel: (String) -> Unit,
    onAddFiles: () -> Unit,
    onStartSpeech: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val marginPx = with(LocalDensity.current) { 16.dp.roundToPx() }
    val gapPx = with(LocalDensity.current) { 8.dp.roundToPx() }
    var modelPopupOpen by remember { mutableStateOf(false) }
    var addMenuOpen by remember { mutableStateOf(false) }
    val modelOptions = state.chatGptModels.ifEmpty {
        listOf(ChatGptModelOption("auto", "Auto"), ChatGptModelOption("gpt-6", "6"))
    }.sortedBy { if (it.slug == "auto") 1 else 0 }
    val modelLabel = modelOptions.firstOrNull { it.slug == state.chatGptModel }?.label ?: chatGptModelLabel(state.chatGptModel)
    val canSend = state.chatGptInput.isNotBlank() && !state.chatGptSending
    val placeholder = if (state.chatGptIncognito) stringResource(R.string.chatgpt_temp_chat) else chatGptPlaceholder()
    val prefill: (String) -> Unit = { prefix ->
        val current = state.chatGptInput
        onInputChange(if (current.isBlank()) prefix else "$prefix$current")
    }

    Box(modifier = modifier) {
        Surface(
            color = CodexColors.Composer,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .clickable { addMenuOpen = !addMenuOpen },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.composer_attach),
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    if (addMenuOpen) {
                        Popup(
                            popupPositionProvider = AboveAnchorPositionProvider(
                                horizontalMarginPx = marginPx,
                                gapPx = gapPx,
                            ),
                            onDismissRequest = { addMenuOpen = false },
                            properties = PopupProperties(focusable = true),
                        ) {
                            ChatGptAddMenuPopup(
                                onFiles = {
                                    addMenuOpen = false
                                    onAddFiles()
                                },
                                onPrefill = { prefix ->
                                    addMenuOpen = false
                                    prefill(prefix)
                                },
                            )
                        }
                    }
                }
                Spacer(Modifier.width(2.dp))
                BasicTextField(
                    value = state.chatGptInput,
                    onValueChange = onInputChange,
                    enabled = !state.chatGptSending,
                    textStyle = TextStyle(color = CodexColors.TextPrimary, fontSize = 16.sp, lineHeight = 22.sp),
                    cursorBrush = SolidColor(CodexColors.Accent),
                    maxLines = 6,
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        Box {
                            if (state.chatGptInput.isEmpty()) {
                                Text(
                                    text = placeholder,
                                    fontSize = 16.sp,
                                    color = CodexColors.Placeholder,
                                )
                            }
                            inner()
                        }
                    },
                )
                Spacer(Modifier.width(6.dp))
                Box {
                    Text(
                        text = modelLabel,
                        fontSize = 14.sp,
                        color = ModelLabelColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { modelPopupOpen = !modelPopupOpen }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                    if (modelPopupOpen) {
                        Popup(
                            popupPositionProvider = AboveAnchorPositionProvider(
                                alignEnd = true,
                                horizontalMarginPx = marginPx,
                                gapPx = gapPx,
                            ),
                            onDismissRequest = { modelPopupOpen = false },
                            properties = PopupProperties(focusable = true),
                        ) {
                            CodexMenuCard(width = 200.dp) {
                                modelOptions.forEach { option ->
                                    ChatGptModelMenuItem(
                                        option = option,
                                        selected = option.slug == state.chatGptModel,
                                        onClick = {
                                            modelPopupOpen = false
                                            onSelectModel(option.slug)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                ComposerIconButton(
                    icon = Icons.Outlined.Mic,
                    contentDescription = stringResource(R.string.composer_mic),
                    onClick = onStartSpeech,
                )
                Spacer(Modifier.width(2.dp))
                when {
                    state.chatGptSending -> CircleAction(
                        icon = Icons.Default.Stop,
                        contentDescription = stringResource(R.string.session_stop),
                        onClick = onStop,
                        enabled = true,
                        background = Color(0xFFECECEC),
                        tint = Color(0xFF0D0D0D),
                    )

                    canSend -> CircleAction(
                        icon = Icons.Default.ArrowUpward,
                        contentDescription = stringResource(R.string.session_send),
                        onClick = onSend,
                        enabled = true,
                        background = CodexColors.Accent,
                        tint = Color.White,
                    )

                    else -> CircleAction(
                        icon = Icons.Outlined.GraphicEq,
                        contentDescription = stringResource(R.string.composer_mic),
                        onClick = onStartSpeech,
                        enabled = true,
                        background = VoiceBlue,
                        tint = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatGptAddMenuPopup(onFiles: () -> Unit, onPrefill: (String) -> Unit) {
    CodexMenuCard(width = 280.dp) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp)) {
            ChatGptAddRow(Icons.Outlined.AttachFile, stringResource(R.string.chatgpt_add_files), onFiles)
            ChatGptAddRow(Icons.Outlined.Draw, stringResource(R.string.chatgpt_add_create_image)) {
                onPrefill(L10n.t("请帮我创建一张图片：", "請幫我建立一張圖片：", "Create an image of: "))
            }
            ChatGptAddRow(Icons.Outlined.Lightbulb, stringResource(R.string.chatgpt_add_deep_research)) {
                onPrefill(L10n.t("请对以下主题进行深度研究：", "請對以下主題進行深度研究：", "Do deep research on: "))
            }
            ChatGptAddRow(Icons.Outlined.Public, stringResource(R.string.chatgpt_add_web_search)) {
                onPrefill(L10n.t("请搜索网络后回答：", "請搜尋網路後回答：", "Search the web and answer: "))
            }
        }
    }
}

@Composable
private fun ChatGptAddRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = CodexColors.TextPrimary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(text = label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = CodexColors.TextPrimary)
    }
}

@Composable
private fun ChatGptModelMenuItem(option: ChatGptModelOption, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) CodexColors.MenuSelected else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = option.label,
            fontSize = 14.sp,
            color = CodexColors.TextPrimary,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = CodexColors.TextPrimary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun ComposerIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color(0xFFE0E0E0),
            modifier = Modifier.size(21.dp),
        )
    }
}

@Composable
private fun CircleAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean,
    background: Color,
    tint: Color,
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(background)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(19.dp),
        )
    }
}
