// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kkkzheli.codexandroid.BuildConfig
import com.kkkzheli.codexandroid.R
import com.kkkzheli.codexandroid.app.AppUiState
import com.kkkzheli.codexandroid.app.CodeReviewTarget
import com.kkkzheli.codexandroid.ui.theme.CodexColors

private const val CODEX_DOCS_URL = "https://developers.openai.com/codex/"

@Composable
fun ReviewDialog(
    state: AppUiState,
    onDismiss: () -> Unit,
    onStart: (CodeReviewTarget) -> Unit,
) {
    var choice by remember { mutableStateOf(0) }
    var branch by remember { mutableStateOf("") }
    var sha by remember { mutableStateOf("") }
    var custom by remember { mutableStateOf("") }
    val target: CodeReviewTarget? = when (choice) {
        0 -> CodeReviewTarget.UncommittedChanges
        1 -> branch.trim().takeIf { it.isNotEmpty() }?.let { CodeReviewTarget.BaseBranch(it) }
        2 -> sha.trim().takeIf { it.isNotEmpty() }?.let { CodeReviewTarget.Commit(it) }
        else -> custom.trim().takeIf { it.isNotEmpty() }?.let { CodeReviewTarget.Custom(it) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CodexColors.Menu,
        titleContentColor = CodexColors.TextPrimary,
        textContentColor = CodexColors.TextSecondary,
        title = { Text(stringResource(R.string.review_title), fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                ReviewChoice(0, choice, R.string.review_uncommitted, R.string.review_uncommitted_desc) { choice = 0 }
                ReviewChoice(1, choice, R.string.review_base_branch, null) { choice = 1 }
                if (choice == 1) {
                    OutlinedTextField(
                        value = branch,
                        onValueChange = { branch = it },
                        placeholder = { Text(stringResource(R.string.review_base_branch_hint)) },
                        singleLine = true,
                        colors = codexTextFieldColors(),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    )
                }
                ReviewChoice(2, choice, R.string.review_commit, null) { choice = 2 }
                if (choice == 2) {
                    OutlinedTextField(
                        value = sha,
                        onValueChange = { sha = it },
                        placeholder = { Text(stringResource(R.string.review_commit_hint)) },
                        singleLine = true,
                        colors = codexTextFieldColors(),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    )
                }
                ReviewChoice(3, choice, R.string.review_custom, null) { choice = 3 }
                if (choice == 3) {
                    OutlinedTextField(
                        value = custom,
                        onValueChange = { custom = it },
                        placeholder = { Text(stringResource(R.string.review_custom_hint)) },
                        colors = codexTextFieldColors(),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    )
                }
                state.reviewError?.let { error ->
                    Text(
                        text = error,
                        fontSize = 13.sp,
                        color = CodexColors.Danger,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                if (state.reviewRunning) {
                    Row(
                        modifier = Modifier.padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.width(16.dp).height(16.dp), strokeWidth = 2.dp, color = CodexColors.Accent)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.review_running), fontSize = 13.sp, color = CodexColors.TextSecondary)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { target?.let(onStart) },
                enabled = target != null && !state.reviewRunning,
            ) {
                Text(stringResource(R.string.review_start), color = if (target != null && !state.reviewRunning) CodexColors.AccentSoft else CodexColors.TextMuted)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel), color = CodexColors.TextSecondary)
            }
        },
    )
}

@Composable
private fun ReviewChoice(index: Int, selected: Int, titleRes: Int, descRes: Int?, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onSelect)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected == index,
            onClick = onSelect,
            colors = RadioButtonDefaults.colors(selectedColor = CodexColors.Accent, unselectedColor = CodexColors.TextSecondary),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(titleRes), fontSize = 15.sp, color = CodexColors.TextPrimary)
            if (descRes != null) {
                Text(stringResource(descRes), fontSize = 12.sp, color = CodexColors.TextSecondary)
            }
        }
    }
}

