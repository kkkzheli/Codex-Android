// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Paid
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import com.kkkzheli.codexandroid.app.AppMode
import com.kkkzheli.codexandroid.app.AppUiState
import com.kkkzheli.codexandroid.chatgpt.ChatGptConversation
import com.kkkzheli.codexandroid.protocol.ThreadSummary
import com.kkkzheli.codexandroid.ui.theme.CodexColors
import com.kkkzheli.codexandroid.usage.UsageFormat

@Composable
fun CodexSidebar(
    state: AppUiState,
    activeThreadId: String?,
    onNewThread: () -> Unit,
    onOpenThread: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onRename: (String, String) -> Unit,
    onArchive: (String) -> Unit,
    onDelete: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onLogout: () -> Unit,
    onSelectMode: (AppMode) -> Unit,
    onNewChatGpt: () -> Unit,
    onOpenChatGpt: (String) -> Unit,
    onRenameChatGpt: (String, String) -> Unit,
    onDeleteChatGpt: (String) -> Unit,
    onOpenLibrary: () -> Unit = {},
    onOpenReview: () -> Unit = {},
    onOpenPlugins: () -> Unit = {},
    onOpenFinance: () -> Unit = {},
    onOpenMore: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val marginPx = with(LocalDensity.current) { 8.dp.roundToPx() }
    val gapPx = with(LocalDensity.current) { 6.dp.roundToPx() }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var accountMenuOpen by remember { mutableStateOf(false) }
    var modeMenuOpen by remember { mutableStateOf(false) }
    var showLogout by remember { mutableStateOf(false) }
    var showNotifications by remember { mutableStateOf(false) }
    var recentExpanded by remember { mutableStateOf(false) }
    val collapsedGroups = remember { mutableStateMapOf<String, Boolean>() }
    val expandedGroups = remember { mutableStateMapOf<String, Boolean>() }
    val mode = state.appMode
    val newChatActive = if (mode == AppMode.CHATGPT) {
        activeThreadId == null && state.chatGptSelectedId == null
    } else {
        activeThreadId == null
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(CodexColors.Sidebar)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        SidebarHeader(
            mode = mode,
            modeMenuOpen = modeMenuOpen,
            onModeClick = { modeMenuOpen = !modeMenuOpen },
            onDismissModeMenu = { modeMenuOpen = false },
            onSelectMode = { selected ->
                modeMenuOpen = false
                onSelectMode(selected)
            },
            onBell = { showNotifications = true },
            onToggleSearch = {
                searchOpen = !searchOpen
                if (!searchOpen) onSearchChange("")
            },
        )
        if (searchOpen) {
            SidebarSearchField(
                value = state.search,
                onValueChange = onSearchChange,
            )
        }
        val listState = rememberLazyListState()
        CodexScrollbarBox(
            listState = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            color = Color(0x26FFFFFF),
            thumbWidth = 7.dp,
            minThumb = 36.dp,
        ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize(),
            contentPadding = PaddingValues(bottom = 8.dp),
        ) {
            if (state.search.isNotBlank()) {
                item(key = "label-search") { SectionLabel(stringResource(R.string.sidebar_section_search)) }
                when {
                    state.threadsLoading && state.threads.isEmpty() -> item(key = "search-loading") { SidebarLoading() }
                    state.threads.isEmpty() -> item(key = "search-empty") {
                        Text(
                            text = stringResource(R.string.sidebar_search_empty),
                            fontSize = 14.sp,
                            color = CodexColors.TextMuted,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                        )
                    }

                    else -> items(state.threads, key = { "search:${it.id}" }) { thread ->
                        SidebarItem {
                            ThreadRow(
                                thread = thread,
                                selected = thread.id == activeThreadId,
                                onOpen = { onOpenThread(thread.id) },
                                onRename = { name -> onRename(thread.id, name) },
                                onArchive = { onArchive(thread.id) },
                                onDelete = { onDelete(thread.id) },
                            )
                        }
                    }
                }
            } else {
                items(sidebarNavFor(mode), key = { "nav-$it" }) { nav ->
                    SidebarItem {
                    when (nav) {
                        SidebarNav.NEW_CHAT -> NavItem(
                            icon = Icons.Outlined.Edit,
                            label = stringResource(R.string.sidebar_nav_new_chat),
                            active = newChatActive,
                            onClick = { if (mode == AppMode.CHATGPT) onNewChatGpt() else onNewThread() },
                        )

                        SidebarNav.LIBRARY -> NavItem(Icons.Outlined.LibraryBooks, stringResource(R.string.sidebar_nav_library)) {
                            onOpenLibrary()
                        }

                        SidebarNav.CODE_REVIEW -> NavItem(Icons.Outlined.Code, stringResource(R.string.sidebar_nav_review)) {
                            onOpenReview()
                        }

                        SidebarNav.PLUGINS -> NavItem(Icons.Outlined.AlternateEmail, stringResource(R.string.sidebar_nav_plugins)) {
                            onOpenPlugins()
                        }

                        SidebarNav.FINANCE -> NavItem(Icons.Outlined.Paid, stringResource(R.string.sidebar_nav_finance)) {
                            onOpenFinance()
                        }

                        SidebarNav.MORE -> NavItem(Icons.Outlined.Apps, stringResource(R.string.sidebar_nav_more)) {
                            onOpenMore()
                        }
                    }
                    }
                }

                if (mode == AppMode.CHATGPT) {
                    val pinned = state.chatGptConversations.filter { it.pinnedTime != null }
                    if (pinned.isNotEmpty()) {
                        item(key = "label-pinned") { SectionLabel(stringResource(R.string.sidebar_section_pinned)) }
                        items(pinned, key = { "pinned:${it.id}" }) { conversation ->
                            SidebarItem {
                                ChatGptRow(
                                    conversation = conversation,
                                    selected = conversation.id == state.chatGptSelectedId,
                                    onOpen = { onOpenChatGpt(conversation.id) },
                                    onRename = { title -> onRenameChatGpt(conversation.id, title) },
                                    onDelete = { onDeleteChatGpt(conversation.id) },
                                )
                            }
                        }
                    }
                    item(key = "label-chatgpt-recent") { SectionLabel(stringResource(R.string.sidebar_section_recent)) }
                    when {
                        state.chatGptListLoading && state.chatGptConversations.isEmpty() -> item(key = "chatgpt-loading") {
                            SidebarLoading()
                        }

                        state.chatGptListError != null && state.chatGptConversations.isEmpty() -> item(key = "chatgpt-error") {
                            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                                Text(
                                    text = state.chatGptListError,
                                    fontSize = 13.sp,
                                    color = CodexColors.Danger,
                                )
                                TextButton(onClick = onRefresh) {
                                    Text(stringResource(R.string.common_retry), color = CodexColors.AccentSoft)
                                }
                            }
                        }

                        else -> {
                            val chats = state.chatGptConversations.filter { it.pinnedTime == null }
                            val visibleChats = if (recentExpanded) chats else chats.take(MAX_CHATGPT_RECENT)
                            items(visibleChats, key = { "chat:${it.id}" }) { conversation ->
                                SidebarItem {
                                    ChatGptRow(
                                        conversation = conversation,
                                        selected = conversation.id == state.chatGptSelectedId,
                                        onOpen = { onOpenChatGpt(conversation.id) },
                                        onRename = { title -> onRenameChatGpt(conversation.id, title) },
                                        onDelete = { onDeleteChatGpt(conversation.id) },
                                    )
                                }
                            }
                            if (chats.size > MAX_CHATGPT_RECENT) {
                                item(key = "more-chats") {
                                    SidebarItem {
                                        ShowMoreRow(
                                            expanded = recentExpanded,
                                            onClick = { recentExpanded = !recentExpanded },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                when {
                    state.threadsLoading && state.threads.isEmpty() -> item(key = "threads-loading") {
                        Spacer(Modifier.padding(top = 12.dp))
                        SidebarLoading()
                    }

                    state.threadsError != null && state.threads.isEmpty() -> item(key = "threads-error") {
                        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                            Text(
                                text = state.threadsError,
                                fontSize = 13.sp,
                                color = CodexColors.Danger,
                            )
                            TextButton(onClick = onRefresh) {
                                Text(stringResource(R.string.common_retry), color = CodexColors.AccentSoft)
                            }
                        }
                    }

                    state.threads.isEmpty() -> item(key = "threads-empty") {
                        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                            Text(
                                text = stringResource(R.string.sidebar_empty_title),
                                fontSize = 14.sp,
                                color = CodexColors.TextSecondary,
                            )
                            Spacer(Modifier.size(2.dp))
                            Text(
                                text = stringResource(R.string.sidebar_empty_hint),
                                fontSize = 13.sp,
                                color = CodexColors.TextMuted,
                            )
                        }
                    }

                    else -> {
                        item(key = "label-projects") { SectionLabel(stringResource(R.string.sidebar_section_projects)) }
                        val groups = groupThreadsByProject(state.threads)
                        groups.forEach { group ->
                            val collapsed = collapsedGroups[group.cwd] == true
                            item(key = "group:${group.cwd}") {
                                SidebarItem {
                                    ProjectRow(
                                        name = group.name,
                                        expanded = !collapsed,
                                        onToggle = { collapsedGroups[group.cwd] = !collapsed },
                                    )
                                }
                            }
                            if (!collapsed) {
                                val showAll = expandedGroups[group.cwd] == true
                                val visible = if (showAll) group.threads else group.threads.take(MAX_GROUP_THREADS)
                                items(visible, key = { "project:${group.cwd}:${it.id}" }) { thread ->
                                    SidebarItem {
                                        ThreadRow(
                                            thread = thread,
                                            selected = thread.id == activeThreadId,
                                            onOpen = { onOpenThread(thread.id) },
                                            onRename = { name -> onRename(thread.id, name) },
                                            onArchive = { onArchive(thread.id) },
                                            onDelete = { onDelete(thread.id) },
                                        )
                                    }
                                }
                                if (group.threads.size > MAX_GROUP_THREADS) {
                                    item(key = "more:${group.cwd}") {
                                        SidebarItem {
                                            ShowMoreRow(
                                                expanded = showAll,
                                                onClick = { expandedGroups[group.cwd] = !showAll },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (mode == AppMode.CODEX) {
                            item(key = "label-recent") { SectionLabel(stringResource(R.string.sidebar_section_recent)) }
                            val recent = state.threads.sortedByDescending { it.updatedAt }
                            val visibleRecent = if (recentExpanded) recent else recent.take(MAX_RECENT_THREADS)
                            items(visibleRecent, key = { "recent:${it.id}" }) { thread ->
                                SidebarItem {
                                    ThreadRow(
                                        thread = thread,
                                        selected = thread.id == activeThreadId,
                                        onOpen = { onOpenThread(thread.id) },
                                        onRename = { name -> onRename(thread.id, name) },
                                        onArchive = { onArchive(thread.id) },
                                        onDelete = { onDelete(thread.id) },
                                    )
                                }
                            }
                            if (recent.size > MAX_RECENT_THREADS) {
                                item(key = "more-recent") {
                                    SidebarItem {
                                        ShowMoreRow(
                                            expanded = recentExpanded,
                                            onClick = { recentExpanded = !recentExpanded },
                                        )
                                    }
                                }
                            }
                            state.threadsError?.let { error ->
                                item(key = "threads-error-inline") {
                                    Text(
                                        text = error,
                                        fontSize = 12.sp,
                                        color = CodexColors.Danger,
                                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        Box(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { accountMenuOpen = true }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProfileAvatar(state = state, size = 24.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = profileDisplayName(state),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = CodexColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            if (accountMenuOpen) {
                Popup(
                    popupPositionProvider = AboveAnchorPositionProvider(horizontalMarginPx = marginPx, gapPx = gapPx),
                    onDismissRequest = { accountMenuOpen = false },
                    properties = PopupProperties(focusable = true),
                ) {
                    val planLabel = UsageFormat.planLabel(profilePlanType(state))
                    CodexMenuCard(width = 280.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ProfileAvatar(state = state, size = 28.dp)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = profileDisplayName(state),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CodexColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = planLabel.ifEmpty { stringResource(R.string.sidebar_account_subtitle) },
                                    fontSize = 12.sp,
                                    color = CodexColors.TextSecondary,
                                )
                            }
                        }
                        CodexMenuDivider()
                        CodexMenuItem(
                            icon = Icons.Outlined.DataUsage,
                            label = stringResource(R.string.sidebar_usage_item),
                            onClick = {
                                accountMenuOpen = false
                                onOpenFinance()
                            },
                        )
                        CodexMenuItem(
                            icon = Icons.Outlined.Person,
                            label = stringResource(R.string.sidebar_profile_item),
                            onClick = {
                                accountMenuOpen = false
                                onOpenProfile()
                            },
                        )
                        CodexMenuItem(
                            icon = Icons.Outlined.Tune,
                            label = stringResource(R.string.sidebar_personalize),
                            onClick = {
                                accountMenuOpen = false
                                openExternalUrl(context, "https://chatgpt.com/#settings/Personalization")
                            },
                        )
                        CodexMenuItem(
                            icon = Icons.Outlined.Settings,
                            label = stringResource(R.string.settings_title),
                            shortcut = stringResource(R.string.sidebar_settings_shortcut),
                            onClick = {
                                accountMenuOpen = false
                                onOpenSettings()
                            },
                        )
                        CodexMenuDivider()
                        if (!isPaidPlan(profilePlanType(state))) {
                            CodexMenuItem(
                                icon = Icons.Outlined.OpenInNew,
                                label = stringResource(R.string.sidebar_upgrade_item),
                                onClick = {
                                    accountMenuOpen = false
                                    openExternalUrl(context, CHATGPT_PRICING_URL)
                                },
                            )
                        }
                        CodexMenuItem(
                            icon = Icons.Outlined.HelpOutline,
                            label = stringResource(R.string.sidebar_learn_more_item),
                            onClick = {
                                accountMenuOpen = false
                                openExternalUrl(context, CODEX_USAGE_HELP_URL)
                            },
                        )
                        CodexMenuDivider()
                        CodexMenuItem(
                            icon = Icons.AutoMirrored.Outlined.Logout,
                            label = stringResource(R.string.settings_logout),
                            enabled = state.loggedIn,
                            onClick = {
                                accountMenuOpen = false
                                showLogout = true
                            },
                        )
                    }
                }
            }
        }
    }

    if (showNotifications) {
        AlertDialog(
            onDismissRequest = { showNotifications = false },
            containerColor = CodexColors.Menu,
            titleContentColor = CodexColors.TextPrimary,
            textContentColor = CodexColors.TextSecondary,
            title = { Text(stringResource(R.string.sidebar_notifications_title)) },
            text = { Text(stringResource(R.string.sidebar_notifications_empty)) },
            confirmButton = {
                TextButton(onClick = { showNotifications = false }) {
                    Text(stringResource(R.string.common_close), color = CodexColors.AccentSoft)
                }
            },
        )
    }

    if (showLogout) {
        AlertDialog(
            onDismissRequest = { showLogout = false },
            containerColor = CodexColors.Menu,
            titleContentColor = CodexColors.TextPrimary,
            textContentColor = CodexColors.TextSecondary,
            title = { Text(stringResource(R.string.settings_logout_title)) },
            text = { Text(stringResource(R.string.settings_logout_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogout = false
                        onLogout()
                    },
                ) {
                    Text(stringResource(R.string.settings_logout), color = CodexColors.Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogout = false }) {
                    Text(stringResource(R.string.threads_cancel), color = CodexColors.TextSecondary)
                }
            },
        )
    }
}

private const val MAX_GROUP_THREADS = 5
private const val MAX_RECENT_THREADS = 8
private const val MAX_CHATGPT_RECENT = 8

@Composable
private fun SidebarHeader(
    mode: AppMode,
    modeMenuOpen: Boolean,
    onModeClick: () -> Unit,
    onDismissModeMenu: () -> Unit,
    onSelectMode: (AppMode) -> Unit,
    onBell: () -> Unit,
    onToggleSearch: () -> Unit,
) {
    val headerMarginPx = with(LocalDensity.current) { 8.dp.roundToPx() }
    val headerGapPx = with(LocalDensity.current) { 6.dp.roundToPx() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onModeClick)
                    .padding(horizontal = 2.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = modeLabel(mode),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = CodexColors.TextPrimary,
                )
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = CodexColors.TextSecondary,
                    modifier = Modifier
                        .padding(start = 2.dp, top = 2.dp)
                        .size(18.dp),
                )
            }
            if (modeMenuOpen) {
                Popup(
                    popupPositionProvider = BelowAnchorPositionProvider(
                        horizontalMarginPx = headerMarginPx,
                        gapPx = headerGapPx,
                    ),
                    onDismissRequest = onDismissModeMenu,
                    properties = PopupProperties(focusable = true),
                ) {
                    CodexMenuCard(width = 290.dp) {
                        ModeMenuItem(
                            mode = AppMode.CHATGPT,
                            selected = mode == AppMode.CHATGPT,
                            onClick = { onSelectMode(AppMode.CHATGPT) },
                        )
                        ModeMenuItem(
                            mode = AppMode.CODEX,
                            selected = mode == AppMode.CODEX,
                            onClick = { onSelectMode(AppMode.CODEX) },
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
                .clickable(onClick = onBell),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Notifications,
                contentDescription = stringResource(R.string.sidebar_notifications),
                tint = CodexColors.TextPrimary,
                modifier = Modifier.size(19.dp),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 7.dp, end = 8.dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(CodexColors.Accent),
            )
        }
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .clickable(onClick = onToggleSearch),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = stringResource(R.string.threads_search_placeholder),
                tint = CodexColors.TextPrimary,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

@Composable
private fun ModeMenuItem(mode: AppMode, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = modeLabel(mode),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = CodexColors.TextPrimary,
            )
            Spacer(Modifier.size(2.dp))
            Text(
                text = modeDescription(mode),
                fontSize = 13.sp,
                color = CodexColors.TextSecondary,
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = CodexColors.TextPrimary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SidebarSearchField(value: String, onValueChange: (String) -> Unit) {
    Surface(
        color = Color(0xFF212121),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, CodexColors.MenuBorder),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = CodexColors.TextSecondary,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    Text(
                        text = stringResource(R.string.sidebar_search_placeholder),
                        fontSize = 14.sp,
                        color = CodexColors.Placeholder,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = TextStyle(color = CodexColors.TextPrimary, fontSize = 14.sp),
                    cursorBrush = SolidColor(CodexColors.Accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (value.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable { onValueChange("") },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.sidebar_search_clear),
                        tint = CodexColors.TextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun LazyItemScope.SidebarItem(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .animateItem(
                fadeInSpec = tween(200),
                placementSpec = spring(
                    dampingRatio = 0.78f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                fadeOutSpec = tween(130),
            ),
    ) {
        content()
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        color = CodexColors.TextSecondary,
        modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 6.dp),
    )
}

@Composable
private fun NavItem(icon: ImageVector, label: String, active: Boolean = false, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) CodexColors.Pill else Color.Transparent)
            .bouncyClickable(pressedScale = 0.97f, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = CodexColors.TextPrimary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = CodexColors.TextPrimary,
        )
    }
}

@Composable
private fun ProjectRow(name: String, expanded: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(10.dp))
            .bouncyClickable(pressedScale = 0.97f, onClick = onToggle)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (expanded) Icons.Outlined.FolderOpen else Icons.Outlined.Folder,
            contentDescription = null,
            tint = CodexColors.TextPrimary,
            modifier = Modifier.size(17.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = name,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = CodexColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ShowMoreRow(expanded: Boolean, onClick: () -> Unit) {
    Text(
        text = stringResource(if (expanded) R.string.sidebar_show_less else R.string.sidebar_show_more),
        fontSize = 14.sp,
        color = CodexColors.TextSecondary,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .bouncyClickable(pressedScale = 0.97f, onClick = onClick)
            .padding(start = 47.dp, end = 12.dp, top = 7.dp, bottom = 7.dp),
    )
}

@Composable
private fun SidebarLoading() {
    Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
            color = CodexColors.TextSecondary,
        )
    }
}

@Composable
private fun ThreadRow(
    thread: ThreadSummary,
    selected: Boolean,
    onOpen: () -> Unit,
    onRename: (String) -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    val marginPx = with(LocalDensity.current) { 8.dp.roundToPx() }
    val title = threadTitle(thread)
    val renameLabel = stringResource(R.string.threads_rename)
    val archiveLabel = stringResource(R.string.threads_archive)
    val deleteLabel = stringResource(R.string.threads_delete)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) CodexColors.Pill else Color.Transparent)
            .bouncyClickable(pressedScale = 0.98f, onClick = onOpen)
            .padding(start = 39.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            fontSize = 14.sp,
            color = CodexColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable { menuOpen = true },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.MoreHoriz,
                    contentDescription = stringResource(R.string.threads_more_actions),
                    tint = if (selected) CodexColors.TextSecondary else CodexColors.TextMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (menuOpen) {
                Popup(
                    popupPositionProvider = BelowAnchorPositionProvider(alignEnd = true, horizontalMarginPx = marginPx),
                    onDismissRequest = { menuOpen = false },
                    properties = PopupProperties(focusable = true),
                ) {
                    CodexMenuCard(width = 180.dp) {
                        CodexMenuItem(
                            icon = Icons.Outlined.Edit,
                            label = renameLabel,
                            onClick = {
                                menuOpen = false
                                showRename = true
                            },
                        )
                        CodexMenuItem(
                            icon = Icons.Outlined.Archive,
                            label = archiveLabel,
                            onClick = {
                                menuOpen = false
                                onArchive()
                            },
                        )
                        CodexMenuDivider()
                        CodexMenuItem(
                            icon = Icons.Outlined.Delete,
                            label = deleteLabel,
                            tint = CodexColors.Danger,
                            iconTint = CodexColors.Danger,
                            onClick = {
                                menuOpen = false
                                showDelete = true
                            },
                        )
                    }
                }
            }
        }
    }

    if (showRename) {
        RenameThreadDialog(
            initial = thread.name ?: title,
            onDismiss = { showRename = false },
            onConfirm = { trimmed ->
                showRename = false
                onRename(trimmed)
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
            title = stringResource(R.string.chatgpt_delete_title),
            message = stringResource(R.string.chatgpt_delete_message),
        )
    }
}

@Composable
private fun ChatGptRow(
    conversation: ChatGptConversation,
    selected: Boolean,
    onOpen: () -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    val marginPx = with(LocalDensity.current) { 8.dp.roundToPx() }
    val title = chatGptConversationTitle(conversation.title)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) CodexColors.Pill else Color.Transparent)
            .bouncyClickable(pressedScale = 0.98f, onClick = onOpen)
            .padding(start = 14.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            fontSize = 14.sp,
            color = CodexColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable { menuOpen = true },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.MoreHoriz,
                    contentDescription = stringResource(R.string.threads_more_actions),
                    tint = if (selected) CodexColors.TextSecondary else CodexColors.TextMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (menuOpen) {
                Popup(
                    popupPositionProvider = BelowAnchorPositionProvider(alignEnd = true, horizontalMarginPx = marginPx),
                    onDismissRequest = { menuOpen = false },
                    properties = PopupProperties(focusable = true),
                ) {
                    CodexMenuCard(width = 180.dp) {
                        CodexMenuItem(
                            icon = Icons.Outlined.Edit,
                            label = stringResource(R.string.threads_rename),
                            onClick = {
                                menuOpen = false
                                showRename = true
                            },
                        )
                        CodexMenuDivider()
                        CodexMenuItem(
                            icon = Icons.Outlined.Delete,
                            label = stringResource(R.string.threads_delete),
                            tint = CodexColors.Danger,
                            iconTint = CodexColors.Danger,
                            onClick = {
                                menuOpen = false
                                showDelete = true
                            },
                        )
                    }
                }
            }
        }
    }

    if (showRename) {
        RenameThreadDialog(
            initial = conversation.title.ifBlank { title },
            onDismiss = { showRename = false },
            onConfirm = { trimmed ->
                showRename = false
                onRename(trimmed)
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
}

@Composable
fun AccountAvatar(label: String, size: androidx.compose.ui.unit.Dp) {
    val initial = label.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "?"
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF3A83F7), Color(0xFF7C5CF0)),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initial,
            color = Color.White,
            fontSize = (size.value * 0.46f).sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun RenameThreadDialog(
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CodexColors.Menu,
        titleContentColor = CodexColors.TextPrimary,
        textContentColor = CodexColors.TextPrimary,
        title = { Text(stringResource(R.string.threads_rename_title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.threads_rename_label)) },
                singleLine = true,
                colors = codexTextFieldColors(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isNotEmpty()) onConfirm(trimmed)
                },
            ) {
                Text(stringResource(R.string.threads_confirm), color = CodexColors.AccentSoft)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.threads_cancel), color = CodexColors.TextSecondary)
            }
        },
    )
}

@Composable
fun DeleteThreadDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    title: String? = null,
    message: String? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CodexColors.Menu,
        titleContentColor = CodexColors.TextPrimary,
        textContentColor = CodexColors.TextSecondary,
        title = { Text(title ?: stringResource(R.string.threads_delete_title)) },
        text = { Text(message ?: stringResource(R.string.threads_delete_message)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.threads_delete), color = CodexColors.Danger)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.threads_cancel), color = CodexColors.TextSecondary)
            }
        },
    )
}

@Composable
fun codexTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = CodexColors.TextPrimary,
    unfocusedTextColor = CodexColors.TextPrimary,
    focusedContainerColor = Color(0xFF212121),
    unfocusedContainerColor = Color(0xFF212121),
    cursorColor = CodexColors.Accent,
    focusedBorderColor = CodexColors.Accent,
    unfocusedBorderColor = CodexColors.MenuBorder,
    focusedLabelColor = CodexColors.TextSecondary,
    unfocusedLabelColor = CodexColors.TextSecondary,
    focusedPlaceholderColor = CodexColors.Placeholder,
    unfocusedPlaceholderColor = CodexColors.Placeholder,
)
