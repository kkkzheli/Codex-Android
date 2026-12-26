package com.kkkzheli.codexandroid.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.kkkzheli.codexandroid.R
import com.kkkzheli.codexandroid.app.AppUiState
import com.kkkzheli.codexandroid.app.ChatGptTab
import com.kkkzheli.codexandroid.chatgpt.ChatGptModelOption
import com.kkkzheli.codexandroid.ui.components.ErrorBanner
import com.kkkzheli.codexandroid.ui.components.UserMessageBubble
import com.kkkzheli.codexandroid.ui.theme.CodexColors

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

/** Top bar of the ChatGPT mode: drawer toggle (compact) + centered 聊天|工作 tabs + desktop icons. */
@Composable
fun ChatGptTopBar(
    compact: Boolean,
    selected: ChatGptTab,
    onSelectTab: (ChatGptTab) -> Unit,
    onOpenDrawer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val soon = {
        Toast.makeText(context, context.getString(R.string.coming_soon, context.getString(R.string.chatgpt_temp_chat)), Toast.LENGTH_SHORT).show()
    }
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
        ChatGptTabs(
            selected = selected,
            onSelect = onSelectTab,
            modifier = Modifier.align(Alignment.Center),
        )
        Row(
            modifier = Modifier.align(Alignment.CenterEnd),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TopBarIcon(Icons.Outlined.PictureInPictureAlt, stringResource(R.string.chatgpt_panel), soon)
            TopBarIcon(Icons.Outlined.VisibilityOff, stringResource(R.string.chatgpt_temp_chat), soon)
        }
    }
}

@Composable
private fun TopBarIcon(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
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
            tint = CodexColors.TextPrimary,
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
    modifier: Modifier = Modifier,
) {
    val hasConversation = state.chatGptSelectedId != null
    val empty = !hasConversation && state.chatGptMessages.isEmpty() && !state.chatGptSending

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
        )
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
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                )
                Spacer(Modifier.height(8.dp))
            }
        } else {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    state.chatGptLoading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 2.5.dp,
                            color = CodexColors.Accent,
                        )
                    }

                    else -> ChatGptChatList(state = state, modifier = Modifier.fillMaxSize())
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
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp)
                    .padding(top = 6.dp, bottom = 10.dp),
            )
        }
    }
}

@Composable
private fun ChatGptChatList(state: AppUiState, modifier: Modifier = Modifier) {
    val listState = rememberLazyListState()
    val streaming = state.chatGptStreamingText
    val thinking = state.chatGptSending && streaming.isBlank()
    val tailCount = if (streaming.isNotBlank() || thinking) 1 else 0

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
                val key = "msg:$index:${message.role}"
                if (message.role == "user") {
                    UserMessageBubble(text = message.text, modifier = Modifier.animateItem())
                } else {
                    MarkdownText(
                        text = message.text,
                        modifier = Modifier.fillMaxWidth().animateItem(),
                    )
                }
            }
            if (streaming.isNotBlank()) {
                item(key = "streaming") {
                    MarkdownText(
                        text = streaming,
                        streaming = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else if (thinking) {
                item(key = "thinking") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = CodexColors.TextSecondary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.chatgpt_thinking),
                            fontSize = 15.sp,
                            color = CodexColors.TextSecondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatGptComposer(
    state: AppUiState,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onSelectModel: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val marginPx = with(LocalDensity.current) { 16.dp.roundToPx() }
    val gapPx = with(LocalDensity.current) { 8.dp.roundToPx() }
    var modelPopupOpen by remember { mutableStateOf(false) }
    val models = state.chatGptModels.ifEmpty {
        listOf(ChatGptModelOption("auto", "Auto"), ChatGptModelOption("gpt-6", "6"))
    }
    val modelLabel = models.firstOrNull { it.slug == state.chatGptModel }?.label ?: chatGptModelLabel(state.chatGptModel)
    val canSend = state.chatGptInput.isNotBlank() && !state.chatGptSending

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
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable {
                            Toast.makeText(context, context.getString(R.string.coming_soon, context.getString(R.string.composer_attach)), Toast.LENGTH_SHORT).show()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.composer_attach),
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(2.dp))
                BasicTextField(
                    value = state.chatGptInput,
                    onValueChange = onInputChange,
                    enabled = !state.chatGptSending,
                    textStyle = TextStyle(color = CodexColors.TextPrimary, fontSize = 16.sp, lineHeight = 22.sp),
                    cursorBrush = SolidColor(CodexColors.Accent),
                    maxLines = 5,
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        Box {
                            if (state.chatGptInput.isEmpty()) {
                                Text(
                                    text = chatGptPlaceholder(),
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
                                models.forEach { option ->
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
                ) {
                    Toast.makeText(context, context.getString(R.string.composer_mic), Toast.LENGTH_SHORT).show()
                }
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
                        onClick = {
                            Toast.makeText(context, context.getString(R.string.composer_mic), Toast.LENGTH_SHORT).show()
                        },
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