@Composable
fun PluginsDialog(state: AppUiState, onDismiss: () -> Unit, onRefresh: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CodexColors.Menu,
        titleContentColor = CodexColors.TextPrimary,
        textContentColor = CodexColors.TextSecondary,
        title = { Text(stringResource(R.string.plugins_title), fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                when {
                    state.pluginsLoading && state.plugins.isEmpty() -> Text(stringResource(R.string.library_loading), fontSize = 13.sp)
                    state.pluginsError != null && state.plugins.isEmpty() -> Text(state.pluginsError, fontSize = 13.sp, color = CodexColors.Danger)
                    state.plugins.isEmpty() -> Text(stringResource(R.string.plugins_empty), fontSize = 13.sp)
                    else -> state.plugins.forEachIndexed { index, plugin ->
                        if (index > 0) HorizontalDivider(color = CodexColors.Divider, modifier = Modifier.padding(vertical = 6.dp))
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = plugin.name,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = CodexColors.TextPrimary,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = stringResource(if (plugin.installed) R.string.plugins_installed else R.string.plugins_available),
                                    fontSize = 11.sp,
                                    color = if (plugin.installed) CodexColors.AccentSoft else CodexColors.TextMuted,
                                )
                            }
                            if (plugin.marketplace.isNotBlank()) {
                                Text(plugin.marketplace, fontSize = 11.sp, color = CodexColors.TextMuted)
                            }
                            if (plugin.description.isNotBlank()) {
                                Text(
                                    text = plugin.description,
                                    fontSize = 13.sp,
                                    color = CodexColors.TextSecondary,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                state.pluginsError?.takeIf { state.plugins.isNotEmpty() }?.let {
                    Text(it, fontSize = 12.sp, color = CodexColors.Danger, modifier = Modifier.padding(top = 6.dp))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_close), color = CodexColors.AccentSoft)
            }
        },
        dismissButton = {
            TextButton(onClick = onRefresh) {
                Text(stringResource(R.string.common_refresh), color = CodexColors.TextSecondary)
            }
        },
    )
}

@Composable
fun LibraryDialog(
    state: AppUiState,
    onDismiss: () -> Unit,
    onQueryChange: (String) -> Unit,
    onOpenThread: (String) -> Unit,
    onOpenChatGpt: (String) -> Unit,
) {
    val query = state.libraryQuery.trim()
    val chats = state.chatGptConversations.filter { query.isEmpty() || it.title.contains(query, ignoreCase = true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CodexColors.Menu,
        titleContentColor = CodexColors.TextPrimary,
        textContentColor = CodexColors.TextSecondary,
        title = { Text(stringResource(R.string.library_title), fontWeight = FontWeight.SemiBold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = state.libraryQuery,
                    onValueChange = onQueryChange,
                    placeholder = { Text(stringResource(R.string.library_search_hint)) },
                    singleLine = true,
                    colors = codexTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (state.libraryLoading && state.libraryThreads.isEmpty()) {
                        Text(stringResource(R.string.library_loading), fontSize = 13.sp)
                    }
                    if (state.libraryThreads.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.library_section_threads),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CodexColors.TextMuted,
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                        state.libraryThreads.forEach { thread ->
                            val title = threadTitle(thread)
                            Text(
                                text = title,
                                fontSize = 14.sp,
                                color = CodexColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onOpenThread(thread.id) }
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                            )
                        }
                    }
                    if (chats.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.library_section_chats),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CodexColors.TextMuted,
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                        )
                        chats.forEach { chat ->
                            Text(
                                text = chatGptConversationTitle(chat.title),
                                fontSize = 14.sp,
                                color = CodexColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onOpenChatGpt(chat.id) }
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                            )
                        }
                    }
                    if (!state.libraryLoading && state.libraryThreads.isEmpty() && chats.isEmpty()) {
                        Text(stringResource(R.string.library_empty), fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_close), color = CodexColors.AccentSoft)
            }
        },
    )
}

@Composable
fun MoreDialog(
    state: AppUiState,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    onLogout: () -> Unit,
    onCheckUpdate: () -> Unit = {},
) {
    val context = LocalContext.current
    var showAbout by remember { mutableStateOf(false) }
    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            containerColor = CodexColors.Menu,
            titleContentColor = CodexColors.TextPrimary,
            textContentColor = CodexColors.TextSecondary,
            title = { Text(stringResource(R.string.more_about), fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    stringResource(
                        R.string.more_about_body,
                        BuildConfig.VERSION_NAME,
                        com.kkkzheli.codexandroid.app.UpdateChecker.CODEX_ENGINE_VERSION,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = { showAbout = false }) {
                    Text(stringResource(R.string.common_close), color = CodexColors.AccentSoft)
                }
            },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CodexColors.Menu,
        titleContentColor = CodexColors.TextPrimary,
        textContentColor = CodexColors.TextSecondary,
        title = { Text(stringResource(R.string.more_title), fontWeight = FontWeight.SemiBold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                MoreRow(stringResource(R.string.settings_title)) {
                    onDismiss()
                    onOpenSettings()
                }
                MoreRow(stringResource(R.string.more_help)) {
                    onDismiss()
                    openExternalUrl(context, CODEX_DOCS_URL)
                }
                MoreRow(stringResource(if (state.updateChecking) R.string.update_checking else R.string.more_check_update)) {
                    onCheckUpdate()
                }
                state.updateMessage?.let { message ->
                    Text(
                        text = message,
                        fontSize = 12.sp,
                        color = CodexColors.TextSecondary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                MoreRow(stringResource(R.string.more_about)) { showAbout = true }
                MoreRow(stringResource(R.string.settings_logout), enabled = state.loggedIn, danger = true) {
                    onDismiss()
                    onLogout()
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_close), color = CodexColors.AccentSoft)
            }
        },
    )
}

@Composable
fun UpdateDialog(
    state: AppUiState,
    onDismiss: () -> Unit,
    onDownload: (String) -> Unit,
) {
    val appUpdate = state.pendingAppUpdate
    val codexUpdate = state.pendingCodexUpdate
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CodexColors.Menu,
        titleContentColor = CodexColors.TextPrimary,
        textContentColor = CodexColors.TextSecondary,
        title = { Text(stringResource(R.string.update_dialog_title), fontWeight = FontWeight.SemiBold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                if (appUpdate != null) {
                    Text(
                        text = stringResource(R.string.update_app_line, appUpdate.version),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CodexColors.TextPrimary,
                    )
                    if (appUpdate.notes.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = appUpdate.notes.take(1200),
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = CodexColors.TextSecondary,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }
                if (codexUpdate != null) {
                    Text(
                        text = stringResource(
                            R.string.update_codex_line,
                            com.kkkzheli.codexandroid.app.UpdateChecker.CODEX_ENGINE_VERSION,
                            codexUpdate,
                        ),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = CodexColors.TextPrimary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.update_codex_note, codexUpdate),
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = CodexColors.TextSecondary,
                    )
                }
                if (appUpdate == null && codexUpdate == null) {
                    Text(stringResource(R.string.more_up_to_date, BuildConfig.VERSION_NAME), fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            val url = appUpdate?.downloadUrl
            if (url != null) {
                TextButton(
                    onClick = {
                        onDownload(url)
                        onDismiss()
                    },
                ) {
                    Text(stringResource(R.string.update_download), color = CodexColors.AccentSoft)
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.common_ok), color = CodexColors.AccentSoft)
                }
            }
        },
        dismissButton = if (appUpdate?.downloadUrl != null) {
            {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.update_later), color = CodexColors.TextSecondary)
                }
            }
        } else {
            null
        },
    )
}

@Composable
private fun MoreRow(label: String, enabled: Boolean = true, danger: Boolean = false, onClick: () -> Unit) {
    Text(
        text = label,
        fontSize = 15.sp,
        color = when {
            !enabled -> CodexColors.TextMuted
            danger -> CodexColors.Danger
            else -> CodexColors.TextPrimary
        },
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 11.dp),
    )
}
